//
//  LibArchiveEngine.kt
//  crate
//
//  The ZIP/TAR/GZ `ArchiveEngine`: inspection, peeking, selective
//  extraction and packing for ZIP (incl. WinZip AES-256), TAR, TAR.GZ and GZ,
//  backed by libarchive, built into libcrate.so (Android has no system copy).
//

package com.inkcreative.crate.engine.libarchive

import android.net.Uri
import android.os.ParcelFileDescriptor
import com.inkcreative.crate.engine.AbortSwitch
import com.inkcreative.crate.engine.AbortableStream
import com.inkcreative.crate.engine.ArchiveEngine
import com.inkcreative.crate.engine.ArchivePaths
import com.inkcreative.crate.engine.CompressedShares
import com.inkcreative.crate.engine.ConsoleTape
import com.inkcreative.crate.engine.CrateException
import com.inkcreative.crate.engine.DocumentFolder
import com.inkcreative.crate.engine.Documents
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
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.utilities.LegacyNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

// MARK: - Engine

class LibArchiveEngine : ArchiveEngine {
    override val backingLibrary = "libarchive"
    override val readableFormats = setOf(
        ArchiveFormat.ZIP, ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_BZ2,
        ArchiveFormat.GZIP, ArchiveFormat.XZ, ArchiveFormat.BZIP2
    )
    override val writableFormats = setOf(ArchiveFormat.ZIP, ArchiveFormat.TAR_GZ)

    override suspend fun inspect(uri: Uri): ArchiveDescriptor = withContext(Dispatchers.IO) {
        // xz and bzip2 have no header CRATE can index without decoding; libarchive does both.
        when (ArchiveProbe.sniff(uri)) {
            ArchiveFormat.TAR_XZ -> return@withContext LibArchiveIO.reindex(LibArchiveIO.shell(uri, ArchiveFormat.TAR_XZ), uri)
            ArchiveFormat.TAR_BZ2 -> return@withContext LibArchiveIO.reindex(LibArchiveIO.shell(uri, ArchiveFormat.TAR_BZ2), uri)
            ArchiveFormat.XZ -> return@withContext LibArchiveIO.indexSingleStream(uri, ArchiveFormat.XZ)
            ArchiveFormat.BZIP2 -> return@withContext LibArchiveIO.indexSingleStream(uri, ArchiveFormat.BZIP2)
            else -> Unit
        }
        val probed = ArchiveProbe.inspect(uri)
        // ZIP central directories are already exact. TAR streams are
        // re-indexed by libarchive so paths match what extraction sees,
        // and so oversized or ZIP64 archives still get a full listing.
        val needsIndex = probed.format == ArchiveFormat.TAR || probed.format == ArchiveFormat.TAR_GZ ||
            (probed.format == ArchiveFormat.ZIP && probed.notes.isNotEmpty())
        if (needsIndex) LibArchiveIO.reindex(probed, uri) else probed
    }

    override suspend fun verify(password: String, archive: ArchiveDescriptor): Boolean = withContext(Dispatchers.IO) {
        LibArchiveIO.verify(archive.uri, password, raw = archive.format.isSingleStream)
    }

    override suspend fun peek(entry: ArchiveEntry, archive: ArchiveDescriptor, password: String?): PeekContent {
        if (archive.isEncrypted && password == null) throw EngineError.Locked()
        return withContext(Dispatchers.IO) {
            val limit = if (FileKind.infer(entry.name) == FileKind.IMAGE) 8_000_000 else ArchiveProbe.TEXT_PEEK_LIMIT
            val (bytes, truncated) = LibArchiveIO.readEntry(archive.uri, entry.path, password, archive.format.isSingleStream, limit)
            ArchiveProbe.render(bytes, entry.name, truncated)
        }
    }

    override fun extract(scope: ExtractScope, archive: ArchiveDescriptor, password: String?, destination: Uri): Flow<EngineEvent> {
        if (archive.isEncrypted && password == null) return AbortableStream.failing(EngineError.Locked())
        val job = ExtractJob(scope, archive, password, destination)
        return AbortableStream.run { tape, abort -> LibArchiveIO.extract(job, tape, abort) }
    }

    override fun pack(files: List<StagedFile>, options: PackOptions, destination: Uri): Flow<EngineEvent> {
        if (options.format !in writableFormats) return AbortableStream.failing(EngineError.ReadOnly(options.format.badge))
        val job = PackJob(files, options, destination)
        return AbortableStream.run { tape, abort -> LibArchiveIO.pack(job, tape, abort) }
    }
}

