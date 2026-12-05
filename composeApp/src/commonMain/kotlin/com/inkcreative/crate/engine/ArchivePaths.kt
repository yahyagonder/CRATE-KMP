//
//  ArchivePaths.kt
//  crate
//
//  Path safety rules shared by every engine.
//

package com.inkcreative.crate.engine

object ArchivePaths {
    /// Splits an archive path into safe components; `null` for traversal attempts or empty paths.
    fun sanitize(raw: String): List<String>? {
        val parts = ArrayList<String>()
        for (component in raw.split('/', '\\')) {
            if (component.isEmpty() || component == ".") continue
            if (component == "..") return null
            // Reject Windows drive-letter prefixes like "C:" inside archive paths.
            if (parts.isEmpty() && component.length >= 2 && component[1] == ':') return null
            parts += component
        }
        return parts.ifEmpty { null }
    }

    /// `true` only for paths that are already in canonical, traversal-free form.
    fun isSafe(raw: String): Boolean = sanitize(raw)?.joinToString("/") == raw
}
