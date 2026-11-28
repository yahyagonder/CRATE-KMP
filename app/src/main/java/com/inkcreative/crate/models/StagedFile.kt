//
//  StagedFile.kt
//  crate
//
//  Pack-mode inputs, options and size estimation.
//

package com.inkcreative.crate.models

import android.net.Uri
import com.inkcreative.crate.engine.Documents
import java.util.UUID

data class StagedFile(
    val name: String,
    val bytes: Long,
    /// The picked document, or the picked folder's tree URI.
    val source: Uri,
    val isDirectory: Boolean,
    val id: UUID = UUID.randomUUID(),
) {
    val isSystemJunk: Boolean get() = FileKind.isSystemJunk(name)
    val kind: FileKind get() = if (isDirectory) FileKind.FOLDER else FileKind.infer(name)

    companion object {
        /// Stats a picked document; folders are walked so their size is the sum of their files.
        fun fromDisk(uri: Uri): StagedFile {
            if (!Documents.isTree(uri)) {
                return StagedFile(name = Documents.displayName(uri), bytes = Documents.size(uri), source = uri, isDirectory = false)
            }
            var bytes = 0L
            Documents.walk(uri) { file -> bytes += file.size }
            return StagedFile(name = Documents.treeName(uri), bytes = bytes, source = uri, isDirectory = true)
        }
    }
}

data class PackOptions(
    val archiveName: String,
    val format: ArchiveFormat,
    val level: CompressionLevel,
    val stripJunk: Boolean,
    val scrubMetadata: Boolean,
    val password: String?,
)

object PackEstimator {
    fun estimate(files: List<StagedFile>, format: ArchiveFormat, level: CompressionLevel): Long {
        if (files.isEmpty()) return 0
        val codecEfficiency = when (format) {
            ArchiveFormat.SEVEN_ZIP -> 1.0
            ArchiveFormat.ZIP -> 0.82
            else -> 0.86
        }
        val packed = files.sumOf { file ->
            file.bytes * (1 - file.kind.compressibility * level.strength * codecEfficiency)
        }
        val overhead = files.size * (if (format == ArchiveFormat.TAR_GZ) 512.0 else 96.0) + 64
        return (packed + overhead).toLong()
    }
}
