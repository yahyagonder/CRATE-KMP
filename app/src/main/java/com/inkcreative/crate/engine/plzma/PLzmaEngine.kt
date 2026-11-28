//
//  PLzmaEngine.kt
//  crate
//
//  The 7z engine: listing (including encrypted file lists), PEEK,
//  selective extraction and solid LZMA2 packing with AES-256 content and
//  header encryption, backed by PLzmaSDK's C API (libplzma, built into libcrate.so).
//
//  libplzma writes to paths, and Android destinations are documents. So 7z
//  output is produced in the app's private cache first and then copied into
//  the folder the user picked; archives and pack sources are still read
//  straight from their documents.
//

package com.inkcreative.crate.engine.plzma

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
import com.inkcreative.crate.engine.NativeProgress
import com.inkcreative.crate.engine.PackJob
import com.inkcreative.crate.engine.PackSource
import com.inkcreative.crate.engine.ThrottledProgress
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
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

// MARK: - Engine

class PLzmaEngine : ArchiveEngine {
    override val backingLibrary = "PLzmaSDK"
    override val readableFormats = setOf(ArchiveFormat.SEVEN_ZIP)
    override val writableFormats = setOf(ArchiveFormat.SEVEN_ZIP)

    override suspend fun inspect(uri: Uri): ArchiveDescriptor = withContext(Dispatchers.IO) { PLzmaIO.index(uri, password = null) }

    override suspend fun reindex(archive: ArchiveDescriptor, password: String): ArchiveDescriptor? {
        if (archive.entries.isNotEmpty()) return null
        return withContext(Dispatchers.IO) { PLzmaIO.index(archive.uri, password) }
    }

    override suspend fun verify(password: String, archive: ArchiveDescriptor): Boolean =
        withContext(Dispatchers.IO) { PLzmaIO.verify(archive.uri, password) }

    override suspend fun peek(entry: ArchiveEntry, archive: ArchiveDescriptor, password: String?): PeekContent {
        if (archive.isEncrypted && password == null) throw EngineError.Locked()
        return withContext(Dispatchers.IO) {
            val limit = if (FileKind.infer(entry.name) == FileKind.IMAGE) 8_000_000 else ArchiveProbe.TEXT_PEEK_LIMIT
            val result = PLzmaIO.readItem(archive.uri, entry.path, password, limit)
                ?: return@withContext PeekContent.Unavailable(L("ENTRY EXCEEDS 24 MB INLINE PEEK LIMIT"))
            ArchiveProbe.render(result.first, entry.name, result.second)
        }
    }

    override fun extract(scope: ExtractScope, archive: ArchiveDescriptor, password: String?, destination: Uri): Flow<EngineEvent> {
        if (archive.isEncrypted && password == null) return AbortableStream.failing(EngineError.Locked())
        val job = ExtractJob(scope, archive, password, destination)
        return AbortableStream.run { tape, abort -> PLzmaIO.extract(job, tape, abort) }
    }

    override fun pack(files: List<StagedFile>, options: PackOptions, destination: Uri): Flow<EngineEvent> {
        if (options.format !in writableFormats) return AbortableStream.failing(EngineError.ReadOnly(options.format.badge))
        val job = PackJob(files, options, destination)
        return AbortableStream.run { tape, abort -> PLzmaIO.pack(job, tape, abort) }
    }
}

// MARK: - Errors

sealed class PLzmaError(message: String) : CrateException(message) {
    class Open(message: String) : PLzmaError(L("OPEN FAILED · %s", message))
    class Read(message: String) : PLzmaError(L("DECODE FAILED · %s", message))
    class Write(message: String) : PLzmaError(L("ENCODE FAILED · %s", message))
    class EntryNotFound(path: String) : PLzmaError(L("ENTRY NOT FOUND · %s", path))
}

// MARK: - libplzma Objects

internal class SolidBlock(val number: Int, val packed: Long, var unpacked: Long, var count: Int)

internal class PLzmaItem(
    val index: Int,
    val path: String,
    val size: Long,
    val packSize: Long,
    /// Unsigned 32-bit value.
    val crc: Long,
    val modified: Long,
    val isEncrypted: Boolean,
    val isDirectory: Boolean,
)

/// Owns a decoder and the descriptor it reads the archive from.
internal class PLzmaDecoder(uri: Uri, password: String?, progress: NativeProgress? = null) : Closeable {
    private val descriptor: ParcelFileDescriptor = Documents.openRead(uri)
    private val handle: Long = PLzmaNative.decoderCreate(descriptor.fd, password?.toByteArray(Charsets.UTF_8), progress)

