//
//  CRC32.kt
//  crate
//
//  CRC-32 (IEEE 802.3, the polynomial ZIP, gzip and 7z use).
//

package com.inkcreative.crate.utilities

object CRC32 {
    /// The checksum of `bytes[from until to]` as an unsigned 32-bit value.
    fun checksum(bytes: ByteArray, from: Int = 0, to: Int = bytes.size): Long {
        val crc = java.util.zip.CRC32()
        crc.update(bytes, from, to - from)
        return crc.value
    }
}