// MARK: - Errors

sealed class LibArchiveError(message: String) : CrateException(message) {
    class Open(message: String) : LibArchiveError(L("OPEN FAILED · %s", message))
    class Read(message: String) : LibArchiveError(L("READ FAILED · %s", message))
    class Write(message: String) : LibArchiveError(L("WRITE FAILED · %s", message))
    class EntryNotFound(path: String) : LibArchiveError(L("ENTRY NOT FOUND · %s", path))
}

// MARK: - libarchive Reader

/// One header as libarchive reported it.
internal class ArchiveHeader(
    val path: String,
    val size: Long,
    val mtime: Long,
    val fileType: Int,
    val permissions: Int,
    val isEncrypted: Boolean,
)

/// Owns one `struct archive *` opened for reading, and the descriptor it reads from.
internal class ArchiveReader(uri: Uri, password: String?, raw: Boolean) : Closeable {
    private val descriptor: ParcelFileDescriptor = Documents.openRead(uri)
    private val handle: Long
    private val info = LongArray(5)

    init {
        val status = IntArray(1)
        handle = LibArchiveNative.readOpen(
            descriptor.fd, password?.toByteArray(Charsets.UTF_8), raw, LibArchiveIO.BLOCK_SIZE, status
        )
        if (handle == 0L) {
            descriptor.close()
            throw LibArchiveError.Open(L("OUT OF MEMORY"))
        }
        if (status[0] != LibArchiveIO.OK) {
            val message = errorMessage
            close()
            throw LibArchiveError.Open(message)
        }
    }

    val errorMessage: String
        get() = LibArchiveNative.readError(handle)?.let { String(it, Charsets.UTF_8).uppercase(Locale.ROOT) }
            ?: L("UNKNOWN LIBARCHIVE ERROR")

    /// The next header, or `null` at the end of the archive.
    fun next(): ArchiveHeader? {
        val status = LibArchiveNative.readNextHeader(handle)
        if (status == LibArchiveIO.EOF) return null
        if (status < LibArchiveIO.WARN) throw LibArchiveError.Read(errorMessage)
        LibArchiveNative.entryInfo(handle, info)
        return ArchiveHeader(
            path = pathname(),
            size = info[0],
            mtime = info[1],
            fileType = info[2].toInt(),
            permissions = info[3].toInt(),
            isEncrypted = info[4] != 0L
        )
    }

    /// libarchive only converts names it knows the encoding of; unmarked legacy names come
    /// back as raw bytes and are decoded the same way the ZIP index decodes them.
    private fun pathname(): String {
        LibArchiveNative.entryPathUtf8(handle)?.let { utf8 ->
            LegacyNames.strictUtf8(utf8)?.let { return it }
        }
        val raw = LibArchiveNative.entryPathRaw(handle) ?: return ""
        return LegacyNames.decode(raw)
    }

    fun skip() {
        if (LibArchiveNative.readSkip(handle) < LibArchiveIO.WARN) throw LibArchiveError.Read(errorMessage)
    }

    /// Reads the current entry's next chunk; 0 means the entry is finished.
    fun read(buffer: ByteArray): Int {
        val count = LibArchiveNative.readData(handle, buffer, buffer.size)
        if (count < 0) throw LibArchiveError.Read(errorMessage)
        return count
    }

    override fun close() {
        LibArchiveNative.readFree(handle)
        descriptor.close()
    }
}

// MARK: - libarchive Operations

internal object LibArchiveIO {
    const val BLOCK_SIZE = 64 * 1024

    // libarchive status codes and file types.
    const val OK = 0
    const val EOF = 1
    const val WARN = -20
    const val REGULAR_FILE = 0x8000 // 0o100000
    const val DIRECTORY = 0x4000 // 0o040000

    val version: String
        get() = String(LibArchiveNative.version(), Charsets.UTF_8).replace("libarchive ", "LIBARCHIVE ")

    /// The version of a codec linked into libarchive ("liblzma", "bz2lib", "mbedtls"), if present.
    fun linkedVersion(library: String): String? =
        String(LibArchiveNative.versionDetails(), Charsets.UTF_8).split(' ')
            .firstOrNull { it.startsWith("$library/") }
            ?.substringAfter('/')

    // MARK: Index

