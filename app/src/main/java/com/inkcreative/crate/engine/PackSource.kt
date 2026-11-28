//
//  PackSource.kt
//  crate
//
//  Staged files flattened into archive paths; shared by every packer.
//

package com.inkcreative.crate.engine

import android.net.Uri
import com.inkcreative.crate.models.FileKind
import com.inkcreative.crate.models.StagedFile

class PackSource(val uri: Uri, val path: String, val size: Long, val isJunk: Boolean, val modifiedMillis: Long) {
    companion object {
        /// Walks staged folders into individual files, keeping hidden files so junk
        /// can be reported, and de-duplicates clashing archive paths.
        fun expand(files: List<StagedFile>): List<PackSource> {
            val sources = ArrayList<PackSource>()
            val used = HashSet<String>()

            fun add(uri: Uri, path: String, size: Long, modifiedMillis: Long) {
                var unique = path
                var attempt = 2
                while (!used.add(unique)) {
                    unique = "$path $attempt"
                    attempt += 1
                }
                sources += PackSource(uri, unique, size, FileKind.isSystemJunk(unique), modifiedMillis)
            }

            for (file in files) {
                if (!file.isDirectory) {
                    add(file.source, file.name, file.bytes, Documents.modifiedMillis(file.source) ?: 0)
                    continue
                }
                Documents.walk(file.source) { child ->
                    add(child.uri, (listOf(file.name) + child.relativePath).joinToString("/"), child.size, child.modifiedMillis)
                }
            }
            return sources
        }
    }
}
