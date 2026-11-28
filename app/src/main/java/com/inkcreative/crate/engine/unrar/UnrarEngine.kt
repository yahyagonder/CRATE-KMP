//
//  UnrarEngine.kt
//  crate
//
//  The RAR engine (RAR 1.5 through RAR5/7): listing (including encrypted
//  file lists), key checks, PEEK and selective extraction through RARLAB's
//  UnRAR library. RAR stays read-only: the UnRAR license forbids re-creating
//  the compressor.
//

package com.inkcreative.crate.engine.unrar

import android.net.Uri
import android.os.ParcelFileDescriptor
import com.inkcreative.crate.engine.AbortSwitch
import com.inkcreative.crate.engine.AbortableStream
import com.inkcreative.crate.engine.ArchiveEngine
import com.inkcreative.crate.engine.ArchivePaths
import com.inkcreative.crate.engine.ConsoleTape
import com.inkcreative.crate.engine.CrateException
import com.inkcreative.crate.engine.DocumentFolder
import com.inkcreative.crate.engine.Documents
import com.inkcreative.crate.engine.EngineError
import com.inkcreative.crate.engine.EngineEvent
import com.inkcreative.crate.engine.ExtractJob
import com.inkcreative.crate.engine.ExtractScope
import com.inkcreative.crate.engine.NativeProgress
import com.inkcreative.crate.engine.ThrottledProgress
import com.inkcreative.crate.engine.probe.ArchiveProbe
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.models.ArchiveFormat
import com.inkcreative.crate.models.FileKind
import com.inkcreative.crate.models.PackOptions
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.models.StagedFile
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.FileInputStream

// MARK: - Engine

class UnrarEngine : ArchiveEngine {
    override val backingLibrary = "UnRAR"
    override val readableFormats = setOf(ArchiveFormat.RAR)
    override val writableFormats = emptySet<ArchiveFormat>()

    override suspend fun inspect(uri: Uri): ArchiveDescriptor = withContext(Dispatchers.IO) { UnrarIO.index(uri, password = null) }

    override suspend fun reindex(archive: ArchiveDescriptor, password: String): ArchiveDescriptor? {
        if (archive.entries.isNotEmpty()) return null
        return withContext(Dispatchers.IO) { UnrarIO.index(archive.uri, password) }
    }

    override suspend fun verify(password: String, archive: ArchiveDescriptor): Boolean =
        withContext(Dispatchers.IO) { UnrarIO.verify(archive.uri, password) }

    override suspend fun peek(entry: ArchiveEntry, archive: ArchiveDescriptor, password: String?): PeekContent {
        if (archive.isEncrypted && password == null) throw EngineError.Locked()
        return withContext(Dispatchers.IO) {
            val limit = if (FileKind.infer(entry.name) == FileKind.IMAGE) 8_000_000 else ArchiveProbe.TEXT_PEEK_LIMIT
            val (bytes, truncated) = UnrarIO.readEntry(archive.uri, entry.path, password, limit)
            ArchiveProbe.render(bytes, entry.name, truncated)
        }
    }

    override fun extract(scope: ExtractScope, archive: ArchiveDescriptor, password: String?, destination: Uri): Flow<EngineEvent> {
        if (archive.isEncrypted && password == null) return AbortableStream.failing(EngineError.Locked())
        val job = ExtractJob(scope, archive, password, destination)
        return AbortableStream.run { tape, abort -> UnrarIO.extract(job, tape, abort) }
    }

    override fun pack(files: List<StagedFile>, options: PackOptions, destination: Uri): Flow<EngineEvent> =
        AbortableStream.failing(EngineError.ReadOnly(ArchiveFormat.RAR.badge))
}

// MARK: - Errors

sealed class RarError(message: String) : CrateException(message) {
    class Code(val code: Int) : RarError(UnrarIO.describe(code))
    class EntryNotFound(path: String) : RarError(L("ENTRY NOT FOUND · %s", path))
    class MissingVolume : RarError(L("MULTI-VOLUME · NEXT PART NOT ACCESSIBLE"))
    class Damaged(reason: String) : RarError(L("RAR DAMAGED · %s", reason))
}

