//
//  CRC32.jvmCommon.kt
//  crate
//

package com.inkcreative.crate.utilities

actual object CRC32 {
    actual fun checksum(bytes: ByteArray, from: Int, to: Int): Long {
        val crc = java.util.zip.CRC32()
        crc.update(bytes, from, to - from)
        return crc.value
    }
}
