//
//  PlatformFile.kt
//  crate
//
//  Cross-platform representation of a picked file, folder, or archive URI.
//

package com.inkcreative.crate.platform

expect class PlatformFile {
    val pathOrUri: String
    val fallbackName: String
}

class WalkedFile(
    val file: PlatformFile,
    val relativePath: List<String>,
    val size: Long,
    val modifiedMillis: Long,
)

interface RandomAccessReader {
    fun read(offset: Long, count: Int): ByteArray
}

expect object PlatformDocuments {
    fun isDirectory(file: PlatformFile): Boolean
    fun displayName(file: PlatformFile): String
    fun size(file: PlatformFile): Long
    fun modifiedMillis(file: PlatformFile): Long?
    fun localize(file: PlatformFile): PlatformFile
    fun walk(directory: PlatformFile, visit: (WalkedFile) -> Unit)
    fun <T> withRandomAccess(file: PlatformFile, block: (RandomAccessReader, Long) -> T): T
    fun sha256(file: PlatformFile): String
    fun writeTempFile(fileName: String, bytes: ByteArray): PlatformFile
    fun purgeCaches()
}
