//
//  DesktopDocumentFolder.kt
//  crate
//

package com.inkcreative.crate.engine.desktop

import java.io.File
import java.io.IOException

internal class DesktopDocumentFolder private constructor(val root: File) {
    fun uniqueName(stem: String, suffix: String): String {
        val taken = root.list()?.toHashSet() ?: emptySet()
        var candidate = stem + suffix
        var attempt = 2
        while (candidate in taken) {
            candidate = "$stem $attempt$suffix"
            attempt += 1
        }
        return candidate
    }

    fun createFolder(name: String): DesktopDocumentFolder {
        val dir = File(root, name)
        if (!dir.mkdirs() && !dir.isDirectory) {
            throw IOException("CANNOT CREATE $name")
        }
        return DesktopDocumentFolder(dir)
    }

    fun folder(parts: List<String>): DesktopDocumentFolder {
        var current = root
        for (part in parts) {
            current = File(current, part)
            if (!current.mkdirs() && !current.isDirectory) {
                throw IOException("CANNOT CREATE $part")
            }
        }
        return DesktopDocumentFolder(current)
    }

    fun createFile(parts: List<String>): File {
        val parent = if (parts.size > 1) folder(parts.dropLast(1)).root else root
        val file = File(parent, parts.last())
        if (file.exists() && !file.delete()) throw IOException("CANNOT CREATE ${parts.last()}")
        return file
    }

    fun createFile(name: String): File = createFile(listOf(name))

    fun delete() {
        root.deleteRecursively()
    }

    fun displayPath(child: String? = null): String {
        val parts = root.absolutePath.split(File.separatorChar).filter { it.isNotEmpty() }
        val components = if (child != null) parts + child else parts
        return "…/" + components.takeLast(2).joinToString("/")
    }

    companion object {
        fun root(dir: File): DesktopDocumentFolder = DesktopDocumentFolder(dir)
    }
}
