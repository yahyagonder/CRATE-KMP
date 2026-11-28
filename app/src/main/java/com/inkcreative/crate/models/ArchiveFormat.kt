//
//  ArchiveFormat.kt
//  crate
//
//  Supported containers and compression levels.
//

package com.inkcreative.crate.models

import com.inkcreative.crate.utilities.L

enum class ArchiveFormat {
    RAR, SEVEN_ZIP, ZIP, TAR_GZ, TAR_XZ, TAR_BZ2, TAR, GZIP, XZ, BZIP2;

    val badge: String
        get() = when (this) {
            RAR -> "RAR"
            SEVEN_ZIP -> "7Z"
            ZIP -> "ZIP"
            TAR_GZ -> "TAR.GZ"
            TAR_XZ -> "TAR.XZ"
            TAR_BZ2 -> "TAR.BZ2"
            TAR -> "TAR"
            GZIP -> "GZ"
            XZ -> "XZ"
            BZIP2 -> "BZ2"
        }

    val fileExtension: String
        get() = when (this) {
            RAR -> ".rar"
            SEVEN_ZIP -> ".7z"
            ZIP -> ".zip"
            TAR_GZ -> ".tar.gz"
            TAR_XZ -> ".tar.xz"
            TAR_BZ2 -> ".tar.bz2"
            TAR -> ".tar"
            GZIP -> ".gz"
            XZ -> ".xz"
            BZIP2 -> ".bz2"
        }

    val codecName: String
        get() = when (this) {
            RAR -> "RAR5"
            SEVEN_ZIP -> "LZMA2"
            ZIP -> "DEFLATE"
            TAR_GZ, GZIP -> "GZIP"
            TAR_XZ, XZ -> "XZ"
            TAR_BZ2, BZIP2 -> "BZIP2"
            TAR -> "STORE"
        }

    val packCaption: String
        get() = when (this) {
            ZIP -> L("UNIVERSAL")
            SEVEN_ZIP -> L("MAX LZMA2 RATIO")
            TAR_GZ -> L("POSIX / DEV")
            else -> ""
        }

    val supportsAES: Boolean get() = this == ZIP || this == SEVEN_ZIP

    /// One compressed file with no archive structure; libarchive reads it in raw mode.
    val isSingleStream: Boolean get() = this == GZIP || this == XZ || this == BZIP2

    /// A TAR wrapped in one compressed stream: per-file packed sizes are estimates.
    val isCompressedTar: Boolean get() = this == TAR_GZ || this == TAR_XZ || this == TAR_BZ2

    companion object {
        val packable = listOf(ZIP, SEVEN_ZIP, TAR_GZ)

        fun guess(fileName: String): ArchiveFormat? {
            val lower = fileName.lowercase()
            return when {
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> TAR_GZ
                lower.endsWith(".tar.xz") || lower.endsWith(".txz") -> TAR_XZ
                lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") || lower.endsWith(".tbz") -> TAR_BZ2
                lower.endsWith(".rar") -> RAR
                lower.endsWith(".7z") -> SEVEN_ZIP
                lower.endsWith(".zip") -> ZIP
                lower.endsWith(".tar") -> TAR
                lower.endsWith(".gz") -> GZIP
                lower.endsWith(".xz") -> XZ
                lower.endsWith(".bz2") -> BZIP2
                else -> null
            }
        }
    }
}

enum class CompressionLevel {
    STORE, FAST, BALANCED, ULTRA;

    val label: String
        get() = when (this) {
            STORE -> L("STORE") + " (0%)"
            FAST -> L("FAST")
            BALANCED -> L("BALANCED")
            ULTRA -> L("ULTRA")
        }

    /// 0…1 multiplier applied to a file kind's theoretical compressibility.
    val strength: Double
        get() = when (this) {
            STORE -> 0.0
            FAST -> 0.72
            BALANCED -> 0.88
            ULTRA -> 1.0
        }

    fun setting(format: ArchiveFormat): String = when (this) {
        STORE -> L("COPY")
        FAST -> "${format.codecName} L1"
        BALANCED -> "${format.codecName} L${if (format == ArchiveFormat.SEVEN_ZIP) 5 else 6}"
        ULTRA -> "${format.codecName} L9"
    }
}
