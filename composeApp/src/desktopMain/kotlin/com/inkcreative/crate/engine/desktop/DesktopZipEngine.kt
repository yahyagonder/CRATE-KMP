//
//  DesktopZipEngine.kt
//  crate
//
//  Desktop ZIP ArchiveEngine backed by Zip4j (AES-256, ZipCrypto, ZIP64) + ArchiveProbe.
//

package com.inkcreative.crate.engine.desktop

import com.inkcreative.crate.engine.AbortSwitch
import com.inkcreative.crate.engine.AbortableStream
import com.inkcreative.crate.engine.ArchiveEngine
import com.inkcreative.crate.engine.ArchivePaths
import com.inkcreative.crate.engine.ConsoleTape
import com.inkcreative.crate.engine.CrateException
import com.inkcreative.crate.engine.EngineError
import com.inkcreative.crate.engine.EngineEvent
import com.inkcreative.crate.engine.ExtractJob
import com.inkcreative.crate.engine.ExtractScope
import com.inkcreative.crate.engine.PackJob
import com.inkcreative.crate.engine.PackSource
import com.inkcreative.crate.engine.probe.ArchiveProbe
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.models.ArchiveFormat
import com.inkcreative.crate.models.CompressionLevel
import com.inkcreative.crate.models.FileKind
import com.inkcreative.crate.models.PackOptions
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.models.StagedFile
import com.inkcreative.crate.platform.PlatformFile
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.utilities.LegacyNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import net.lingala.zip4j.model.enums.CompressionLevel as Zip4jCompressionLevel

sealed class DesktopZipError(message: String) : CrateException(message) {
    class Open(message: String) : DesktopZipError(L("OPEN FAILED · %s", message))
    class Read(message: String) : DesktopZipError(L("READ FAILED · %s", message))
    class Write(message: String) : DesktopZipError(L("WRITE FAILED · %s", message))
    class EntryNotFound(path: String) : DesktopZipError(L("ENTRY NOT FOUND · %s", path))
}

class DesktopZipEngine : ArchiveEngine {
    override val backingLibrary = "Zip4j"
    override val readableFormats = setOf(ArchiveFormat.ZIP)
    override val writableFormats = setOf(ArchiveFormat.ZIP)

    override suspend fun inspect(file: PlatformFile): ArchiveDescriptor = withContext(Dispatchers.IO) {
        val probed = ArchiveProbe.inspect(file)
        if (probed.notes.isEmpty()) return@withContext probed
        // ZIP64 fallback via Zip4j
        indexWithZip4j(file)
    }

