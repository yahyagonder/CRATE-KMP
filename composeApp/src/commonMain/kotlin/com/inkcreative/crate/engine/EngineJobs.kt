//
//  EngineJobs.kt
//  crate
//
//  What to extract or pack, resolved once and handed to whichever engine runs it.
//

package com.inkcreative.crate.engine

import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.models.ArchiveFormat
import com.inkcreative.crate.models.FileKind
import com.inkcreative.crate.models.PackOptions
import com.inkcreative.crate.models.StagedFile
import com.inkcreative.crate.platform.PlatformFile

/// Which part of an archive an extraction covers.
sealed interface ExtractScope {
    /// The whole archive, read straight from the file. This includes entries past
    /// the on-screen index cap, so EXTRACT ALL never silently drops files.
    class Everything(val skipJunk: Boolean) : ExtractScope

    /// Exactly these entries (a selection, or what a search filter shows).
    class Entries(val entries: List<ArchiveEntry>) : ExtractScope
}

class ExtractJob(
    scope: ExtractScope,
    archive: ArchiveDescriptor,
    val password: String?,
    val destination: PlatformFile,
) {
    val source: PlatformFile = archive.file
    val folderName: String = archive.stem
    val archiveName: String = archive.fileName
    val badge: String = archive.badge
    val format: ArchiveFormat = archive.format
    val cipher: String? = archive.cipher

    /// `null` extracts every file in the archive.
    val paths: Set<String>?

    /// Skip system junk while extracting everything.
    val skipJunk: Boolean

    /// The scope is the whole archive, so empty folders are recreated too.
    val includeFolders: Boolean

    /// For a bare `.gz`/`.xz`/`.bz2`, raw readers have no member name; use the indexed one.
    val singleMemberName: String? = if (archive.format.isSingleStream) archive.entries.firstOrNull()?.name else null
    val totalBytes: Long

    /// Junk files left out of an explicit selection (EXTRACT ALL counts its own as it goes).
    val skippedJunk: Int

    init {
        when (scope) {
            is ExtractScope.Everything -> {
                paths = null
                skipJunk = scope.skipJunk
                includeFolders = true
                val listed = archive.entries.sumOf { it.uncompressedBytes }
                totalBytes = maxOf(if (archive.isIndexTruncated) archive.originalBytes ?: listed else listed, 1)
                skippedJunk = 0
            }
            is ExtractScope.Entries -> {
                paths = scope.entries.mapTo(HashSet()) { it.path }
                skipJunk = false
                includeFolders = scope.entries.size == archive.entries.size && !archive.isIndexTruncated
                totalBytes = maxOf(scope.entries.sumOf { it.uncompressedBytes }, 1)
                skippedJunk = archive.junkCount - scope.entries.count { it.isSystemJunk }
            }
        }
    }

    /// Whether an archive path is part of this job. Junk dropped by `skipJunk` is
    /// reported through `isPurged` so engines can count it.
    fun includes(path: String): Boolean = (paths?.contains(path) ?: true) && !isPurged(path)

    fun isPurged(path: String): Boolean = skipJunk && FileKind.isSystemJunk(path)
}

class PackJob(
    val files: List<StagedFile>,
    val options: PackOptions,
    val destination: PlatformFile,
)