// MARK: - UnRAR Session

/// Constants mirrored from unrar/crate_unrar.h (which checks them against UnRAR's dll.hpp).
internal object Rar {
    // Result codes (ERAR_*).
    const val OK = 0
    const val END_ARCHIVE = 10
    const val NO_MEMORY = 11
    const val BAD_DATA = 12
    const val BAD_ARCHIVE = 13
    const val UNKNOWN_FORMAT = 14
    const val EOPEN = 15
    const val ECREATE = 16
    const val ECLOSE = 17
    const val EREAD = 18
    const val EWRITE = 19
    const val MISSING_PASSWORD = 22
    const val EREFERENCE = 23
    const val BAD_PASSWORD = 24
    const val LARGE_DICT = 25

    // Per-file flags (RHDF_*).
    const val FILE_SPLIT_BEFORE = 0x01
    const val FILE_ENCRYPTED = 0x04
    const val FILE_DIRECTORY = 0x20

    // Archive flags (ROADF_*).
    const val ARCHIVE_VOLUME = 0x0001
    const val ARCHIVE_SOLID = 0x0008
    const val ARCHIVE_RECOVERY = 0x0040
    const val ARCHIVE_ENC_HEADERS = 0x0080
    const val ARCHIVE_FIRST_VOLUME = 0x0100

    // Session state bits (unrar_jni.c).
    const val STATE_MISSING_VOLUME = 1
    const val STATE_LARGE_DICTIONARY = 2
    const val STATE_TRUNCATED = 4
    const val STATE_WRITE_FAILED = 8
}

internal class RarItem(
    val path: String,
    val size: Long,
    val packed: Long,
    val flags: Int,
    /// Unsigned 32-bit value.
    val crc: Long,
    val method: Int,
    val version: Int,
    val redirect: Int,
    /// Seconds since 1970, or `null` when the archive stores no time.
    val modified: Long?,
) {
    val isDirectory: Boolean get() = flags and Rar.FILE_DIRECTORY != 0
    val isEncrypted: Boolean get() = flags and Rar.FILE_ENCRYPTED != 0

    /// Symlinks, junctions, hard links and file copies: never extracted, for safety.
    val isLink: Boolean get() = redirect != 0
    val continuesFromPreviousVolume: Boolean get() = flags and Rar.FILE_SPLIT_BEFORE != 0
}

/// One open archive handle and the descriptor behind it. Not thread-safe; used from a
/// single background thread (`abort` aside, which only raises a flag).
internal class RarSession(
    uri: Uri,
    extract: Boolean,
    password: String?,
    progress: NativeProgress? = null,
    totalBytes: Long = 0,
) : Closeable {
    private val descriptor: ParcelFileDescriptor = Documents.openRead(uri)
    private val handle: Long
    private val info = LongArray(8)
    val archiveFlags: Int

    init {
        val out = IntArray(2)
        handle = UnrarNative.open(descriptor.fd, extract, password, progress, totalBytes, out)
        if (handle == 0L) {
            descriptor.close()
            throw RarError.Code(if (out[1] == Rar.OK) Rar.EOPEN else out[1])
        }
        archiveFlags = out[0]
    }

    fun has(flag: Int): Boolean = archiveFlags and flag != 0

    fun nextHeader(): Int = UnrarNative.readHeader(handle)

    val current: RarItem
        get() {
            UnrarNative.info(handle, info)
            val filetime = info[7]
            return RarItem(
                path = UnrarNative.name(handle) ?: "",
                size = info[0],
                packed = info[1],
                flags = info[2].toInt(),
                crc = info[3],
                method = info[4].toInt(),
                version = info[5].toInt(),
                redirect = info[6].toInt(),
                // FILETIME: 100 ns ticks since 1601-01-01 UTC.
                modified = if (filetime > 0) filetime / 10_000_000 - 11_644_473_600 else null
            )
        }

    fun skip(): Int = UnrarNative.skip(handle)

    /// Test-decodes the current file (checking its checksum), writing the bytes to `outFd` if given.
    fun test(outFd: Int = -1): Int = UnrarNative.test(handle, outFd)

    /// Decodes up to `limit` bytes of the current file into memory; the second value is the result code.
    fun capture(limit: Int): Pair<ByteArray, Int> {
        val out = IntArray(1)
        val bytes = UnrarNative.capture(handle, limit, out) ?: ByteArray(0)
        return bytes to out[0]
    }

    fun abort() = UnrarNative.abort(handle)

    private fun state(bit: Int): Boolean = UnrarNative.state(handle) and bit != 0
    val missingVolume: Boolean get() = state(Rar.STATE_MISSING_VOLUME)
    val refusedLargeDictionary: Boolean get() = state(Rar.STATE_LARGE_DICTIONARY)
    val truncated: Boolean get() = state(Rar.STATE_TRUNCATED)
    val writeFailed: Boolean get() = state(Rar.STATE_WRITE_FAILED)

    override fun close() {
        UnrarNative.close(handle)
        descriptor.close()
    }
}

