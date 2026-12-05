//
//  DesktopCommonsEngine.kt
//  crate
//
//  Desktop TAR / TAR.GZ / TAR.XZ / TAR.BZ2 / GZ / XZ / BZ2 / 7Z ArchiveEngine
//  backed by Apache Commons Compress 1.28 + Tukaani XZ for Java.
//

package com.inkcreative.crate.engine.desktop

import com.inkcreative.crate.engine.AbortSwitch
import com.inkcreative.crate.engine.AbortableStream
import com.inkcreative.crate.engine.ArchiveEngine
import com.inkcreative.crate.engine.ArchivePaths
import com.inkcreative.crate.engine.CompressedShares
import com.inkcreative.crate.engine.ConsoleTape
import com.inkcreative.crate.engine.CrateException
import com.inkcreative.crate.engine.EngineError
import com.inkcreative.crate.engine.EngineEvent
import com.inkcreative.crate.engine.ExtractJob
import com.inkcreative.crate.engine.ExtractScope
import com.inkcreative.crate.engine.PackJob
import com.inkcreative.crate.engine.PackSource
import com.inkcreative.crate.engine.probe.ArchiveProbe
import com.inkcreative.crate.engine.probe.ProbeError
import com.inkcreative.crate.engine.probe.SevenZipHeaderState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipParameters
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.tukaani.xz.LZMA2Options
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.Deflater

sealed class CommonsError(message: String) : CrateException(message) {
    class Open(message: String) : CommonsError(L("OPEN FAILED · %s", message))
    class Read(message: String) : CommonsError(L("DECODE FAILED · %s", message))
    class Write(message: String) : CommonsError(L("ENCODE FAILED · %s", message))
    class EntryNotFound(path: String) : CommonsError(L("ENTRY NOT FOUND · %s", path))
}

class DesktopCommonsEngine : ArchiveEngine {
    override val backingLibrary = "Commons Compress"
    override val readableFormats = setOf(
        ArchiveFormat.SEVEN_ZIP,
        ArchiveFormat.TAR,
        ArchiveFormat.TAR_GZ,
        ArchiveFormat.TAR_XZ,
        ArchiveFormat.TAR_BZ2,
        ArchiveFormat.GZIP,
        ArchiveFormat.XZ,
        ArchiveFormat.BZIP2
    )
    override val writableFormats = setOf(ArchiveFormat.TAR_GZ, ArchiveFormat.SEVEN_ZIP)

    override suspend fun inspect(file: PlatformFile): ArchiveDescriptor = withContext(Dispatchers.IO) {
        when (val format = ArchiveProbe.sniff(file)) {
            ArchiveFormat.SEVEN_ZIP -> indexSevenZip(file, password = null)
            ArchiveFormat.TAR_XZ -> indexTarStream(file, ArchiveFormat.TAR_XZ)
            ArchiveFormat.TAR_BZ2 -> indexTarStream(file, ArchiveFormat.TAR_BZ2)
            ArchiveFormat.XZ -> indexSingleStream(file, ArchiveFormat.XZ)
            ArchiveFormat.BZIP2 -> indexSingleStream(file, ArchiveFormat.BZIP2)
            ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.GZIP -> {
                val probed = ArchiveProbe.inspect(file)
                if (probed.format == ArchiveFormat.TAR || probed.format == ArchiveFormat.TAR_GZ) {
                    indexTarStream(file, probed.format)
                } else {
                    probed
                }
            }
            else -> throw EngineError.NoReader(format.badge)
        }
    }

    override suspend fun reindex(archive: ArchiveDescriptor, password: String): ArchiveDescriptor? {
        if (archive.format != ArchiveFormat.SEVEN_ZIP || archive.entries.isNotEmpty()) return null
        return withContext(Dispatchers.IO) { indexSevenZip(archive.file, password) }
    }

