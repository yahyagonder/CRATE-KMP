//
//  PlatformFile.desktop.kt
//  crate
//

package com.inkcreative.crate.platform

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.UUID

actual class PlatformFile(val file: File) {
    actual val pathOrUri: String get() = file.absolutePath
    actual val fallbackName: String get() = file.name.ifEmpty { file.absolutePath }

    override fun equals(other: Any?): Boolean = other is PlatformFile && file.absoluteFile == other.file.absoluteFile
    override fun hashCode(): Int = file.absoluteFile.hashCode()
    override fun toString(): String = file.absolutePath
}

actual object PlatformDocuments {
    private val cacheRoot: File
        get() = File(System.getProperty("java.io.tmpdir"), "crate-cache")

    private val workCache: File
        get() = File(cacheRoot, "work")

    fun newWorkFolder(): File = File(workCache, UUID.randomUUID().toString()).apply { mkdirs() }

    fun newScratchFile(name: String): File {
        val dir = newWorkFolder()
        val safeName = name.replace('/', '_').replace('\\', '_').ifEmpty { "peek.bin" }
        return File(dir, safeName)
    }

    actual fun isDirectory(file: PlatformFile): Boolean = file.file.isDirectory

    actual fun displayName(file: PlatformFile): String = file.file.name.ifEmpty { file.file.absolutePath }

    actual fun size(file: PlatformFile): Long = if (file.file.isFile) file.file.length() else 0L

    actual fun modifiedMillis(file: PlatformFile): Long? =
        file.file.lastModified().takeIf { it > 0 }

    actual fun localize(file: PlatformFile): PlatformFile = file

    actual fun walk(directory: PlatformFile, visit: (WalkedFile) -> Unit) {
        val root = directory.file
        if (!root.isDirectory) return
        fun descend(dir: File, prefix: List<String>) {
            val children = dir.listFiles() ?: return
            for (child in children) {
                val path = prefix + child.name
                if (child.isDirectory) {
                    descend(child, path)
                } else if (child.isFile) {
                    visit(WalkedFile(PlatformFile(child), path, child.length(), child.lastModified()))
                }
            }
        }
        descend(root, emptyList())
    }

    actual fun <T> withRandomAccess(file: PlatformFile, block: (RandomAccessReader, Long) -> T): T =
        RandomAccessFile(file.file, "r").use { raf ->
            val reader = object : RandomAccessReader {
                override fun read(offset: Long, count: Int): ByteArray {
                    if (count <= 0) return ByteArray(0)
                    raf.seek(offset.coerceAtLeast(0L))
                    val buffer = ByteArray(count)
                    var total = 0
                    while (total < count) {
                        val n = raf.read(buffer, total, count - total)
                        if (n <= 0) break
                        total += n
                    }
                    return if (total == count) buffer else buffer.copyOf(total)
                }
            }
            block(reader, raf.length())
        }

    actual fun sha256(file: PlatformFile): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        file.file.inputStream().use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count <= 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02X".format(it) }
    }

    actual fun writeTempFile(fileName: String, bytes: ByteArray): PlatformFile {
        val dir = java.io.File(cacheRoot, "samples").apply { mkdirs() }
        val safeName = fileName.replace('/', '_').replace('\\', '_').ifEmpty { "sample.zip" }
        val target = java.io.File(dir, safeName)
        target.writeBytes(bytes)
        return PlatformFile(target)
    }

    actual fun purgeCaches() {
        cacheRoot.deleteRecursively()
    }
}