// MARK: - Operations

internal object UnrarIO {
    val version: String get() = "UNRAR ${String(UnrarNative.version(), Charsets.UTF_8)}"

    fun describe(code: Int): String = when (code) {
        Rar.NO_MEMORY -> L("OUT OF MEMORY")
        Rar.BAD_DATA -> L("CHECKSUM MISMATCH · DATA DAMAGED OR WRONG KEY")
        Rar.BAD_ARCHIVE -> L("RAR DAMAGED · NOT A VALID ARCHIVE")
        Rar.UNKNOWN_FORMAT -> L("UNSUPPORTED RAR FORMAT")
        Rar.EOPEN -> L("CANNOT OPEN ARCHIVE OR NEXT VOLUME")
        Rar.ECREATE -> L("CANNOT CREATE OUTPUT FILE")
        Rar.ECLOSE -> L("CANNOT CLOSE FILE")
        Rar.EREAD -> L("READ ERROR")
        Rar.EWRITE -> L("WRITE ERROR")
        Rar.MISSING_PASSWORD -> L("ARCHIVE IS LOCKED · KEY REQUIRED")
        Rar.BAD_PASSWORD -> L("KEY REJECTED")
        Rar.EREFERENCE -> L("LINKED SOURCE FILE MISSING")
        Rar.LARGE_DICT -> L("DICTIONARY TOO LARGE FOR THIS DEVICE")
        else -> L("UNRAR ERROR %d", code)
    }

    private fun badge(uri: Uri): String {
        val head = try {
            Documents.openRead(uri).use { descriptor ->
                val bytes = ByteArray(8)
                val count = FileInputStream(descriptor.fileDescriptor).read(bytes)
                if (count == 8) bytes else ByteArray(0)
            }
        } catch (_: Exception) {
            ByteArray(0)
        }
        val rar5 = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
        return if (head.contentEquals(rar5)) "RAR5" else "RAR4"
    }

    private fun methodName(item: RarItem): String {
        val level = when (item.method) {
            0x30 -> "STORE"
            0x31 -> "FASTEST"
            0x32 -> "FAST"
            0x33 -> "NORMAL"
            0x34 -> "GOOD"
            else -> "BEST"
        }
        // Unpack versions as RAR users know them: 15 = RAR 1.5, 20/26 = RAR2, 29 = RAR3/4, 50 = RAR5, 70 = RAR7.
        val format = when {
            item.version >= 70 -> "RAR7"
            item.version >= 50 -> "RAR5"
            item.version >= 29 -> "RAR3"
            item.version >= 20 -> "RAR2"
            else -> "RAR1.5"
        }
        return "$format · $level"
    }

    // MARK: Index