    /// A placeholder for a file that is indexed entirely by libarchive.
    fun shell(uri: Uri, format: ArchiveFormat): ArchiveDescriptor = ArchiveDescriptor(
        fileName = Documents.displayName(uri), format = format, badge = format.badge, spec = format.badge,
        isEncrypted = false, archiveBytes = Documents.size(uri), originalBytes = null, entries = emptyList(), uri = uri
    )

    /// Streams up to this much compressed data at import to learn a lone `.xz`/`.bz2` file's size.
    private const val SINGLE_STREAM_SIZING_LIMIT = 64_000_000L

    /// A lone compressed file (not a TAR). Its name is the archive's name without the suffix;
    /// its size is only knowable by decoding, so larger streams are sized at extraction.
    fun indexSingleStream(uri: Uri, format: ArchiveFormat): ArchiveDescriptor {
        val shell = shell(uri, format)
        var unpacked: Long? = null
        if (shell.archiveBytes <= SINGLE_STREAM_SIZING_LIMIT) {
            ArchiveReader(uri, password = null, raw = true).use { reader ->
                reader.next() ?: throw LibArchiveError.Read(L("EMPTY %s STREAM", format.badge))
                val buffer = ByteArray(BLOCK_SIZE)
                var total = 0L
                while (true) {
                    val count = reader.read(buffer)
                    if (count == 0) break
                    total += count
                }
                unpacked = total
            }
        }
        val entry = ArchiveEntry(
            path = shell.stem,
            uncompressedBytes = unpacked ?: shell.archiveBytes,
            compressedBytes = shell.archiveBytes,
            method = if (unpacked == null) L("%s · SIZE KNOWN AFTER EXTRACT", format.codecName) else format.codecName
        )
        return ArchiveDescriptor(
            fileName = shell.fileName, format = format, badge = format.badge,
            spec = L("%s · SINGLE FILE · %s", format.badge, format.codecName),
            isEncrypted = false, archiveBytes = shell.archiveBytes, originalBytes = unpacked, entries = listOf(entry), uri = uri
        )
    }

    fun reindex(probed: ArchiveDescriptor, uri: Uri): ArchiveDescriptor {
        val raw = ArrayList<ArchiveHeader>()
        val seen = HashSet<String>()
        ArchiveReader(uri, password = null, raw = false).use { reader ->
            while (raw.size < ArchiveProbe.MAX_ENTRIES) {
                val header = reader.next() ?: break
                val parts = if (header.fileType == REGULAR_FILE) ArchivePaths.sanitize(header.path) else null
                val path = parts?.joinToString("/")
                if (path != null && seen.add(path)) {
                    raw += ArchiveHeader(path, header.size, header.mtime, header.fileType, header.permissions, header.isEncrypted)
                }
                try {
                    reader.skip()
                } catch (_: LibArchiveError) {
                    // The next header read reports real damage.
                }
            }
        }

        val unpacked = raw.sumOf { it.size }
        val method = when (probed.format) {
            ArchiveFormat.ZIP -> "DEFLATE"
            ArchiveFormat.TAR -> "STORE"
            else -> "${probed.format.codecName} STREAM"
        }
        // One compressed stream for everything: split it by size and file type.
        val shares = CompressedShares.split(
            maxOf(probed.archiveBytes, 0), raw.map { maxOf(it.size, 0) }, raw.map { it.path }
        )
        val isTar = probed.format == ArchiveFormat.TAR
        val entries = raw.mapIndexed { index, item ->
            ArchiveEntry(
                path = item.path,
                uncompressedBytes = item.size,
                compressedBytes = if (isTar) item.size else shares[index],
                method = method,
                modified = if (item.mtime > 0) Fmt.stamp(item.mtime) else null,
                isEncrypted = item.isEncrypted,
                compressedIsEstimate = !isTar
            )
        }
        val spec = when (probed.format) {
            ArchiveFormat.TAR -> L("TAR · POSIX · %d ENTRIES", entries.size)
            ArchiveFormat.ZIP -> L("ZIP · %d ENTRIES · INDEXED BY LIBARCHIVE", entries.size)
            else -> L("%s · POSIX STREAM · %d ENTRIES", probed.badge, entries.size)
        }
        val anyEncrypted = entries.any { it.isEncrypted }
        return ArchiveDescriptor(
            fileName = probed.fileName, format = probed.format, badge = probed.badge, spec = spec,
            isEncrypted = probed.isEncrypted || anyEncrypted,
            archiveBytes = probed.archiveBytes, originalBytes = unpacked, entries = entries,
            uri = probed.uri,
            cipher = probed.cipher ?: if (anyEncrypted) L("ENCRYPTED") else null
        ).truncated(raw.size >= ArchiveProbe.MAX_ENTRIES)
    }