    init {
        if (handle == 0L) {
            descriptor.close()
            throw PLzmaError.Open(L("OUT OF MEMORY"))
        }
        if (!PLzmaNative.decoderIsValid(handle)) {
            val message = PLzmaIO.message(PLzmaNative.decoderError(handle)) ?: L("CANNOT READ ARCHIVE")
            close()
            throw PLzmaError.Open(message)
        }
    }

    val errorMessage: String get() = PLzmaIO.message(PLzmaNative.decoderError(handle)) ?: L("UNKNOWN PLZMA ERROR")

    fun open(): Boolean = PLzmaNative.decoderOpen(handle)

    fun abort() = PLzmaNative.decoderAbort(handle)

    fun items(): List<PLzmaItem> {
        val info = LongArray(6)
        return (0 until PLzmaNative.decoderCount(handle)).mapNotNull { index ->
            if (!PLzmaNative.decoderItemInfo(handle, index, info)) return@mapNotNull null
            PLzmaItem(
                index = index,
                path = PLzmaNative.decoderItemPath(handle, index)?.let { String(it, Charsets.UTF_8) } ?: "",
                size = info[0],
                packSize = info[1],
                crc = info[2],
                modified = info[3],
                isEncrypted = info[4] != 0L,
                isDirectory = info[5] != 0L
            )
        }
    }

    /// Extracts the given items under an app-private `folder`, keeping their archive paths.
    fun extract(indices: List<Int>, folder: File): Boolean =
        PLzmaNative.decoderExtract(handle, indices.toIntArray(), folder.absolutePath.toByteArray(Charsets.UTF_8))

    fun test(indices: List<Int>): Boolean = PLzmaNative.decoderTest(handle, indices.toIntArray())

    fun testAll(): Boolean = PLzmaNative.decoderTest(handle, null)

    /// Decodes one item into memory; `null` if decoding failed.
    fun read(index: Int): ByteArray? = PLzmaNative.decoderRead(handle, index)

    override fun close() {
        PLzmaNative.decoderRelease(handle)
        descriptor.close()
    }
}

/// Owns an encoder writing to an app-private file.
internal class PLzmaEncoder(output: File, progress: NativeProgress, opener: PackSourceOpener) : Closeable {
    private val handle: Long = PLzmaNative.encoderCreate(output.absolutePath.toByteArray(Charsets.UTF_8), progress, opener)

    init {
        if (handle == 0L) throw PLzmaError.Write(L("OUT OF MEMORY"))
        if (!PLzmaNative.encoderIsValid(handle)) {
            val message = PLzmaIO.message(PLzmaNative.encoderError(handle)) ?: L("CANNOT CREATE ENCODER")
            close()
            throw PLzmaError.Write(message)
        }
    }

    val errorMessage: String get() = PLzmaIO.message(PLzmaNative.encoderError(handle)) ?: L("UNKNOWN PLZMA ERROR")

    fun configure(level: Int, password: String?, storeTimestamps: Boolean) =
        PLzmaNative.encoderConfigure(handle, level, password?.toByteArray(Charsets.UTF_8), storeTimestamps)

    /// Queues pack source `index` (resolved through the opener) under `archivePath`.
    fun add(index: Int, archivePath: String) = PLzmaNative.encoderAdd(handle, index, archivePath.toByteArray(Charsets.UTF_8))

    fun compress(): Boolean = PLzmaNative.encoderCompress(handle)

    fun abort() = PLzmaNative.encoderAbort(handle)

    override fun close() = PLzmaNative.encoderRelease(handle)
}

// MARK: - Operations

internal object PLzmaIO {
    private const val PEEK_DECODE_LIMIT = 24_000_000L
    private const val COPY_BLOCK = 256 * 1024

    /// Share of the progress bar given to decoding or encoding; the rest is the copy into the destination.
    private const val CODEC_SHARE = 0.8

    val version: String get() = "PLZMASDK ${String(PLzmaNative.version(), Charsets.UTF_8)}"

    fun message(bytes: ByteArray?): String? = bytes?.let { String(it, Charsets.UTF_8).uppercase(Locale.ROOT) }

    // MARK: Index