    fun index(uri: Uri, password: String?): ArchiveDescriptor {
        val name = Documents.displayName(uri)
        val size = Documents.size(uri)
        val badge = badge(uri)
        // UnRAR reports a missing key (encrypted file list) separately from damage, so a
        // corrupt archive is rejected instead of prompting for a password.
        fun sealed(): ArchiveDescriptor = ArchiveDescriptor(
            fileName = name, format = ArchiveFormat.RAR, badge = badge, spec = L("%s · ENCRYPTED FILE LIST", badge),
            isEncrypted = true, archiveBytes = size, originalBytes = null, entries = emptyList(),
            uri = uri, notes = listOf(L("FILE NAMES ARE ENCRYPTED · UNLOCK TO LIST")),
            cipher = if (badge == "RAR5") "AES-256" else "AES-128"
        )

        val session = try {
            RarSession(uri, extract = false, password = password)
        } catch (error: RarError.Code) {
            if (error.code == Rar.MISSING_PASSWORD && password == null) return sealed()
            throw error
        }

        session.use {
            val items = ArrayList<RarItem>()
            val notes = ArrayList<String>()
            while (items.size < ArchiveProbe.MAX_ENTRIES) {
                val code = session.nextHeader()
                if (code == Rar.END_ARCHIVE) break
                if (code == Rar.MISSING_PASSWORD && password == null) return sealed()
                if (code != Rar.OK) throw RarError.Code(code)
                val item = session.current
                if (!item.continuesFromPreviousVolume) items += item
                val skipped = session.skip()
                if (skipped != Rar.OK) {
                    if (!session.missingVolume) throw RarError.Code(skipped)
                    notes += L("NEXT VOLUME NOT ACCESSIBLE · LISTING STOPS AT THIS PART")
                    break
                }
            }
            // A broken header size makes UnRAR see a quiet end of archive. An empty RAR is a few
            // dozen bytes, so a larger file with no readable headers is damage, not emptiness.
            if (items.isEmpty() && size > 64) throw RarError.Damaged(L("NO READABLE FILE HEADERS"))

            val files = items.filter { !it.isDirectory }
            val links = files.count { it.isLink }
            val safe = files.filter { !it.isLink && ArchivePaths.isSafe(it.path) }
            val unsafe = files.size - links - safe.size
            // Every RAR file has its own packed size, even in solid archives: no estimates needed.
            val entries = safe.map { item ->
                ArchiveEntry(
                    path = item.path,
                    uncompressedBytes = maxOf(item.size, 0),
                    compressedBytes = maxOf(item.packed, 0),
                    method = methodName(item),
                    modified = item.modified?.let(Fmt::stamp),
                    crc32 = if (item.crc == 0L) null else item.crc,
                    isEncrypted = item.isEncrypted
                )
            }

            val headerEncrypted = session.has(Rar.ARCHIVE_ENC_HEADERS)
            val contentEncrypted = entries.any { it.isEncrypted }
            val cipher = if (badge == "RAR5") "AES-256" else "AES-128"
            val spec = ArrayList<String>()
            spec += badge
            if (session.has(Rar.ARCHIVE_SOLID)) spec += L("SOLID")
            if (session.has(Rar.ARCHIVE_VOLUME)) spec += L("MULTI-VOLUME")
            spec += L("%d ENTRIES", entries.size)
            if (headerEncrypted) {
                spec += L("%s · ENCRYPTED FILE LIST", cipher)
            } else if (contentEncrypted) {
                spec += cipher
            }
            if (session.has(Rar.ARCHIVE_RECOVERY)) spec += L("RECOVERY RECORD")
            if (session.has(Rar.ARCHIVE_VOLUME) && !session.has(Rar.ARCHIVE_FIRST_VOLUME)) {
                notes += L("NOT THE FIRST VOLUME · OPEN PART 1 FOR THE FULL INDEX")
            }
            if (links > 0) notes += L("%d LINKS HIDDEN · NOT EXTRACTED FOR SAFETY", links)
            if (unsafe > 0) notes += L("%d UNSAFE PATHS HIDDEN · WILL NOT EXTRACT", unsafe)

            return ArchiveDescriptor(
                fileName = name, format = ArchiveFormat.RAR, badge = badge, spec = spec.joinToString(" · "),
                isEncrypted = headerEncrypted || contentEncrypted, archiveBytes = size,
                originalBytes = entries.sumOf { it.uncompressedBytes },
                entries = entries, uri = uri, notes = notes,
                cipher = if (headerEncrypted || contentEncrypted) cipher else null
            ).truncated(items.size >= ArchiveProbe.MAX_ENTRIES)
        }
    }

