//
//  ArchiveDescriptor.kt
//  crate
//
//  An archive as CRATE sees it: format, sizes and index.
//

package com.inkcreative.crate.models

import com.inkcreative.crate.platform.PlatformFile
import com.inkcreative.crate.platform.PlatformPrimitives
import com.inkcreative.crate.utilities.L

data class ArchiveDescriptor(
    val fileName: String,
    val format: ArchiveFormat,
    val badge: String,
    val spec: String,
    val isEncrypted: Boolean,
    val archiveBytes: Long,
    /// `null` while the index is encrypted and the archive is still locked.
    val originalBytes: Long?,
    val entries: List<ArchiveEntry>,
    /// The picked file/document, or a local scratch copy of it.
    val file: PlatformFile,
    val notes: List<String> = emptyList(),
    /// The encryption in use, e.g. "AES-256", "AES-128" or "ZIPCRYPTO"; `null` when unencrypted.
    val cipher: String? = null,
    /// The on-screen index stopped at `ArchiveProbe.MAX_ENTRIES`; the archive holds more.
    val isIndexTruncated: Boolean = false,
    val id: String = PlatformPrimitives.randomId(),
) {
    /// Flags an index cut short at the cap, so the UI says so and EXTRACT ALL reads the whole file.
    fun truncated(isTruncated: Boolean): ArchiveDescriptor {
        if (!isTruncated) return this
        val count = PlatformPrimitives.formatInteger(entries.size)
        return copy(
            isIndexTruncated = true,
            notes = notes + L("INDEX SHOWS THE FIRST %s FILES · EXTRACT ALL STILL WRITES EVERY FILE", count)
        )
    }

    val junkCount: Int = entries.count { it.isSystemJunk }

    val savedFraction: Double?
        get() {
            val original = originalBytes ?: return null
            if (original <= 0) return null
            return maxOf(0.0, 1 - archiveBytes.toDouble() / original)
        }

    val stem: String
        get() {
            val lower = fileName.lowercase()
            val suffix = STEM_SUFFIXES.firstOrNull { lower.endsWith(it) } ?: return fileName
            return fileName.dropLast(suffix.length)
        }

    private companion object {
        val STEM_SUFFIXES = listOf(
            ".tar.gz", ".tgz", ".tar.xz", ".txz", ".tar.bz2", ".tbz2", ".tbz",
            ".rar", ".7z", ".zip", ".tar", ".gz", ".xz", ".bz2"
        )
    }
}
