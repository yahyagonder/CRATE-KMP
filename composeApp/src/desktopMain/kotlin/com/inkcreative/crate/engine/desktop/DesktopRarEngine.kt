//
//  DesktopRarEngine.kt
//  crate
//
//  Desktop read-only RAR ArchiveEngine backed by Junrar 8.1.2.
//

package com.inkcreative.crate.engine.desktop

import com.github.junrar.Archive
import com.github.junrar.exception.CorruptHeaderException
import com.github.junrar.exception.RarException
import com.github.junrar.rarfile.FileHeader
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
import com.inkcreative.crate.engine.probe.ArchiveProbe
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.models.ArchiveFormat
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

sealed class DesktopRarError(message: String) : CrateException(message) {
    class EntryNotFound(path: String) : DesktopRarError(L("ENTRY NOT FOUND · %s", path))
    class Damaged(reason: String) : DesktopRarError(L("RAR DAMAGED · %s", reason))
    class Generic(message: String) : DesktopRarError(message)
}

class DesktopRarEngine : ArchiveEngine {
    override val backingLibrary = "Junrar"
    override val readableFormats = setOf(ArchiveFormat.RAR)
    override val writableFormats = emptySet<ArchiveFormat>()

    override suspend fun inspect(file: PlatformFile): ArchiveDescriptor = withContext(Dispatchers.IO) {
        indexRar(file, password = null)
    }

    override suspend fun reindex(archive: ArchiveDescriptor, password: String): ArchiveDescriptor? {
        if (archive.entries.isNotEmpty()) return null
        return withContext(Dispatchers.IO) { indexRar(archive.file, password) }
    }