    fun index(uri: Uri, password: String?): ArchiveDescriptor {
        val name = Documents.displayName(uri)
        val size = Documents.size(uri)
        PLzmaDecoder(uri, password).use { decoder ->
            if (!decoder.open()) {
                val reason = decoder.errorMessage
                if (password != null) throw PLzmaError.Open(reason)
                // Without a key, the archive's own CRCs say whether it is locked or damaged.
                when (val state = ArchiveProbe.checkSevenZip(uri)) {
                    is SevenZipHeaderState.Corrupt -> throw ProbeError.Corrupt(L("7Z DAMAGED · %s", state.reason))
                    is SevenZipHeaderState.Intact -> {
                        if (!state.encryptedIndex) throw PLzmaError.Open(L("UNSUPPORTED 7Z · %s", reason))
                        return ArchiveDescriptor(
                            fileName = name, format = ArchiveFormat.SEVEN_ZIP, badge = "7Z", spec = L("7Z · AES-256 · ENCRYPTED FILE LIST"),
                            isEncrypted = true, archiveBytes = size, originalBytes = null, entries = emptyList(),
                            uri = uri,
                            notes = listOf(L("FILE NAMES ARE ENCRYPTED · UNLOCK TO LIST")),
                            cipher = "AES-256"
                        )
                    }
                }
            }

            val items = decoder.items().filter { !it.isDirectory }.sortedBy { it.index }
            val blocks = solidBlocks(items)
            val safe = items.filter { ArchivePaths.isSafe(it.path) }
            val unpacked = safe.sumOf { maxOf(it.size, 0) }
            val entries = safe.map { item ->
                val block = blocks.byItem[item.index]
                val solid = (block?.count ?: 1) > 1
                // A solid block has one compressed size for all its files; each file gets a
                // type-weighted share of its own block, flagged as an estimate.
                val compressed = if (solid) blocks.shares[item.index] ?: 0 else maxOf(item.packSize, 0)
                var method = if (solid) L("7Z · SOLID BLOCK %d", block?.number ?: 0) else "7Z"
                if (item.isEncrypted) method += " · AES-256"
                ArchiveEntry(
                    path = item.path,
                    uncompressedBytes = maxOf(item.size, 0),
                    compressedBytes = compressed,
                    method = method,
                    modified = if (item.modified > 0) Fmt.stamp(item.modified) else null,
                    crc32 = item.crc,
                    isEncrypted = item.isEncrypted,
                    compressedIsEstimate = solid
                )
            }

            val headerEncrypted = password != null
            val contentEncrypted = entries.any { it.isEncrypted }
            val spec = ArrayList<String>()
            spec += "7Z"
            if (blocks.isSolid) spec += L("SOLID")
            spec += L("%d ENTRIES", entries.size)
            if (headerEncrypted) {
                spec += L("AES-256 · ENCRYPTED FILE LIST")
            } else if (contentEncrypted) {
                spec += L("AES-256 CONTENT")
            }
            val notes = ArrayList<String>()
            if (items.size > safe.size) notes += L("%d UNSAFE PATHS HIDDEN · WILL NOT EXTRACT", items.size - safe.size)
            return ArchiveDescriptor(
                fileName = name, format = ArchiveFormat.SEVEN_ZIP, badge = "7Z", spec = spec.joinToString(" · "),
                isEncrypted = headerEncrypted || contentEncrypted, archiveBytes = size,
                originalBytes = unpacked, entries = entries, uri = uri, notes = notes,
                cipher = if (headerEncrypted || contentEncrypted) "AES-256" else null
            )
        }
    }

    private class Blocks(val byItem: Map<Int, SolidBlock>, val shares: Map<Int, Long>, val isSolid: Boolean)

    /// libplzma reports a solid block's whole packed size on its first file and 0 on
    /// the rest, so a non-zero packed size marks where each block starts.
    private fun solidBlocks(items: List<PLzmaItem>): Blocks {
        val blocks = ArrayList<SolidBlock>()
        val members = ArrayList<ArrayList<PLzmaItem>>()
        for (item in items) {
            if (item.packSize > 0 || blocks.isEmpty()) {
                blocks += SolidBlock(number = blocks.size + 1, packed = item.packSize, unpacked = 0, count = 0)
                members += ArrayList<PLzmaItem>()
            }
            blocks.last().unpacked += item.size
            blocks.last().count += 1
            members.last() += item
        }
        val byItem = HashMap<Int, SolidBlock>()
        val shares = HashMap<Int, Long>()
        for ((block, group) in blocks.zip(members)) {
            val split = CompressedShares.split(block.packed, group.map { it.size }, group.map { it.path })
            group.forEachIndexed { position, item ->
                byItem[item.index] = block
                shares[item.index] = split[position]
            }
        }
        return Blocks(byItem, shares, blocks.any { it.count > 1 })
    }

