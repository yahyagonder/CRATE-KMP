//
//  LibArchiveNative.kt
//  crate
//
//  JNI surface over libarchive's C API (src/main/cpp/jni/libarchive_jni.c).
//  Strings cross as UTF-8 byte arrays; handles are native pointers.
//

package com.inkcreative.crate.engine.libarchive

object LibArchiveNative {
    init {
        System.loadLibrary("crate")
    }

    external fun version(): ByteArray
    /// "libarchive 3.x zlib/… liblzma/… bz2lib/… mbedtls/…".
    external fun versionDetails(): ByteArray

    // Reader
    external fun readOpen(fd: Int, password: ByteArray?, raw: Boolean, blockSize: Int, statusOut: IntArray): Long
    external fun readError(handle: Long): ByteArray?
    external fun readNextHeader(handle: Long): Int
    external fun entryPathUtf8(handle: Long): ByteArray?
    external fun entryPathRaw(handle: Long): ByteArray?
    /// Fills [size, mtime, file type, permissions, is encrypted].
    external fun entryInfo(handle: Long, out: LongArray)
    external fun readSkip(handle: Long): Int
    external fun readData(handle: Long, target: ByteArray, length: Int): Int
    external fun readFree(handle: Long)

    // Writer
    external fun writeNew(): Long
    external fun writeSetFormatZip(handle: Long): Int
    external fun writeSetFormatPaxRestricted(handle: Long): Int
    external fun writeAddFilterGzip(handle: Long): Int
    external fun writeSetOptions(handle: Long, options: ByteArray): Int
    external fun writeSetPassphrase(handle: Long, password: ByteArray): Int
    external fun writeOpenFd(handle: Long, fd: Int): Int
    external fun writeHeader(handle: Long, path: ByteArray, size: Long, permissions: Int, mtime: Long, zeroOwner: Boolean): Int
    external fun writeData(handle: Long, source: ByteArray, length: Int): Int
    external fun writeClose(handle: Long): Int
    external fun writeError(handle: Long): ByteArray?
    external fun writeFree(handle: Long)

    // Files
    /// Stamps an open file with a modification time (seconds since 1970).
    external fun setModified(fd: Int, seconds: Long): Boolean
}