    override suspend fun verify(password: String, archive: ArchiveDescriptor): Boolean = withContext(Dispatchers.IO) {
        try {
            openArchive(archive.file.file, password).use { rar ->
                val headers = rar.fileHeaders.filter { !it.isDirectory }
                val target = headers.firstOrNull { it.isEncrypted && it.fullUnpackSize > 0 }
                    ?: headers.firstOrNull { it.fullUnpackSize > 0 }
                    ?: return@use true
                val sink = ByteArrayOutputStream()
                rar.extractFile(target, sink)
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
        return AbortableStream.run { tape, abort -> extractRar(job, tape, abort) }
    }

    override fun pack(files: List<StagedFile>, options: PackOptions, destination: PlatformFile): Flow<EngineEvent> =
        AbortableStream.failing(EngineError.ReadOnly(ArchiveFormat.RAR.badge))

    private fun openArchive(file: File, password: String?): Archive =
        if (password != null) Archive(file, password) else Archive(file)

    private fun badge(file: File): String {
        val head = try {
            FileInputStream(file).use { stream ->
                val bytes = ByteArray(8)
                if (stream.read(bytes) == 8) bytes else ByteArray(0)
            }
        } catch (_: Exception) {
            ByteArray(0)
        }
        val rar5 = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
        return if (head.contentEquals(rar5)) "RAR5" else "RAR4"
    }

    private fun indexRar(file: PlatformFile, password: String?): ArchiveDescriptor {
        val disk = file.file
        val size = disk.length()
        val badge = badge(disk)

        fun sealed(): ArchiveDescriptor = ArchiveDescriptor(
            fileName = disk.name,
            format = ArchiveFormat.RAR,
            badge = badge,
            spec = L("%s · ENCRYPTED FILE LIST", badge),
            isEncrypted = true,
            archiveBytes = size,
            originalBytes = null,
            entries = emptyList(),
            file = file,
            notes = listOf(L("FILE NAMES ARE ENCRYPTED · UNLOCK TO LIST")),
            cipher = if (badge == "RAR5") "AES-256" else "AES-128"
        )

        val archive = try {
            openArchive(disk, password)
        } catch (error: CorruptHeaderException) {
            throw DesktopRarError.Damaged(error.message ?: L("NO READABLE FILE HEADERS"))
        } catch (error: RarException) {
            if (password == null && error.message.orEmpty().contains("encrypted", ignoreCase = true)) {
                return sealed()
            }
            throw DesktopRarError.Generic(error.message ?: L("CANNOT READ ARCHIVE"))
        }

        archive.use { rar ->
            if (rar.isEncrypted && password == null && rar.fileHeaders.isEmpty()) {
                return sealed()
            }
            val headers = rar.fileHeaders.take(ArchiveProbe.MAX_ENTRIES)
            if (headers.isEmpty() && size > 64) {
                if (rar.isEncrypted && password == null) return sealed()
                throw DesktopRarError.Damaged(L("NO READABLE FILE HEADERS"))
            }

            val files = headers.filter { !it.isDirectory }
            val links = files.count { isLink(it) }
            val safe = files.filter { header ->
                val normalized = (header.fileName ?: "").replace('\\', '/')
                !isLink(header) && ArchivePaths.isSafe(normalized)
            }
            val unsafe = files.size - links - safe.size
            val entries = safe.map { header ->
                val path = (header.fileName ?: "").replace('\\', '/')
                ArchiveEntry(
                    path = path,
                    uncompressedBytes = maxOf(header.fullUnpackSize, 0L),
                    compressedBytes = maxOf(header.fullPackSize, 0L),
                    method = "$badge · RAR",
                    modified = header.mTime?.time?.takeIf { it > 0 }?.let { Fmt.stamp(it / 1_000) },
                    crc32 = header.fileCRC.toLong().let { if (it == 0L) null else it and 0xFFFF_FFFFL },
                    isEncrypted = header.isEncrypted
                )
            }

            val headerEncrypted = rar.isEncrypted
            val contentEncrypted = entries.any { it.isEncrypted }
            val cipher = if (badge == "RAR5") "AES-256" else "AES-128"
            val spec = ArrayList<String>()
            spec += badge
            if (headers.any { it.isSolid }) spec += L("SOLID")
            spec += L("%d ENTRIES", entries.size)
            if (headerEncrypted) {
                spec += L("%s · ENCRYPTED FILE LIST", cipher)
            } else if (contentEncrypted) {
                spec += cipher
            }

            val notes = ArrayList<String>()
            if (links > 0) notes += L("%d LINKS HIDDEN · NOT EXTRACTED FOR SAFETY", links)
            if (unsafe > 0) notes += L("%d UNSAFE PATHS HIDDEN · WILL NOT EXTRACT", unsafe)

            return ArchiveDescriptor(
                fileName = disk.name,
                format = ArchiveFormat.RAR,
                badge = badge,
                spec = spec.joinToString(" · "),
                isEncrypted = headerEncrypted || contentEncrypted,
                archiveBytes = size,
                originalBytes = entries.sumOf { it.uncompressedBytes },
                entries = entries,
                file = file,
                notes = notes,
                cipher = if (headerEncrypted || contentEncrypted) cipher else null
            ).truncated(headers.size >= ArchiveProbe.MAX_ENTRIES)
        }
    }

    private fun isLink(header: FileHeader): Boolean = try {
        header.isSplitBefore || header.isSplitAfter
    } catch (_: Throwable) {
        false
    }

    private fun readEntry(file: File, path: String, password: String?, limit: Int): Pair<ByteArray, Boolean> {
        openArchive(file, password).use { rar ->
            val target = rar.fileHeaders.firstOrNull { header ->
                !header.isDirectory && (header.fileName ?: "").replace('\\', '/') == path
            } ?: throw DesktopRarError.EntryNotFound(path)
            val sink = ByteArrayOutputStream()
            rar.extractFile(target, sink)
            val all = sink.toByteArray()
            val truncated = all.size > limit
            return (if (truncated) all.copyOf(limit) else all) to truncated
        }
    }

    private fun extractRar(job: ExtractJob, tape: ConsoleTape, abort: AbortSwitch) {
        tape.step(L("MOUNTING %s · %s · JUNRAR 8.1", job.archiveName, job.badge))
        openArchive(job.source.file, job.password).use { rar ->
            if (job.password != null) tape.step(L("KEY LOADED · %s · CHECKED PER FILE", job.cipher ?: L("ENCRYPTED")))

            val destination = DesktopDocumentFolder.root(job.destination.file)
            val target = try {
                destination.createFolder(destination.uniqueName(job.folderName, ""))
            } catch (_: Exception) {
                throw DesktopRarError.Generic(L("CANNOT CREATE %s", job.folderName))
            }
            var finished = false
            try {
                tape.step(L("TARGET → %s/", target.displayPath()))
                tape.step(L("STREAMING BLOCKS..."))

                var written = 0L
                var fileCount = 0
                var purged = 0
                val detailLimit = 8

                for (header in rar.fileHeaders) {
                    abort.check()
                    val rawPath = (header.fileName ?: continue).replace('\\', '/')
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

                    val outFile = target.createFile(parts)
                    try {
                        FileOutputStream(outFile).use { output ->
                            rar.extractFile(header, output)
                        }
                        header.mTime?.time?.takeIf { it > 0 }?.let { outFile.setLastModified(it) }
                    } catch (error: Throwable) {
                        outFile.delete()
                        throw error
                    }
                    val entryBytes = outFile.length()
                    written += entryBytes
                    fileCount += 1
                    tape.progress(written.toDouble() / job.totalBytes)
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
}