    // MARK: Verify & Peek

    /// Decrypts the first encrypted entry's first block; libarchive rejects a wrong key there.
    fun verify(uri: Uri, password: String, raw: Boolean): Boolean = try {
        ArchiveReader(uri, password, raw).use { reader ->
            val buffer = ByteArray(BLOCK_SIZE)
            while (true) {
                val header = reader.next() ?: break
                if (!header.isEncrypted) {
                    reader.skip()
                    continue
                }
                reader.read(buffer)
                break
            }
            true
        }
    } catch (_: Exception) {
        false
    }

    fun readEntry(uri: Uri, path: String, password: String?, raw: Boolean, limit: Int): Pair<ByteArray, Boolean> {
        ArchiveReader(uri, password, raw).use { reader ->
            val buffer = ByteArray(BLOCK_SIZE)
            while (true) {
                val header = reader.next() ?: break
                val matches = raw || ArchivePaths.sanitize(header.path)?.joinToString("/") == path
                if (!matches) {
                    reader.skip()
                    continue
                }
                val bytes = java.io.ByteArrayOutputStream()
                while (bytes.size() <= limit) {
                    val count = reader.read(buffer)
                    if (count == 0) return bytes.toByteArray() to false
                    bytes.write(buffer, 0, count)
                }
                return bytes.toByteArray().copyOf(limit) to true
            }
        }
        throw LibArchiveError.EntryNotFound(path)
    }

    // MARK: Extract

    fun extract(job: ExtractJob, tape: ConsoleTape, abort: AbortSwitch) {
        tape.step(L("MOUNTING %s · %s · %s", job.archiveName, job.badge, version))
        ArchiveReader(job.source, job.password, raw = job.format.isSingleStream).use { reader ->
            if (job.password != null) tape.step(L("KEY LOADED · %s · VERIFIED PER ENTRY", job.cipher ?: L("ENCRYPTED")))

            val destination = DocumentFolder.root(job.destination)
            val target = try {
                destination.createFolder(destination.uniqueName(job.folderName, ""))
            } catch (_: java.io.IOException) {
                throw LibArchiveError.Write(L("CANNOT CREATE %s", job.folderName))
            }
            tape.step(L("TARGET → %s/", target.displayPath()))
            tape.step(L("STREAMING BLOCKS..."))

            val buffer = ByteArray(BLOCK_SIZE)
            var written = 0L
            var fileCount = 0
            var skippedLinks = 0
            var purged = 0
            val detailLimit = 8
            try {
                while (true) {
                    abort.check()
                    val header = reader.next() ?: break
                    val rawPath = job.singleMemberName ?: header.path
                    val parts = ArchivePaths.sanitize(rawPath)
                    if (parts == null) {
                        tape.detail(L("⚠ UNSAFE PATH REFUSED · %s", rawPath))
                        reader.skip()
                        continue
                    }
                    val path = parts.joinToString("/")
                    val wanted = job.includes(path)
                    if (header.fileType == REGULAR_FILE && job.isPurged(path)) purged += 1
                    if (header.fileType == DIRECTORY && job.includeFolders) {
                        // Keeps folders that hold no files; file paths create the rest.
                        target.folder(parts)
                    }

                    if (!wanted || header.fileType != REGULAR_FILE) {
                        if (wanted && header.fileType != DIRECTORY) skippedLinks += 1
                        reader.skip()
                        continue
                    }

                    val file = try {
                        target.createFile(parts)
                    } catch (_: java.io.IOException) {
                        throw LibArchiveError.Write(L("CANNOT CREATE %s", path))
                    }
                    var entryBytes = 0L
                    try {
                        Documents.openWrite(file).use { descriptor ->
                            val output = FileOutputStream(descriptor.fileDescriptor)
                            while (true) {
                                abort.check()
                                val count = reader.read(buffer)
                                if (count == 0) break
                                output.write(buffer, 0, count)
                                entryBytes += count
                                written += count
                                tape.progress(written.toDouble() / job.totalBytes)
                            }
                            output.flush()
                            Documents.stamp(descriptor, header.mtime)
                        }
                    } catch (error: Throwable) {
                        Documents.delete(file)
                        throw error
                    }

                    fileCount += 1
                    if (fileCount <= detailLimit) {
                        tape.detail("${parts.last()}  ${Fmt.bytes(entryBytes)}")
                    }
                }
            } finally {
                // A wrong key or a corrupt archive shouldn't leave an empty folder behind.
                if (fileCount == 0) target.delete()
            }

            if (fileCount > detailLimit) tape.detail(L("+%d MORE", fileCount - detailLimit))
            if (skippedLinks > 0) tape.detail(L("⚠ %d LINK/SPECIAL ENTRIES SKIPPED FOR SAFETY", skippedLinks))
            if (job.skippedJunk + purged > 0) tape.step(L("PURGING .DS_STORE... · %d SKIPPED", job.skippedJunk + purged))
            when (job.format) {
                ArchiveFormat.ZIP -> tape.step(L("VERIFYING CRC32... · %d/%d MATCH", fileCount, fileCount))
                ArchiveFormat.GZIP -> tape.step(L("VERIFYING GZIP CRC32 + ISIZE · OK"))
                ArchiveFormat.XZ -> tape.step(L("VERIFYING XZ CHECK · OK"))
                ArchiveFormat.BZIP2 -> tape.step(L("VERIFYING BZIP2 BLOCK CRC · OK"))
                else -> tape.step(L("INTEGRITY · %d/%d TAR HEADERS OK", fileCount, fileCount))
            }
            tape.progress(1.0)
            tape.step(L("WROTE %s FILES · %s → %s/", Fmt.index(fileCount), Fmt.bytes(written), target.name))
            // With nothing written the folder was removed above.
            if (fileCount > 0) tape.output(target.uri)
        }
    }