    // MARK: Verify & Peek

    /// Opens with the key (which decrypts an encrypted file list) and test-decodes the
    /// first encrypted item, the cheapest one to reach in a solid block.
    fun verify(uri: Uri, password: String): Boolean = try {
        PLzmaDecoder(uri, password).use { decoder ->
            if (!decoder.open()) return false
            val first = decoder.items().filter { it.isEncrypted && !it.isDirectory }.minByOrNull { it.index } ?: return true
            decoder.test(listOf(first.index))
        }
    } catch (_: Exception) {
        false
    }

    /// The item's bytes (capped at `limit`) and whether they were cut; `null` if it is too big to decode inline.
    fun readItem(uri: Uri, path: String, password: String?, limit: Int): Pair<ByteArray, Boolean>? {
        PLzmaDecoder(uri, password).use { decoder ->
            if (!decoder.open()) throw PLzmaError.Open(decoder.errorMessage)
            val item = decoder.items().firstOrNull { it.path == path } ?: throw PLzmaError.EntryNotFound(path)
            if (item.size > PEEK_DECODE_LIMIT) return null
            val bytes = decoder.read(item.index) ?: throw PLzmaError.Read(decoder.errorMessage)
            return (if (bytes.size > limit) bytes.copyOf(limit) else bytes) to (bytes.size > limit)
        }
    }

    // MARK: Extract

    fun extract(job: ExtractJob, tape: ConsoleTape, abort: AbortSwitch) {
        tape.step(L("MOUNTING %s · %s · %s", job.archiveName, job.badge, version))
        val scratch = Documents.newWorkFolder()
        try {
            PLzmaDecoder(job.source, job.password, ThrottledProgress(scale = CODEC_SHARE, emit = tape.emit)).use { decoder ->
                abort.arm { decoder.abort() }
                try {
                    if (!decoder.open()) throw PLzmaError.Open(decoder.errorMessage)
                    if (job.password != null) tape.step(L("KEY ACCEPTED · AES-256 · SHA-256 KEY SCHEDULE"))

                    val all = decoder.items()
                    val files = all.filter { !it.isDirectory && ArchivePaths.isSafe(it.path) }
                    val chosen = files.filter { job.includes(it.path) }
                    val purged = files.count { job.isPurged(it.path) }
                    if (chosen.isEmpty()) {
                        tape.step(L("NOTHING TO EXTRACT · SELECTION NOT IN ARCHIVE"))
                        return
                    }

                    val destination = DocumentFolder.root(job.destination)
                    val target = try {
                        destination.createFolder(destination.uniqueName(job.folderName, ""))
                    } catch (_: java.io.IOException) {
                        throw PLzmaError.Write(L("CANNOT CREATE %s", job.folderName))
                    }
                    var finished = false
                    try {
                        tape.step(L("TARGET → %s/", target.displayPath()))
                        if (job.includeFolders) {
                            // Keeps folders that hold no files; file paths create the rest.
                            for (folder in all) {
                                if (folder.isDirectory && ArchivePaths.isSafe(folder.path)) target.folder(folder.path.split('/'))
                            }
                        }

                        tape.step(L("STREAMING BLOCKS... · LZMA SOLID DECODE"))
                        for (item in chosen.take(8)) {
                            tape.detail("${item.path.split('/').last()}  ${Fmt.bytes(maxOf(item.size, 0))}")
                        }
                        if (chosen.size > 8) tape.detail(L("+%d MORE", chosen.size - 8))

                        val succeeded = decoder.extract(chosen.map { it.index }, scratch)
                        abort.check()
                        if (!succeeded) throw PLzmaError.Read(decoder.errorMessage)

                        // Decoded and CRC-checked in the cache; now hand the files to the destination.
                        val written = chosen.sumOf { maxOf(it.size, 0) }
                        var copied = 0L
                        for (item in chosen) {
                            abort.check()
                            val decoded = File(scratch, item.path)
                            val file = try {
                                target.createFile(item.path.split('/'))
                            } catch (_: java.io.IOException) {
                                throw PLzmaError.Write(L("CANNOT CREATE %s", item.path))
                            }
                            // An empty file may decode to nothing on disk; its document already exists.
                            if (decoded.isFile) {
                                copy(decoded, file, item.modified, abort) { count ->
                                    copied += count
                                    tape.progress(CODEC_SHARE + (1 - CODEC_SHARE) * copied / maxOf(written, 1))
                                }
                                decoded.delete()
                            }
                        }
                        finished = true

                        if (job.skippedJunk + purged > 0) tape.step(L("PURGING .DS_STORE... · %d SKIPPED", job.skippedJunk + purged))
                        tape.step(L("VERIFYING CRC32... · %d/%d MATCH", chosen.size, chosen.size))
                        tape.progress(1.0)
                        tape.step(L("WROTE %s FILES · %s → %s/", Fmt.index(chosen.size), Fmt.bytes(written), target.name))
                        tape.output(target.uri)
                    } finally {
                        // The folder is ours and brand new; a failed or aborted run leaves nothing behind.
                        if (!finished) target.delete()
                    }
                } finally {
                    abort.disarm()
                }
            }
        } finally {
            scratch.deleteRecursively()
        }
    }

