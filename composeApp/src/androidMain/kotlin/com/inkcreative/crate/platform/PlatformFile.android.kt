//
//  PlatformFile.android.kt
//  crate
//

package com.inkcreative.crate.platform

import android.net.Uri
import com.inkcreative.crate.engine.Documents
import java.io.FileInputStream
import java.security.MessageDigest

actual class PlatformFile(val uri: Uri) {
    actual val pathOrUri: String get() = uri.toString()
    actual val fallbackName: String get() = uri.lastPathSegment ?: "file"

    override fun equals(other: Any?): Boolean = other is PlatformFile && uri == other.uri
    override fun hashCode(): Int = uri.hashCode()
    override fun toString(): String = uri.toString()
}

actual object PlatformDocuments {
    actual fun isDirectory(file: PlatformFile): Boolean = Documents.isTree(file.uri)

    actual fun displayName(file: PlatformFile): String =
        if (Documents.isTree(file.uri)) Documents.treeName(file.uri) else Documents.displayName(file.uri)

    actual fun size(file: PlatformFile): Long = Documents.size(file.uri)

    actual fun modifiedMillis(file: PlatformFile): Long? = Documents.modifiedMillis(file.uri)

    actual fun localize(file: PlatformFile): PlatformFile = PlatformFile(Documents.localize(file.uri))

    actual fun walk(directory: PlatformFile, visit: (WalkedFile) -> Unit) {
        Documents.walk(directory.uri) { walked ->
            visit(WalkedFile(PlatformFile(walked.uri), walked.relativePath, walked.size, walked.modifiedMillis))
        }
    }

    actual fun <T> withRandomAccess(file: PlatformFile, block: (RandomAccessReader, Long) -> T): T =
        Documents.openRead(file.uri).use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).channel.use { channel ->
                val reader = object : RandomAccessReader {
                    override fun read(offset: Long, count: Int): ByteArray {
                        if (count <= 0) return ByteArray(0)
                        val buffer = java.nio.ByteBuffer.allocate(count)
                        var position = offset
                        while (buffer.hasRemaining()) {
                            val read = channel.read(buffer, position)
                            if (read <= 0) break
                            position += read
                        }
                        return if (buffer.position() == count) buffer.array() else buffer.array().copyOf(buffer.position())
                    }
                }
                block(reader, channel.size())
            }
        }

    actual fun sha256(file: PlatformFile): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        Documents.openRead(file.uri).use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { input ->
                while (true) {
                    val count = input.read(buffer)
                    if (count <= 0) break
                    digest.update(buffer, 0, count)
                }
            }
        }
        return digest.digest().joinToString("") { "%02X".format(it) }
    }

    actual fun writeTempFile(fileName: String, bytes: ByteArray): PlatformFile {
        val dir = java.io.File(com.inkcreative.crate.app.AndroidAppContext.application.cacheDir, "samples").apply { mkdirs() }
        val safeName = fileName.replace('/', '_').replace('\\', '_').ifEmpty { "sample.zip" }
        val target = java.io.File(dir, safeName)
        target.writeBytes(bytes)
        return PlatformFile(Uri.fromFile(target))
    }

    actual fun purgeCaches() = Documents.purgeCaches()
}