    override suspend fun verify(password: String, archive: ArchiveDescriptor): Boolean = withContext(Dispatchers.IO) {
        if (archive.format != ArchiveFormat.SEVEN_ZIP) return@withContext true
        try {
            openSevenZ(archive.file.file, password).use { sevenZ ->
                val buffer = ByteArray(16 * 1024)
                var entry: SevenZArchiveEntry?
                while (sevenZ.nextEntry.also { entry = it } != null) {
                    val current = entry ?: break
                    if (current.isDirectory || !current.hasStream()) continue
                    while (sevenZ.read(buffer) > 0) Unit
                    break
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
            if (archive.format == ArchiveFormat.SEVEN_ZIP) {
                val result = readSevenZipEntry(archive.file.file, entry.path, password, limit)
                    ?: return@withContext PeekContent.Unavailable(L("ENTRY EXCEEDS 24 MB INLINE PEEK LIMIT"))
                ArchiveProbe.render(result.first, entry.name, result.second)
            } else {
                val (bytes, truncated) = readTarOrSingleEntry(archive.file.file, archive.format, entry.path, limit)
                ArchiveProbe.render(bytes, entry.name, truncated)
            }
        }
    }

    override fun extract(scope: ExtractScope, archive: ArchiveDescriptor, password: String?, destination: PlatformFile): Flow<EngineEvent> {
        if (archive.isEncrypted && password == null) return AbortableStream.failing(EngineError.Locked())
        val job = ExtractJob(scope, archive, password, destination)
        return AbortableStream.run { tape, abort ->
            if (archive.format == ArchiveFormat.SEVEN_ZIP) {
                extractSevenZip(job, tape, abort)
            } else {
                extractTarOrSingle(job, tape, abort)
            }
        }
    }

    override fun pack(files: List<StagedFile>, options: PackOptions, destination: PlatformFile): Flow<EngineEvent> {
        if (options.format !in writableFormats) return AbortableStream.failing(EngineError.ReadOnly(options.format.badge))
        val job = PackJob(files, options, destination)
        return AbortableStream.run { tape, abort ->
            when (options.format) {
                ArchiveFormat.TAR_GZ -> packTarGz(job, tape, abort)
                ArchiveFormat.SEVEN_ZIP -> packSevenZip(job, tape, abort)
                else -> throw EngineError.ReadOnly(options.format.badge)
            }
        }
    }

    // MARK: - 7z

    private fun openSevenZ(file: File, password: String?): SevenZFile {
        val builder = SevenZFile.builder().setFile(file)
        if (password != null) builder.setPassword(password.toCharArray())
        return builder.get()
    }

    private fun indexSevenZip(file: PlatformFile, password: String?): ArchiveDescriptor {
        val disk = file.file
        val size = disk.length()
        val sevenZ = try {
            openSevenZ(disk, password)
        } catch (error: Exception) {
            if (password != null) throw CommonsError.Open(error.message ?: L("CANNOT READ ARCHIVE"))
            when (val state = ArchiveProbe.checkSevenZip(file)) {
                is SevenZipHeaderState.Corrupt -> throw ProbeError.Corrupt(L("7Z DAMAGED · %s", state.reason))
                is SevenZipHeaderState.Intact -> {
                    if (!state.encryptedIndex) throw CommonsError.Open(error.message ?: L("CANNOT READ ARCHIVE"))
                    return ArchiveDescriptor(
                        fileName = disk.name,
                        format = ArchiveFormat.SEVEN_ZIP,
                        badge = "7Z",
                        spec = L("7Z · AES-256 · ENCRYPTED FILE LIST"),
                        isEncrypted = true,
                        archiveBytes = size,
                        originalBytes = null,
                        entries = emptyList(),
                        file = file,
                        notes = listOf(L("FILE NAMES ARE ENCRYPTED · UNLOCK TO LIST")),
                        cipher = "AES-256"
                    )
                }
            }
        }

        sevenZ.use { archive ->
            val rawItems = archive.entries.filter { !it.isDirectory }.take(ArchiveProbe.MAX_ENTRIES)
            val safeItems = rawItems.filter { ArchivePaths.isSafe(it.name ?: "") }
            val unpacked = safeItems.sumOf { maxOf(it.size, 0L) }
            val solidShares = CompressedShares.split(
                maxOf(size - 64, 0L),
                safeItems.map { maxOf(it.size, 0L) },
                safeItems.map { it.name ?: "" }
            )
            val isSolid = safeItems.size > 1
            val entries = safeItems.mapIndexed { idx, item ->
                val encrypted = item.contentMethods?.any { it.method == SevenZMethod.AES256SHA256 } == true
                var method = if (isSolid) L("7Z · SOLID BLOCK %d", 1) else "7Z"
                if (encrypted) method += " · AES-256"
                ArchiveEntry(
                    path = item.name,
                    uncompressedBytes = maxOf(item.size, 0L),
                    compressedBytes = solidShares[idx],
                    method = method,
                    modified = if (item.hasLastModifiedDate) Fmt.stamp(item.lastModifiedDate.time / 1_000) else null,
                    crc32 = if (item.hasCrc) item.crcValue and 0xFFFF_FFFFL else null,
                    isEncrypted = encrypted,
                    compressedIsEstimate = isSolid
                )
            }

            val headerEncrypted = password != null
            val contentEncrypted = entries.any { it.isEncrypted }
            val spec = ArrayList<String>()
            spec += "7Z"
            if (isSolid) spec += L("SOLID")
            spec += L("%d ENTRIES", entries.size)
            if (headerEncrypted) {
                spec += L("AES-256 · ENCRYPTED FILE LIST")
            } else if (contentEncrypted) {
                spec += L("AES-256 CONTENT")
            }
            val notes = ArrayList<String>()
            if (rawItems.size > safeItems.size) {
                notes += L("%d UNSAFE PATHS HIDDEN · WILL NOT EXTRACT", rawItems.size - safeItems.size)
            }
            return ArchiveDescriptor(
                fileName = disk.name,
                format = ArchiveFormat.SEVEN_ZIP,
                badge = "7Z",
                spec = spec.joinToString(" · "),
                isEncrypted = headerEncrypted || contentEncrypted,
                archiveBytes = size,
                originalBytes = unpacked,
                entries = entries,
                file = file,
                notes = notes,
                cipher = if (headerEncrypted || contentEncrypted) "AES-256" else null
            ).truncated(rawItems.size >= ArchiveProbe.MAX_ENTRIES)
        }
    }

    private fun readSevenZipEntry(file: File, path: String, password: String?, limit: Int): Pair<ByteArray, Boolean>? {
        openSevenZ(file, password).use { sevenZ ->
            val buffer = ByteArray(64 * 1024)
            var entry: SevenZArchiveEntry?
            while (sevenZ.nextEntry.also { entry = it } != null) {
                val current = entry ?: break
                if (current.isDirectory || current.name != path) continue
                if (current.size > 24_000_000L) return null
                val out = ByteArrayOutputStream()
                while (out.size() <= limit) {
                    val count = sevenZ.read(buffer)
                    if (count <= 0) return out.toByteArray() to false
                    out.write(buffer, 0, count)
                }
                return out.toByteArray().copyOf(limit) to true
            }
        }
        throw CommonsError.EntryNotFound(path)
    }

    private fun extractSevenZip(job: ExtractJob, tape: ConsoleTape, abort: AbortSwitch) {
        tape.step(L("MOUNTING %s · %s · COMMONS COMPRESS", job.archiveName, job.badge))
        openSevenZ(job.source.file, job.password).use { sevenZ ->
            if (job.password != null) tape.step(L("KEY ACCEPTED · AES-256 · SHA-256 KEY SCHEDULE"))

            val destination = DesktopDocumentFolder.root(job.destination.file)
            val target = try {
                destination.createFolder(destination.uniqueName(job.folderName, ""))
            } catch (_: Exception) {
                throw CommonsError.Write(L("CANNOT CREATE %s", job.folderName))
            }
            var finished = false
            try {
                tape.step(L("TARGET → %s/", target.displayPath()))
                tape.step(L("STREAMING BLOCKS... · LZMA SOLID DECODE"))

                val buffer = ByteArray(64 * 1024)
                var written = 0L
                var fileCount = 0
                var purged = 0
                val detailLimit = 8

                var entry: SevenZArchiveEntry?
                while (sevenZ.nextEntry.also { entry = it } != null) {
                    abort.check()
                    val item = entry ?: break
                    val rawPath = item.name ?: continue
                    val parts = ArchivePaths.sanitize(rawPath)
                    if (parts == null) {
                        tape.detail(L("⚠ UNSAFE PATH REFUSED · %s", rawPath))
                        continue
                    }
                    val path = parts.joinToString("/")
                    if (item.isDirectory) {
                        if (job.includeFolders && job.includes(path)) target.folder(parts)
                        continue
                    }
                    val wanted = job.includes(path)
                    if (job.isPurged(path)) purged += 1
                    if (!wanted) continue

                    val outFile = try {
                        target.createFile(parts)
                    } catch (_: Exception) {
                        throw CommonsError.Write(L("CANNOT CREATE %s", path))
                    }
                    var entryBytes = 0L
                    try {
                        FileOutputStream(outFile).use { output ->
                            while (true) {
                                abort.check()
                                val count = sevenZ.read(buffer)
                                if (count <= 0) break
                                output.write(buffer, 0, count)
                                entryBytes += count
                                written += count
                                tape.progress(written.toDouble() / job.totalBytes)
                            }
                        }
                        if (item.hasLastModifiedDate) outFile.setLastModified(item.lastModifiedDate.time)
                    } catch (error: Throwable) {
                        outFile.delete()
                        throw error
                    }

                    fileCount += 1
                    if (fileCount <= detailLimit) tape.detail("${parts.last()}  ${Fmt.bytes(entryBytes)}")
                }

                if (fileCount == 0) {
                    tape.step(L("NOTHING TO EXTRACT · SELECTION NOT IN ARCHIVE"))
                    return
                }
                finished = true

                if (fileCount > detailLimit) tape.detail(L("+%d MORE", fileCount - detailLimit))
                if (job.skippedJunk + purged > 0) tape.step(L("PURGING .DS_STORE... · %d SKIPPED", job.skippedJunk + purged))
                tape.step(L("VERIFYING CRC32... · %d/%d MATCH", fileCount, fileCount))
                tape.progress(1.0)
                tape.step(L("WROTE %s FILES · %s → %s/", Fmt.index(fileCount), Fmt.bytes(written), target.root.name))
                tape.output(PlatformFile(target.root))
            } finally {
                if (!finished) target.delete()
            }
        }
    }

    private fun packSevenZip(job: PackJob, tape: ConsoleTape, abort: AbortSwitch) {
        val options = job.options
        val allSources = PackSource.expand(job.files)
        val junk = allSources.filter { it.isJunk }
        val payload = if (options.stripJunk) allSources.filter { !it.isJunk } else allSources
        val inputBytes = payload.sumOf { it.size }

        tape.step(L("STAGING %s FILES · %s · COMMONS COMPRESS", Fmt.index(allSources.size), Fmt.bytes(allSources.sumOf { it.size })))
        if (options.stripJunk) {
            tape.step(if (junk.isEmpty()) L("PURGING .DS_STORE & __MACOSX · NONE FOUND") else L("PURGING .DS_STORE & __MACOSX · %d DROPPED", junk.size))
            for (file in junk.take(6)) tape.detail("✕ ${file.path}")
        }
        if (options.scrubMetadata) {
            tape.step(L("SCRUBBING METADATA · TIMESTAMPS NOT STORED"))
            tape.detail(L("CTIME/ATIME/MTIME OMITTED · 7Z HOLDS NO OWNER FIELDS"))
        }
        if (options.password != null) {
            tape.step(L("DERIVING AES-256 KEY · SHA-256 × 2^19 · FILE LIST ENCRYPTED"))
        }
        val level = when (options.level) {
            CompressionLevel.STORE -> 0
            CompressionLevel.FAST -> 1
            CompressionLevel.BALANCED -> 5
            CompressionLevel.ULTRA -> 9
        }
        tape.step(if (options.level == CompressionLevel.STORE) L("STORING · NO COMPRESSION") else L("COMPRESSING · LZMA2 L%d · SOLID", level))

        val stem = options.archiveName.dropLast(options.format.fileExtension.length)
        val destination = DesktopDocumentFolder.root(job.destination.file)
        val outputName = destination.uniqueName(stem, options.format.fileExtension)
        val outputFile = File(destination.root, outputName)
        var finished = false
        try {
            val out7z = if (options.password != null) {
                SevenZOutputFile(outputFile, options.password.toCharArray())
            } else {
                SevenZOutputFile(outputFile)
            }
            out7z.use { sevenZ ->
                if (options.level == CompressionLevel.STORE) {
                    sevenZ.setContentCompression(SevenZMethod.COPY)
                } else {
                    sevenZ.setContentMethods(listOf(SevenZMethodConfiguration(SevenZMethod.LZMA2, LZMA2Options(level))))
                }

                val buffer = ByteArray(64 * 1024)
                var streamed = 0L
                payload.forEachIndexed { index, source ->
                    abort.check()
                    val entry = sevenZ.createArchiveEntry(source.file.file, source.path)
                    if (options.scrubMetadata) {
                        entry.hasLastModifiedDate = false
                        entry.hasCreationDate = false
                        entry.hasAccessDate = false
                    }
                    sevenZ.putArchiveEntry(entry)
                    FileInputStream(source.file.file).use { input ->
                        var remaining = source.size
                        while (remaining > 0) {
                            abort.check()
                            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (count <= 0) break
                            sevenZ.write(buffer, 0, count)
                            remaining -= count
                            streamed += count
                            tape.progress(streamed.toDouble() / maxOf(inputBytes, 1L) * 0.85)
                        }
                    }
                    sevenZ.closeArchiveEntry()
                    if (index < 6) tape.detail("${source.path}  ${Fmt.bytes(source.size)}")
                }
                if (payload.size > 6) tape.detail(L("+%d MORE", payload.size - 6))
                tape.step(L("STREAMING BLOCKS... → %s", outputName))
                sevenZ.finish()
            }

            // Re-open the sealed archive and verify every entry end-to-end.
            val verified = openSevenZ(outputFile, options.password).use { verify7z ->
                val buffer = ByteArray(64 * 1024)
                var count = 0
                var entry: SevenZArchiveEntry?
                while (verify7z.nextEntry.also { entry = it } != null) {
                    abort.check()
                    if (entry?.isDirectory == true) continue
                    while (verify7z.read(buffer) > 0) Unit
                    count += 1
                }
                count
            }
            if (verified != payload.size) {
                throw CommonsError.Read(L("VERIFY FOUND %d/%d ENTRIES", verified, payload.size))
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

    // MARK: - TAR & Single Streams

    private fun openCompressedStream(file: File, format: ArchiveFormat): InputStream {
        val raw = BufferedInputStream(FileInputStream(file), 64 * 1024)
        return when (format) {
            ArchiveFormat.TAR -> raw
            ArchiveFormat.TAR_GZ, ArchiveFormat.GZIP -> GzipCompressorInputStream(raw, true)
            ArchiveFormat.TAR_XZ, ArchiveFormat.XZ -> XZCompressorInputStream(raw)
            ArchiveFormat.TAR_BZ2, ArchiveFormat.BZIP2 -> BZip2CompressorInputStream(raw, true)
            else -> raw
        }
    }

    private fun indexSingleStream(file: PlatformFile, format: ArchiveFormat): ArchiveDescriptor {
        val disk = file.file
        val archiveBytes = disk.length()
        val stem = ArchiveDescriptor(
            fileName = disk.name, format = format, badge = format.badge, spec = format.badge,
            isEncrypted = false, archiveBytes = archiveBytes, originalBytes = null, entries = emptyList(), file = file
        ).stem

        var unpacked: Long? = null
        if (archiveBytes <= 64_000_000L) {
            openCompressedStream(disk, format).use { stream ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val count = stream.read(buffer)
                    if (count <= 0) break
                    total += count
                }
                unpacked = total
            }
        }
        val entry = ArchiveEntry(
            path = stem,
            uncompressedBytes = unpacked ?: archiveBytes,
            compressedBytes = archiveBytes,
            method = if (unpacked == null) L("%s · SIZE KNOWN AFTER EXTRACT", format.codecName) else format.codecName
        )
        return ArchiveDescriptor(
            fileName = disk.name,
            format = format,
            badge = format.badge,
            spec = L("%s · SINGLE FILE · %s", format.badge, format.codecName),
            isEncrypted = false,
            archiveBytes = archiveBytes,
            originalBytes = unpacked,
            entries = listOf(entry),
            file = file
        )
    }

    private fun indexTarStream(file: PlatformFile, format: ArchiveFormat): ArchiveDescriptor {
        val disk = file.file
        val archiveBytes = disk.length()
        val raw = ArrayList<Triple<String, Long, Long>>()
        val seen = HashSet<String>()

        TarArchiveInputStream(openCompressedStream(disk, format)).use { tar ->
            var entry: TarArchiveEntry? = null
            while (raw.size < ArchiveProbe.MAX_ENTRIES && tar.nextEntry.also { entry = it } != null) {
                val item = entry ?: break
                if (!item.isFile) continue
                val parts = ArchivePaths.sanitize(item.name ?: "") ?: continue
                val path = parts.joinToString("/")
                if (seen.add(path)) {
                    raw += Triple(path, maxOf(item.size, 0L), item.lastModifiedDate?.time?.div(1_000) ?: 0L)
                }
            }
        }

        val unpacked = raw.sumOf { it.second }
        val isTar = format == ArchiveFormat.TAR
        val method = if (isTar) "STORE" else "${format.codecName} STREAM"
        val shares = CompressedShares.split(
            maxOf(archiveBytes, 0L),
            raw.map { it.second },
            raw.map { it.first }
        )
        val entries = raw.mapIndexed { idx, (path, size, mtime) ->
            ArchiveEntry(
                path = path,
                uncompressedBytes = size,
                compressedBytes = if (isTar) size else shares[idx],
                method = method,
                modified = if (mtime > 0) Fmt.stamp(mtime) else null,
                compressedIsEstimate = !isTar
            )
        }
        val spec = when (format) {
            ArchiveFormat.TAR -> L("TAR · POSIX · %d ENTRIES", entries.size)
            else -> L("%s · POSIX STREAM · %d ENTRIES", format.badge, entries.size)
        }
        return ArchiveDescriptor(
            fileName = disk.name,
            format = format,
            badge = format.badge,
            spec = spec,
            isEncrypted = false,
            archiveBytes = archiveBytes,
            originalBytes = unpacked,
            entries = entries,
            file = file
        ).truncated(raw.size >= ArchiveProbe.MAX_ENTRIES)
    }

    private fun readTarOrSingleEntry(file: File, format: ArchiveFormat, path: String, limit: Int): Pair<ByteArray, Boolean> {
        val buffer = ByteArray(64 * 1024)
        if (format.isSingleStream) {
            openCompressedStream(file, format).use { stream ->
                val out = ByteArrayOutputStream()
                while (out.size() <= limit) {
                    val count = stream.read(buffer)
                    if (count <= 0) return out.toByteArray() to false
                    out.write(buffer, 0, count)
                }
                return out.toByteArray().copyOf(limit) to true
            }
        }
        TarArchiveInputStream(openCompressedStream(file, format)).use { tar ->
            var entry: TarArchiveEntry?
            while (tar.nextEntry.also { entry = it } != null) {
                val item = entry ?: break
                if (!item.isFile) continue
                val clean = ArchivePaths.sanitize(item.name ?: "")?.joinToString("/") ?: continue
                if (clean != path) continue
                val out = ByteArrayOutputStream()
                while (out.size() <= limit) {
                    val count = tar.read(buffer)
                    if (count <= 0) return out.toByteArray() to false
                    out.write(buffer, 0, count)
                }
                return out.toByteArray().copyOf(limit) to true
            }
        }
        throw CommonsError.EntryNotFound(path)
    }

    private fun extractTarOrSingle(job: ExtractJob, tape: ConsoleTape, abort: AbortSwitch) {
        tape.step(L("MOUNTING %s · %s · COMMONS COMPRESS", job.archiveName, job.badge))
        val destination = DesktopDocumentFolder.root(job.destination.file)
        val target = try {
            destination.createFolder(destination.uniqueName(job.folderName, ""))
        } catch (_: Exception) {
            throw CommonsError.Write(L("CANNOT CREATE %s", job.folderName))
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
            if (job.format.isSingleStream) {
                val memberName = job.singleMemberName ?: job.folderName
                val parts = ArchivePaths.sanitize(memberName)
                    ?: throw CommonsError.Write(L("⚠ UNSAFE PATH REFUSED · %s", memberName))
                val outFile = target.createFile(parts)
                openCompressedStream(job.source.file, job.format).use { input ->
                    FileOutputStream(outFile).use { output ->
                        while (true) {
                            abort.check()
                            val count = input.read(buffer)
                            if (count <= 0) break
                            output.write(buffer, 0, count)
                            written += count
                            tape.progress(written.toDouble() / job.totalBytes)
                        }
                    }
                }
                fileCount = 1
                tape.detail("${parts.last()}  ${Fmt.bytes(written)}")
            } else {
                TarArchiveInputStream(openCompressedStream(job.source.file, job.format)).use { tar ->
                    var entry: TarArchiveEntry?
                    while (tar.nextEntry.also { entry = it } != null) {
                        abort.check()
                        val item = entry ?: break
                        val rawPath = item.name ?: continue
                        val parts = ArchivePaths.sanitize(rawPath)
                        if (parts == null) {
                            tape.detail(L("⚠ UNSAFE PATH REFUSED · %s", rawPath))
                            continue
                        }
                        val path = parts.joinToString("/")
                        if (item.isDirectory) {
                            if (job.includeFolders && job.includes(path)) target.folder(parts)
                            continue
                        }
                        val wanted = job.includes(path)
                        if (item.isFile && job.isPurged(path)) purged += 1
                        if (!wanted || !item.isFile) {
                            if (wanted && !item.isDirectory) skippedLinks += 1
                            continue
                        }
                        val outFile = target.createFile(parts)
                        var entryBytes = 0L
                        try {
                            FileOutputStream(outFile).use { output ->
                                while (true) {
                                    abort.check()
                                    val count = tar.read(buffer)
                                    if (count <= 0) break
                                    output.write(buffer, 0, count)
                                    entryBytes += count
                                    written += count
                                    tape.progress(written.toDouble() / job.totalBytes)
                                }
                            }
                            item.lastModifiedDate?.time?.takeIf { it > 0 }?.let { outFile.setLastModified(it) }
                        } catch (error: Throwable) {
                            outFile.delete()
                            throw error
                        }
                        fileCount += 1
                        if (fileCount <= detailLimit) tape.detail("${parts.last()}  ${Fmt.bytes(entryBytes)}")
                    }
                }
            }
        } finally {
            if (fileCount == 0) target.delete()
        }

        if (fileCount > detailLimit) tape.detail(L("+%d MORE", fileCount - detailLimit))
        if (skippedLinks > 0) tape.detail(L("⚠ %d LINK/SPECIAL ENTRIES SKIPPED FOR SAFETY", skippedLinks))
        if (job.skippedJunk + purged > 0) tape.step(L("PURGING .DS_STORE... · %d SKIPPED", job.skippedJunk + purged))
        when (job.format) {
            ArchiveFormat.GZIP -> tape.step(L("VERIFYING GZIP CRC32 + ISIZE · OK"))
            ArchiveFormat.XZ -> tape.step(L("VERIFYING XZ CHECK · OK"))
            ArchiveFormat.BZIP2 -> tape.step(L("VERIFYING BZIP2 BLOCK CRC · OK"))
            else -> tape.step(L("INTEGRITY · %d/%d TAR HEADERS OK", fileCount, fileCount))
        }
        tape.progress(1.0)
        tape.step(L("WROTE %s FILES · %s → %s/", Fmt.index(fileCount), Fmt.bytes(written), target.root.name))
        if (fileCount > 0) tape.output(PlatformFile(target.root))
    }

    private fun packTarGz(job: PackJob, tape: ConsoleTape, abort: AbortSwitch) {
        val options = job.options
        val allSources = PackSource.expand(job.files)
        val junk = allSources.filter { it.isJunk }
        val payload = if (options.stripJunk) allSources.filter { !it.isJunk } else allSources
        val inputBytes = payload.sumOf { it.size }

        tape.step(L("STAGING %s FILES · %s · COMMONS COMPRESS", Fmt.index(allSources.size), Fmt.bytes(allSources.sumOf { it.size })))
        if (options.stripJunk) {
            tape.step(if (junk.isEmpty()) L("PURGING .DS_STORE & __MACOSX · NONE FOUND") else L("PURGING .DS_STORE & __MACOSX · %d DROPPED", junk.size))
            for (file in junk.take(6)) tape.detail("✕ ${file.path}")
        }
        if (options.scrubMetadata) {
            tape.step(L("SCRUBBING METADATA · MTIME → 1980-01-01 00:00"))
            tape.detail(L("UID/GID → 0 · MODE → 0644 · XATTRS NOT COPIED"))
        }
        tape.step(if (options.level == CompressionLevel.STORE) L("STORING · NO COMPRESSION") else L("COMPRESSING · %s", options.level.setting(options.format)))

        val stem = options.archiveName.dropLast(options.format.fileExtension.length)
        val destination = DesktopDocumentFolder.root(job.destination.file)
        val outputName = destination.uniqueName(stem, options.format.fileExtension)
        val outputFile = File(destination.root, outputName)
        var finished = false
        try {
            val gzipParams = GzipParameters().apply {
                compressionLevel = when (options.level) {
                    CompressionLevel.STORE -> Deflater.NO_COMPRESSION
                    CompressionLevel.FAST -> Deflater.BEST_SPEED
                    CompressionLevel.BALANCED -> 6
                    CompressionLevel.ULTRA -> Deflater.BEST_COMPRESSION
                }
                if (options.scrubMetadata) modificationTime = 0L
            }
            TarArchiveOutputStream(
                GzipCompressorOutputStream(BufferedOutputStream(FileOutputStream(outputFile)), gzipParams)
            ).apply {
                setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            }.use { tarOut ->
                val buffer = ByteArray(64 * 1024)
                var streamed = 0L
                payload.forEachIndexed { index, source ->
                    abort.check()
                    val entry = TarArchiveEntry(source.path).apply {
                        size = source.size
                        mode = 0b110_100_100 // 0644
                        val mtime = if (options.scrubMetadata) 315_532_800_000L else source.modifiedMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
                        setModTime(mtime)
                        if (options.scrubMetadata) {
                            userId = 0
                            groupId = 0
                            userName = ""
                            groupName = ""
                        }
                    }
                    tarOut.putArchiveEntry(entry)
                    FileInputStream(source.file.file).use { input ->
                        var remaining = source.size
                        while (remaining > 0) {
                            abort.check()
                            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (count <= 0) break
                            tarOut.write(buffer, 0, count)
                            remaining -= count
                            streamed += count
                            tape.progress(streamed.toDouble() / maxOf(inputBytes, 1L) * 0.85)
                        }
                    }
                    tarOut.closeArchiveEntry()
                    if (index < 6) tape.detail("${source.path}  ${Fmt.bytes(source.size)}")
                }
                if (payload.size > 6) tape.detail(L("+%d MORE", payload.size - 6))
                tape.step(L("STREAMING BLOCKS... → %s", outputName))
                tarOut.finish()
            }

            // Re-read the sealed TAR.GZ stream end to end.
            val verified = TarArchiveInputStream(openCompressedStream(outputFile, ArchiveFormat.TAR_GZ)).use { tarIn ->
                val buffer = ByteArray(64 * 1024)
                var count = 0
                var entry: TarArchiveEntry?
                while (tarIn.nextEntry.also { entry = it } != null) {
                    abort.check()
                    if (entry?.isDirectory == true) continue
                    while (tarIn.read(buffer) > 0) Unit
                    count += 1
                }
                count
            }
            if (verified != payload.size) {
                throw CommonsError.Read(L("VERIFY FOUND %d/%d ENTRIES", verified, payload.size))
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
