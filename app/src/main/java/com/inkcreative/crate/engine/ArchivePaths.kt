//
//  ArchivePaths.kt
//  crate
//
//  Path safety rules shared by every engine. (Unique output names live on
//  `DocumentFolder`, which knows what a destination already holds.)
//

package com.inkcreative.crate.engine

object ArchivePaths {
    /// Splits an archive path into safe components; `null` for traversal attempts or empty paths.
    fun sanitize(raw: String): List<String>? {
        val parts = ArrayList<String>()
        for (component in raw.split('/')) {
            if (component.isEmpty() || component == ".") continue
            if (component == "..") return null
            parts += component
        }
        return parts.ifEmpty { null }
    }

    /// `true` only for paths that are already in canonical, traversal-free form.
    fun isSafe(raw: String): Boolean = sanitize(raw)?.joinToString("/") == raw
}
