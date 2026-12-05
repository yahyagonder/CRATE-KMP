//
//  ArchiveEntry.kt
//  crate
//
//  A single entry inside an archive and what PEEK renders for it.
//

package com.inkcreative.crate.models

/// What a PEEK renders, decoded on demand from the archive.
sealed interface PeekContent {
    class Text(val text: String) : PeekContent
    class Binary(val label: String, val bytes: ByteArray) : PeekContent
    class Image(val data: ByteArray) : PeekContent
    class Unavailable(val reason: String) : PeekContent
}

data class ArchiveEntry(
    val path: String,
    val uncompressedBytes: Long,
    val compressedBytes: Long,
    val method: String,
    val modified: String? = null,
    /// Unsigned 32-bit value.
    val crc32: Long? = null,
    val isEncrypted: Boolean = false,
    /// `true` when the format only knows a shared compressed size (solid 7z blocks,
    /// one gzip stream) and `compressedBytes` is this entry's proportional share.
    val compressedIsEstimate: Boolean = false,
) {
    val id: String get() = path
    val name: String = path.split('/').lastOrNull { it.isNotEmpty() } ?: path

    val folder: String
        get() {
            val parts = path.split('/').filter { it.isNotEmpty() }
            return if (parts.size > 1) parts.dropLast(1).joinToString("/") + "/" else "/"
        }

    val isSystemJunk: Boolean = FileKind.isSystemJunk(path)
    val kind: FileKind get() = FileKind.infer(name)

    val savedFraction: Double?
        get() = if (uncompressedBytes > 0) maxOf(0.0, 1 - compressedBytes.toDouble() / uncompressedBytes) else null
}
