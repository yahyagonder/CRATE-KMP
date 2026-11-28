//
//  PLzmaNative.kt
//  crate
//
//  JNI surface over libplzma's C API (src/main/cpp/jni/plzma_jni.c).
//

package com.inkcreative.crate.engine.plzma

import com.inkcreative.crate.engine.NativeProgress

/// Opens pack source `index` for reading and returns a descriptor the encoder then
/// owns (it closes it), or -1. Called from native code while compressing.
fun interface PackSourceOpener {
    fun open(index: Int): Int
}

internal object PLzmaNative {
    init {
        System.loadLibrary("crate")
    }

    external fun version(): ByteArray

    // Decoder. The descriptor stays owned by the caller and must outlive the decoder.
    external fun decoderCreate(fd: Int, password: ByteArray?, progress: NativeProgress?): Long
    external fun decoderIsValid(handle: Long): Boolean
    external fun decoderError(handle: Long): ByteArray?
    external fun decoderOpen(handle: Long): Boolean
    external fun decoderAbort(handle: Long)
    external fun decoderCount(handle: Long): Int
    external fun decoderItemPath(handle: Long, index: Int): ByteArray?
    /// Fills [size, packed size, CRC-32, modification time, is encrypted, is directory].
    external fun decoderItemInfo(handle: Long, index: Int, out: LongArray): Boolean
    external fun decoderExtract(handle: Long, indices: IntArray, folder: ByteArray): Boolean
    /// Test-decodes the given items, or every item when `indices` is null.
    external fun decoderTest(handle: Long, indices: IntArray?): Boolean
    external fun decoderRead(handle: Long, index: Int): ByteArray?
    external fun decoderRelease(handle: Long)

    // Encoder. `output` is an app-private path.
    external fun encoderCreate(output: ByteArray, progress: NativeProgress?, opener: PackSourceOpener): Long
    external fun encoderIsValid(handle: Long): Boolean
    external fun encoderError(handle: Long): ByteArray?
    external fun encoderConfigure(handle: Long, level: Int, password: ByteArray?, storeTimestamps: Boolean)
    external fun encoderAdd(handle: Long, index: Int, archivePath: ByteArray)
    external fun encoderCompress(handle: Long): Boolean
    external fun encoderAbort(handle: Long)
    external fun encoderRelease(handle: Long)
}