    // MARK: Verify & Peek

    /// Test-decodes one encrypted file with the key. RAR5 rejects a wrong key from its
    /// password check value before decoding; RAR4 needs that file's checksum. In a solid
    /// archive the first encrypted file is cheapest to reach; otherwise the smallest.
    fun verify(uri: Uri, password: String): Boolean = try {
        verifyKey(uri, password)
    } catch (_: Exception) {
        false
    }

    private fun verifyKey(uri: Uri, password: String): Boolean {
        // (ordinal, size) of every encrypted file that has bytes to test.
        val candidates = ArrayList<Pair<Int, Long>>()
        var solid = false
        RarSession(uri, extract = false, password = password).use { listing ->
            var ordinal = 0
            while (true) {
                val code = listing.nextHeader()
                if (code == Rar.END_ARCHIVE) break
                if (code != Rar.OK) return false
                val item = listing.current
                // An empty file has no checksum to test, so it can't tell a right key from a wrong one.
                if (item.isEncrypted && !item.isDirectory && !item.isLink && item.size > 0) candidates += ordinal to item.size
                if (listing.skip() != Rar.OK) break
                ordinal += 1
            }
            solid = listing.has(Rar.ARCHIVE_SOLID)
        }
        // No encrypted bytes to test: any encrypted file list already opened with this key,
        // and empty encrypted files decrypt to the same nothing under any key.
        val target = (if (solid) candidates.firstOrNull() else candidates.minByOrNull { it.second }) ?: return true

        RarSession(uri, extract = true, password = password).use { session ->
            for (current in 0..target.first) {
                if (session.nextHeader() != Rar.OK) return false
                if (current == target.first) return session.test() == Rar.OK
                if (session.skip() != Rar.OK) return false
            }
        }
        return false
    }

    fun readEntry(uri: Uri, path: String, password: String?, limit: Int): Pair<ByteArray, Boolean> {
        RarSession(uri, extract = true, password = password).use { session ->
            while (true) {
                val code = session.nextHeader()
                if (code == Rar.END_ARCHIVE) throw RarError.EntryNotFound(path)
                if (code != Rar.OK) throw RarError.Code(code)
                val item = session.current
                if (item.path != path || item.isDirectory) {
                    val skipped = session.skip()
                    if (skipped != Rar.OK) throw RarError.Code(skipped)
                    continue
                }
                val (bytes, tested) = session.capture(limit)
                // Stopping early for PEEK makes UnRAR report a user break; the bytes are still good.
                val truncated = session.truncated
                if (tested != Rar.OK && !truncated) throw RarError.Code(tested)
                return bytes to truncated
            }
        }
    }

    // MARK: Extract

