//
//  PackSource.kt
//  crate
//
//  Staged files flattened into archive paths; shared by every packer.
//

package com.inkcreative.crate.engine

import com.inkcreative.crate.models.FileKind
import com.inkcreative.crate.models.StagedFile
import com.inkcreative.crate.platform.PlatformDocuments
import com.inkcreative.crate.platform.PlatformFile

class PackSource(
    val file: PlatformFile,
    val path: String,
    val size: Long,
    val isJunk: Boolean,
    val modifiedMillis: Long,
) {
    companion object {
        /// Walks staged folders into individual files, keeping hidden files so junk
        /// can be reported, and de-duplicates clashing archive paths.
        fun expand(files: List<StagedFile>): List<PackSource> {
            val sources = ArrayList<PackSource>()
            val used = HashSet<String>()

            fun add(file: PlatformFile, path: String, size: Long, modifiedMillis: Long) {
                var unique = path
                var attempt = 2
                while (!used.add(unique)) {
                    unique = "$path $attempt"
                    attempt += 1
                }
                sources += PackSource(file, unique, size, FileKind.isSystemJunk(unique), modifiedMillis)
            }

            for (file in files) {
                if (!file.isDirectory) {
                    add(file.source, file.name, file.bytes, PlatformDocuments.modifiedMillis(file.source) ?: 0)
                    continue
                }
                PlatformDocuments.walk(file.source) { child ->
                    add(child.file, (listOf(file.name) + child.relativePath).joinToString("/"), child.size, child.modifiedMillis)
                }
            }
            return sources
        }
    }
}