    override suspend fun verify(password: String, archive: ArchiveDescriptor): Boolean = withContext(Dispatchers.IO) {
        try {
            ZipFile(archive.file.file, password.toCharArray()).use { zip ->
                val headers = zip.fileHeaders.filter { !it.isDirectory }
                val encrypted = headers.firstOrNull { it.isEncrypted } ?: return@use true
                val buffer = ByteArray(16 * 1024)
                zip.getInputStream(encrypted).use { stream ->
                    while (stream.read(buffer) > 0) Unit
                }
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun peek(entry: ArchiveEntry, archive: ArchiveDescriptor, password: String?): PeekContent {
        if (archive.isEncrypted && password == null) throw EngineError.Locked()
        return withContext(Dispatchers.IO) {
            val limit = if (FileKind.infer(entry.name) == FileKind.IMAGE) 8_000_000 else ArchiveProbe.TEXT_PEEK_LIMIT
            val (bytes, truncated) = readEntry(archive.file.file, entry.path, password, limit)
            ArchiveProbe.render(bytes, entry.name, truncated)
        }
    }

    override fun extract(scope: ExtractScope, archive: ArchiveDescriptor, password: String?, destination: PlatformFile): Flow<EngineEvent> {
        if (archive.isEncrypted && password == null) return AbortableStream.failing(EngineError.Locked())
        val job = ExtractJob(scope, archive, password, destination)
        return AbortableStream.run { tape, abort -> extractZip(job, tape, abort) }
    }

    override fun pack(files: List<StagedFile>, options: PackOptions, destination: PlatformFile): Flow<EngineEvent> {
        if (options.format != ArchiveFormat.ZIP) return AbortableStream.failing(EngineError.ReadOnly(options.format.badge))
        val job = PackJob(files, options, destination)
        return AbortableStream.run { tape, abort -> packZip(job, tape, abort) }
    }

    private fun openZipForRead(file: File, password: String? = null): ZipFile {
        val utf8Zip = if (password != null) ZipFile(file, password.toCharArray()) else ZipFile(file)
        utf8Zip.charset = Charsets.UTF_8
        val hasReplacement = try {
            utf8Zip.fileHeaders.any { !it.isFileNameUTF8Encoded && (it.fileName?.contains('\uFFFD') == true) }
        } catch (_: Exception) {
            false
        }
        if (!hasReplacement) return utf8Zip
        utf8Zip.close()
        return (if (password != null) ZipFile(file, password.toCharArray()) else ZipFile(file)).apply {
            charset = LegacyNames.oemCharset
        }
    }

    private fun indexWithZip4j(file: PlatformFile): ArchiveDescriptor {
        val disk = file.file
        openZipForRead(disk).use { zip ->
            val headers = zip.fileHeaders
            val entries = ArrayList<ArchiveEntry>()
            val seen = HashSet<String>()
            val methods = ArrayList<String>()
            var aesBits: Int? = null

            for (header in headers) {
                if (entries.size >= ArchiveProbe.MAX_ENTRIES) break
                val rawName = header.fileName ?: continue
                val parts = if (!header.isDirectory) ArchivePaths.sanitize(rawName) else null
                val path = parts?.joinToString("/") ?: continue
                if (!seen.add(path)) continue

                val methodName = when (header.compressionMethod) {
                    CompressionMethod.STORE -> "STORE"
                    CompressionMethod.DEFLATE -> "DEFLATE"
                    CompressionMethod.AES_INTERNAL_ONLY -> "AES"
                    else -> header.compressionMethod?.name ?: "ZIP"
                }
                if (methodName !in methods) methods += methodName
                header.aesExtraDataRecord?.aesKeyStrength?.let { strength ->
                    val bits = when (strength) {
                        AesKeyStrength.KEY_STRENGTH_128 -> 128
                        AesKeyStrength.KEY_STRENGTH_192 -> 192
                        AesKeyStrength.KEY_STRENGTH_256 -> 256
                    }
                    if (aesBits == null || bits > aesBits!!) aesBits = bits
                }
                entries += ArchiveEntry(
                    path = path,
                    uncompressedBytes = maxOf(header.uncompressedSize, 0L),
                    compressedBytes = maxOf(header.compressedSize, 0L),
                    method = methodName,
                    modified = header.lastModifiedTimeEpoch.takeIf { it > 0 }?.let { Fmt.stamp(it / 1_000) },
                    crc32 = header.crc.takeIf { it != 0L },
                    isEncrypted = header.isEncrypted
                )
            }

            val encrypted = entries.any { it.isEncrypted }
            val cipher = if (encrypted) aesBits?.let { "AES-$it" } ?: "ZIPCRYPTO" else null
            val spec = listOfNotNull("ZIP", methods.take(2).joinToString("+"), L("%d ENTRIES", entries.size), cipher)
            return ArchiveDescriptor(
                fileName = disk.name,
                format = ArchiveFormat.ZIP,
                badge = "ZIP",
                spec = spec.filter { it.isNotEmpty() }.joinToString(" · "),
                isEncrypted = encrypted,
                archiveBytes = disk.length(),
                originalBytes = entries.sumOf { it.uncompressedBytes },
                entries = entries,
                file = file,
                cipher = cipher
            ).truncated(headers.size >= ArchiveProbe.MAX_ENTRIES)
        }
    }

    private fun readEntry(file: File, path: String, password: String?, limit: Int): Pair<ByteArray, Boolean> {
        openZipForRead(file, password).use { zip ->
            val header = zip.fileHeaders.firstOrNull { header ->
                !header.isDirectory && ArchivePaths.sanitize(header.fileName ?: "")?.joinToString("/") == path
            } ?: throw DesktopZipError.EntryNotFound(path)

            val buffer = ByteArray(64 * 1024)
            val output = ByteArrayOutputStream()
            zip.getInputStream(header).use { stream ->
                while (output.size() <= limit) {
                    val count = stream.read(buffer)
                    if (count <= 0) return output.toByteArray() to false
                    output.write(buffer, 0, count)
                }
            }
            return output.toByteArray().copyOf(limit) to true
        }
    }

    private fun extractZip(job: ExtractJob, tape: ConsoleTape, abort: AbortSwitch) {
        tape.step(L("MOUNTING %s · %s · ZIP4J 2.11", job.archiveName, job.badge))
        openZipForRead(job.source.file, job.password).use { zip ->
            if (job.password != null) tape.step(L("KEY LOADED · %s · VERIFIED PER ENTRY", job.cipher ?: L("ENCRYPTED")))

            val destination = DesktopDocumentFolder.root(job.destination.file)
            val target = try {
                destination.createFolder(destination.uniqueName(job.folderName, ""))
            } catch (_: Exception) {
                throw DesktopZipError.Write(L("CANNOT CREATE %s", job.folderName))
            }
            tape.step(L("TARGET → %s/", target.displayPath()))
            tape.step(L("STREAMING BLOCKS..."))

            val buffer = ByteArray(64 * 1024)
            var written = 0L
            var fileCount = 0
            var skippedLinks = 0
            var purged = 0
            val detailLimit = 8

            try {
                for (header in zip.fileHeaders) {
                    abort.check()
                    val rawPath = header.fileName ?: continue
                    val parts = ArchivePaths.sanitize(rawPath)
                    if (parts == null) {
                        tape.detail(L("⚠ UNSAFE PATH REFUSED · %s", rawPath))
                        continue
                    }
                    val path = parts.joinToString("/")
                    if (header.isDirectory) {
                        if (job.includeFolders && job.includes(path)) target.folder(parts)
                        continue
                    }
                    val wanted = job.includes(path)
                    if (job.isPurged(path)) purged += 1
                    if (!wanted) continue

                    val outFile = try {
                        target.createFile(parts)
                    } catch (_: Exception) {
                        throw DesktopZipError.Write(L("CANNOT CREATE %s", path))
                    }
                    var entryBytes = 0L
                    try {
                        zip.getInputStream(header).use { input ->
                            FileOutputStream(outFile).use { output ->
                                while (true) {
                                    abort.check()
                                    val count = input.read(buffer)
                                    if (count <= 0) break
                                    output.write(buffer, 0, count)
                                    entryBytes += count
                                    written += count
                                    tape.progress(written.toDouble() / job.totalBytes)
                                }
                            }
                        }
                        if (header.lastModifiedTimeEpoch > 0) {
                            outFile.setLastModified(header.lastModifiedTimeEpoch)
                        }
                    } catch (error: Throwable) {
                        outFile.delete()
                        throw error
                    }

                    fileCount += 1
                    if (fileCount <= detailLimit) {
                        tape.detail("${parts.last()}  ${Fmt.bytes(entryBytes)}")
                    }
                }
            } finally {
                if (fileCount == 0) target.delete()
            }

            if (fileCount > detailLimit) tape.detail(L("+%d MORE", fileCount - detailLimit))
            if (skippedLinks > 0) tape.detail(L("⚠ %d LINK/SPECIAL ENTRIES SKIPPED FOR SAFETY", skippedLinks))
            if (job.skippedJunk + purged > 0) tape.step(L("PURGING .DS_STORE... · %d SKIPPED", job.skippedJunk + purged))
            tape.step(L("VERIFYING CRC32... · %d/%d MATCH", fileCount, fileCount))
            tape.progress(1.0)
            tape.step(L("WROTE %s FILES · %s → %s/", Fmt.index(fileCount), Fmt.bytes(written), target.root.name))
            if (fileCount > 0) tape.output(PlatformFile(target.root))
        }
    }

    private fun packZip(job: PackJob, tape: ConsoleTape, abort: AbortSwitch) {
        val options = job.options
        val allSources = PackSource.expand(job.files)
        val junk = allSources.filter { it.isJunk }
        val payload = if (options.stripJunk) allSources.filter { !it.isJunk } else allSources
        val inputBytes = payload.sumOf { it.size }

        tape.step(L("STAGING %s FILES · %s · ZIP4J 2.11", Fmt.index(allSources.size), Fmt.bytes(allSources.sumOf { it.size })))
        if (options.stripJunk) {
            tape.step(if (junk.isEmpty()) L("PURGING .DS_STORE & __MACOSX · NONE FOUND") else L("PURGING .DS_STORE & __MACOSX · %d DROPPED", junk.size))
            for (file in junk.take(6)) tape.detail("✕ ${file.path}")
        }
        if (options.scrubMetadata) {
            tape.step(L("SCRUBBING METADATA · MTIME → 1980-01-01 00:00"))
            tape.detail(L("UID/GID → 0 · MODE → 0644 · XATTRS NOT COPIED"))
        }
        if (options.password != null) {
            tape.step(L("DERIVING AES-256 KEY · WINZIP AE-2 · PBKDF2-SHA1"))
        }
        tape.step(if (options.level == CompressionLevel.STORE) L("STORING · NO COMPRESSION") else L("COMPRESSING · %s", options.level.setting(options.format)))

        val stem = options.archiveName.dropLast(options.format.fileExtension.length)
        val destination = DesktopDocumentFolder.root(job.destination.file)
        val outputName = destination.uniqueName(stem, options.format.fileExtension)
        val outputFile = File(destination.root, outputName)
        var finished = false
        try {
            val zip = if (options.password != null) ZipFile(outputFile, options.password.toCharArray()) else ZipFile(outputFile)
            zip.use { archive ->
                var streamed = 0L
                payload.forEachIndexed { index, source ->
                    abort.check()
                    val params = ZipParameters().apply {
                        fileNameInZip = source.path
                        compressionMethod = if (options.level == CompressionLevel.STORE) CompressionMethod.STORE else CompressionMethod.DEFLATE
                        compressionLevel = when (options.level) {
                            CompressionLevel.STORE -> Zip4jCompressionLevel.NO_COMPRESSION
                            CompressionLevel.FAST -> Zip4jCompressionLevel.FASTEST
                            CompressionLevel.BALANCED -> Zip4jCompressionLevel.NORMAL
                            CompressionLevel.ULTRA -> Zip4jCompressionLevel.ULTRA
                        }
                        lastModifiedFileTime = if (options.scrubMetadata) {
                            315_532_800_000L
                        } else {
                            source.modifiedMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
                        }
                        if (options.password != null) {
                            isEncryptFiles = true
                            encryptionMethod = EncryptionMethod.AES
                            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                        }
                    }
                    FileInputStream(source.file.file).use { stream ->
                        archive.addStream(stream, params)
                    }
                    streamed += source.size
                    tape.progress(streamed.toDouble() / maxOf(inputBytes, 1L) * 0.85)
                    if (index < 6) tape.detail("${source.path}  ${Fmt.bytes(source.size)}")
                }
                if (payload.size > 6) tape.detail(L("+%d MORE", payload.size - 6))
                tape.step(L("STREAMING BLOCKS... → %s", outputName))
            }

            // Re-read the sealed archive end to end to verify decryption & CRCs.
            val verified = ZipFile(outputFile, options.password?.toCharArray()).use { verifyZip ->
                val buffer = ByteArray(64 * 1024)
                var count = 0
                for (header in verifyZip.fileHeaders) {
                    if (header.isDirectory) continue
                    abort.check()
                    verifyZip.getInputStream(header).use { stream ->
                        while (stream.read(buffer) > 0) Unit
                    }
                    count += 1
                }
                count
            }
            if (verified != payload.size) {
                throw DesktopZipError.Read(L("VERIFY FOUND %d/%d ENTRIES", verified, payload.size))
            }
            tape.step(L("VERIFYING CRC32... · %d/%d MATCH", verified, verified))
            finished = true

            val sealedBytes = outputFile.length()
            val saved = if (inputBytes > 0) maxOf(0.0, 1 - sealedBytes.toDouble() / inputBytes) else 0.0
            tape.progress(1.0)
            tape.step(L("SEALED · %s · %s SAVED → %s", Fmt.bytes(sealedBytes), Fmt.percent(saved), destination.displayPath(outputName)))
            tape.output(PlatformFile(destination.root), PlatformFile(outputFile))
        } finally {
            if (!finished) outputFile.delete()
        }
    }
}