    fun extract(job: ExtractJob, tape: ConsoleTape, abort: AbortSwitch) {
        tape.step(L("MOUNTING %s · %s · %s", job.archiveName, job.badge, version))
        val progress = ThrottledProgress(emit = tape.emit)
        RarSession(job.source, extract = true, password = job.password, progress = progress, totalBytes = job.totalBytes).use { session ->
            abort.arm { session.abort() }
            try {
                if (job.password != null) tape.step(L("KEY LOADED · %s · CHECKED PER FILE", job.cipher ?: L("ENCRYPTED")))

                val destination = DocumentFolder.root(job.destination)
                val target = try {
                    destination.createFolder(destination.uniqueName(job.folderName, ""))
                } catch (_: java.io.IOException) {
                    throw RarError.Code(Rar.ECREATE)
                }
                var finished = false
                try {
                    tape.step(L("TARGET → %s/", target.displayPath()))
                    tape.step(if (session.has(Rar.ARCHIVE_SOLID)) L("STREAMING BLOCKS... · SOLID DECODE") else L("STREAMING BLOCKS..."))

                    val written = ArrayList<RarItem>()
                    var skippedLinks = 0
                    var purged = 0
                    fun fail(code: Int): Throwable = when {
                        abort.isTripped -> CancellationException("ABORTED")
                        session.missingVolume -> RarError.MissingVolume()
                        session.refusedLargeDictionary -> RarError.Code(Rar.LARGE_DICT)
                        session.writeFailed -> RarError.Code(Rar.EWRITE)
                        code == Rar.BAD_DATA && job.password == null -> RarError.Damaged(L("CHECKSUM MISMATCH"))
                        code == Rar.MISSING_PASSWORD -> EngineError.Locked()
                        else -> RarError.Code(code)
                    }

                    while (true) {
                        val code = session.nextHeader()
                        if (code == Rar.END_ARCHIVE) break
                        if (code != Rar.OK) throw fail(code)
                        val item = session.current
                        val wanted = !item.continuesFromPreviousVolume && job.includes(item.path)
                        if (!item.isDirectory && !item.continuesFromPreviousVolume && job.isPurged(item.path)) purged += 1
                        val parts = ArchivePaths.sanitize(item.path)
                        if (!wanted || item.isDirectory || item.isLink || parts == null || parts.joinToString("/") != item.path) {
                            if (wanted && item.isLink) skippedLinks += 1
                            if (item.isDirectory && job.includeFolders && !item.continuesFromPreviousVolume && ArchivePaths.isSafe(item.path)) {
                                // Keeps folders that hold no files; file paths create the rest.
                                target.folder(item.path.split('/'))
                            }
                            val skipped = session.skip()
                            if (skipped != Rar.OK) throw fail(skipped)
                            continue
                        }
                        val file = try {
                            target.createFile(parts)
                        } catch (_: java.io.IOException) {
                            throw RarError.Code(Rar.ECREATE)
                        }
                        // UnRAR decodes and checks the file; the shim streams the bytes into the document.
                        val extracted = Documents.openWrite(file).use { descriptor ->
                            val result = session.test(descriptor.fd)
                            if (result == Rar.OK) item.modified?.let { Documents.stamp(descriptor, it) }
                            result
                        }
                        if (extracted != Rar.OK) throw fail(extracted)
                        written += item
                        if (written.size <= 8) {
                            tape.detail("${parts.last()}  ${Fmt.bytes(maxOf(item.size, 0))}")
                        }
                    }
                    abort.check()
                    if (written.isEmpty()) {
                        tape.step(L("NOTHING TO EXTRACT · SELECTION NOT IN ARCHIVE"))
                        return
                    }
                    finished = true

                    if (written.size > 8) tape.detail(L("+%d MORE", written.size - 8))
                    if (skippedLinks > 0) tape.detail(L("⚠ %d LINK ENTRIES SKIPPED FOR SAFETY", skippedLinks))
                    if (job.skippedJunk + purged > 0) tape.step(L("PURGING .DS_STORE... · %d SKIPPED", job.skippedJunk + purged))
                    // UnRAR checks every file's CRC32 or BLAKE2sp while decoding; a mismatch fails above.
                    val hash = if (written.any { it.crc == 0L }) "BLAKE2SP" else "CRC32"
                    tape.step(L("VERIFYING %s... · %d/%d MATCH", hash, written.size, written.size))
                    tape.progress(1.0)
                    val bytes = written.sumOf { maxOf(it.size, 0) }
                    tape.step(L("WROTE %s FILES · %s → %s/", Fmt.index(written.size), Fmt.bytes(bytes), target.name))
                    tape.output(target.uri)
                } finally {
                    // The folder is ours and brand new; a failed or aborted run leaves nothing behind.
                    if (!finished) target.delete()
                }
            } finally {
                abort.disarm()
            }
        }
    }
}

/// What the About sheet shows for UnRAR.
object UnrarComponents {
    val version: String get() = UnrarIO.version
}