    /// Copies an app-private file into a document, keeping its modification time.
    private fun copy(source: File, target: Uri, modified: Long, abort: AbortSwitch, onProgress: (Int) -> Unit) {
        val buffer = ByteArray(COPY_BLOCK)
        FileInputStream(source).use { input ->
            Documents.openWrite(target).use { descriptor ->
                val output = FileOutputStream(descriptor.fileDescriptor)
                while (true) {
                    abort.check()
                    val count = input.read(buffer)
                    if (count <= 0) break
                    output.write(buffer, 0, count)
                    onProgress(count)
                }
                output.flush()
                Documents.stamp(descriptor, modified)
            }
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
        val destination = DocumentFolder.root(job.destination)
        val outputName = destination.uniqueName(stem, options.format.fileExtension)
        val scratch = Documents.newWorkFolder()
        val sealed = File(scratch, "sealed.7z")
        try {
            // Sources are opened one at a time, when libplzma reaches them.
            val opener = PackSourceOpener { index ->
                try {
                    Documents.openRead(payload[index].uri).detachFd()
                } catch (_: Exception) {
                    -1
                }
            }
            PLzmaEncoder(sealed, ThrottledProgress(scale = CODEC_SHARE, emit = tape.emit), opener).use { encoder ->
                encoder.configure(level, options.password, storeTimestamps = !options.scrubMetadata)
                payload.forEachIndexed { index, source ->
                    encoder.add(index, source.path)
                    if (index < 6) {
                        tape.detail("${source.path}  ${Fmt.bytes(source.size)}")
                    }
                }
                if (payload.size > 6) tape.detail(L("+%d MORE", payload.size - 6))

                tape.step(L("STREAMING BLOCKS... → %s", outputName))
                abort.arm { encoder.abort() }
                val succeeded = try {
                    encoder.compress()
                } finally {
                    abort.disarm()
                }
                abort.check()
                if (!succeeded) throw PLzmaError.Write(encoder.errorMessage)
            }

            // Re-open the sealed archive (decrypting its file list) and test every item's CRC.
            val verified = PLzmaDecoder(Uri.fromFile(sealed), options.password).use { decoder ->
                if (!decoder.open()) throw PLzmaError.Read(L("VERIFY · %s", decoder.errorMessage))
                val count = decoder.items().count { !it.isDirectory }
                if (count != payload.size || !decoder.testAll()) {
                    throw PLzmaError.Read(L("VERIFY FOUND %d/%d ENTRIES", count, payload.size))
                }
                count
            }
            tape.step(L("VERIFYING CRC32... · %d/%d MATCH", verified, verified))

            val sealedBytes = sealed.length()
            val output = try {
                destination.createFile(outputName)
            } catch (_: java.io.IOException) {
                throw PLzmaError.Write(L("CANNOT CREATE %s", outputName))
            }
            try {
                var copied = 0L
                copy(sealed, output, modified = 0, abort) { count ->
                    copied += count
                    tape.progress(CODEC_SHARE + (1 - CODEC_SHARE) * copied / maxOf(sealedBytes, 1))
                }
            } catch (error: Throwable) {
                Documents.delete(output)
                throw error
            }

            val saved = if (inputBytes > 0) maxOf(0.0, 1 - sealedBytes.toDouble() / inputBytes) else 0.0
            tape.progress(1.0)
            tape.step(L("SEALED · %s · %s SAVED → %s", Fmt.bytes(sealedBytes), Fmt.percent(saved), destination.displayPath(outputName)))
            tape.output(destination.uri, output)
        } finally {
            scratch.deleteRecursively()
        }
    }
}

/// What the About sheet shows for PLzmaSDK.
object PLzmaComponents {
    val version: String get() = PLzmaIO.version
}
