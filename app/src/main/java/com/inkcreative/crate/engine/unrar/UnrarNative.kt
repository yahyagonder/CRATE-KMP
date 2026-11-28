//
//  UnrarNative.kt
//  crate
//
//  JNI surface over CRATE's UnRAR shim (src/main/cpp/jni/unrar_jni.c). UnRAR's
//  callbacks (key, decoded bytes, ABORT, volumes) are answered in C.
//

package com.inkcreative.crate.engine.unrar

import com.inkcreative.crate.engine.NativeProgress

internal object UnrarNative {
    init {
        System.loadLibrary("crate")
    }

    external fun version(): ByteArray

    /// Opens descriptor `fd` for listing or for testing/extracting. Fills `out` with
    /// [archive flags, result code]; returns 0 on failure. `total` scales progress.
    external fun open(fd: Int, extract: Boolean, password: String?, progress: NativeProgress?, total: Long, out: IntArray): Long
    external fun readHeader(handle: Long): Int
    external fun name(handle: Long): String?
    /// Fills [unpacked size, packed size, flags, CRC-32, method, unpack version, redirect type, FILETIME].
    external fun info(handle: Long, out: LongArray)
    external fun skip(handle: Long): Int
    /// Test-decodes the current file; with `outFd` >= 0 the decoded bytes are written there.
    external fun test(handle: Long, outFd: Int): Int
    /// Decodes up to `limit` bytes of the current file into memory; `out[0]` gets the result code.
    external fun capture(handle: Long, limit: Int, out: IntArray): ByteArray?
    external fun abort(handle: Long)
    external fun state(handle: Long): Int
    external fun close(handle: Long)
}