    // MARK: Pack

    fun pack(job: PackJob, tape: ConsoleTape, abort: AbortSwitch) {
        val options = job.options
        val allSources = PackSource.expand(job.files)
        val junk = allSources.filter { it.isJunk }
        val payload = if (options.stripJunk) allSources.filter { !it.isJunk } else allSources
        val inputBytes = payload.sumOf { it.size }

        tape.step(L("STAGING %s FILES · %s · %s", Fmt.index(allSources.size), Fmt.bytes(allSources.sumOf { it.size }), version))
        if (options.stripJunk) {
            tape.step(if (junk.isEmpty()) L("PURGING .DS_STORE & __MACOSX · NONE FOUND") else L("PURGING .DS_STORE & __MACOSX · %d DROPPED", junk.size))
            for (file in junk.take(6)) tape.detail("✕ ${file.path}")
        }
        if (options.scrubMetadata) {
            tape.step(L("SCRUBBING METADATA · MTIME → 1980-01-01 00:00"))
            tape.detail(L("UID/GID → 0 · MODE → 0644 · XATTRS NOT COPIED"))
        }

        val stem = options.archiveName.dropLast(options.format.fileExtension.length)
        val destination = DocumentFolder.root(job.destination)
        val outputName = destination.uniqueName(stem, options.format.fileExtension)
        val output = try {
            destination.createFile(outputName)
        } catch (_: java.io.IOException) {
            throw LibArchiveError.Write(L("CANNOT CREATE %s", outputName))
        }
        var finished = false
        try {
            val writer = LibArchiveNative.writeNew()
            if (writer == 0L) throw LibArchiveError.Write(L("OUT OF MEMORY"))
            fun errorMessage(fallback: String): String =
                LibArchiveNative.writeError(writer)?.let { String(it, Charsets.UTF_8).uppercase(Locale.ROOT) } ?: fallback

            fun check(status: Int, what: String) {
                if (status < WARN) throw LibArchiveError.Write(errorMessage(what))
            }

            fun setOptions(text: String): Int = LibArchiveNative.writeSetOptions(writer, text.toByteArray(Charsets.UTF_8))

            try {
                val level = options.level
                val levelNumber = when (level) {
                    CompressionLevel.STORE -> 0
                    CompressionLevel.FAST -> 1
                    CompressionLevel.BALANCED -> 6
                    CompressionLevel.ULTRA -> 9
                }
                if (options.format == ArchiveFormat.ZIP) {
                    check(LibArchiveNative.writeSetFormatZip(writer), "ZIP FORMAT")
                    check(setOptions(if (level == CompressionLevel.STORE) "zip:compression=store" else "zip:compression=deflate"), "ZIP COMPRESSION")
                    if (level != CompressionLevel.STORE && setOptions("zip:compression-level=$levelNumber") < WARN) {
                        tape.detail(L("⚠ COMPRESSION LEVEL NOT SUPPORTED · USING DEFAULT"))
                    }
                    options.password?.let { password ->
                        check(setOptions("zip:encryption=aes256"), "AES-256")
                        check(LibArchiveNative.writeSetPassphrase(writer, password.toByteArray(Charsets.UTF_8)), "PASSPHRASE")
                        tape.step(L("DERIVING AES-256 KEY · WINZIP AE-2 · PBKDF2-SHA1"))
                    }
                } else {
                    check(LibArchiveNative.writeSetFormatPaxRestricted(writer), "PAX FORMAT")
                    check(LibArchiveNative.writeAddFilterGzip(writer), "GZIP FILTER")
                    setOptions("gzip:compression-level=$levelNumber")
                    if (options.scrubMetadata) setOptions("gzip:!timestamp")
                }
                tape.step(if (level == CompressionLevel.STORE) L("STORING · NO COMPRESSION") else L("COMPRESSING · %s", level.setting(options.format)))

                Documents.openWrite(output).use { descriptor ->
                    check(LibArchiveNative.writeOpenFd(writer, descriptor.fd), "OPEN OUTPUT")

                    val buffer = ByteArray(BLOCK_SIZE)
                    var streamed = 0L
                    payload.forEachIndexed { index, source ->
                        abort.check()
                        val modified = if (source.modifiedMillis > 0) source.modifiedMillis / 1_000 else System.currentTimeMillis() / 1_000
                        check(
                            LibArchiveNative.writeHeader(
                                writer, source.path.toByteArray(Charsets.UTF_8), source.size,
                                // Documents carry no POSIX mode; 0644 is what a plain file has.
                                0x1A4,
                                if (options.scrubMetadata) 315_532_800 else modified,
                                options.scrubMetadata
                            ),
                            "HEADER ${source.path}"
                        )

                        Documents.openRead(source.uri).use { input ->
                            val stream = FileInputStream(input.fileDescriptor)
                            // A document that changed size since staging must still match its header.
                            var remaining = source.size
                            while (remaining > 0) {
                                abort.check()
                                val count = stream.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                                if (count <= 0) break
                                if (LibArchiveNative.writeData(writer, buffer, count) < 0) {
                                    throw LibArchiveError.Write(errorMessage("DATA ${source.path}"))
                                }
                                remaining -= count
                                streamed += count
                                tape.progress(streamed.toDouble() / maxOf(inputBytes, 1) * 0.85)
                            }
                        }
                        if (index < 6) {
                            tape.detail("${source.path}  ${Fmt.bytes(source.size)}")
                        }
                    }
                    if (payload.size > 6) tape.detail(L("+%d MORE", payload.size - 6))

                    tape.step(L("STREAMING BLOCKS... → %s", outputName))
                    check(LibArchiveNative.writeClose(writer), "CLOSE")
                }
            } finally {
                LibArchiveNative.writeFree(writer)
            }

            // Re-read the sealed archive end to end; libarchive checks every CRC on the way.
            val verified = verifyArchive(output, options.password, abort)
            if (verified != payload.size) {
                throw LibArchiveError.Read(L("VERIFY FOUND %d/%d ENTRIES", verified, payload.size))
            }
            tape.step(L("VERIFYING CRC32... · %d/%d MATCH", verified, verified))
            finished = true

            val sealedBytes = Documents.size(output)
            val saved = if (inputBytes > 0) maxOf(0.0, 1 - sealedBytes.toDouble() / inputBytes) else 0.0
            tape.progress(1.0)
            tape.step(L("SEALED · %s · %s SAVED → %s", Fmt.bytes(sealedBytes), Fmt.percent(saved), destination.displayPath(outputName)))
            tape.output(destination.uri, output)
        } finally {
            if (!finished) Documents.delete(output)
        }
    }

    private fun verifyArchive(uri: Uri, password: String?, abort: AbortSwitch): Int =
        ArchiveReader(uri, password, raw = false).use { reader ->
            val buffer = ByteArray(BLOCK_SIZE)
            var count = 0
            while (reader.next() != null) {
                abort.check()
                while (reader.read(buffer) > 0) Unit
                count += 1
            }
            count
        }
}

/// What the About sheet shows for libarchive and the codecs linked into it.
object LibArchiveComponents {
    val version: String get() = LibArchiveIO.version

    /// The version of a linked codec ("liblzma", "bz2lib", "mbedtls"), if this build has it.
    fun linked(library: String): String? = LibArchiveIO.linkedVersion(library)
}
