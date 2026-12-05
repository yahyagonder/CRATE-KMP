//
//  StagedFile.kt
//  crate
//
//  Pack-mode inputs, options and size estimation.
//

package com.inkcreative.crate.models

import com.inkcreative.crate.platform.PlatformDocuments
import com.inkcreative.crate.platform.PlatformFile
import com.inkcreative.crate.platform.PlatformPrimitives

data class StagedFile(
    val name: String,
    val bytes: Long,
    /// The picked file/document, or the picked folder.
    val source: PlatformFile,
    val isDirectory: Boolean,
    val id: String = PlatformPrimitives.randomId(),
) {
    val isSystemJunk: Boolean get() = FileKind.isSystemJunk(name)
    val kind: FileKind get() = if (isDirectory) FileKind.FOLDER else FileKind.infer(name)

    companion object {
        /// Stats a picked document; folders are walked so their size is the sum of their files.
        fun fromDisk(file: PlatformFile): StagedFile {
            if (!PlatformDocuments.isDirectory(file)) {
                return StagedFile(
                    name = PlatformDocuments.displayName(file),
                    bytes = PlatformDocuments.size(file),
                    source = file,
                    isDirectory = false
                )
            }
            var bytes = 0L
            PlatformDocuments.walk(file) { walked -> bytes += walked.size }
            return StagedFile(
                name = PlatformDocuments.displayName(file),
                bytes = bytes,
                source = file,
                isDirectory = true
            )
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
