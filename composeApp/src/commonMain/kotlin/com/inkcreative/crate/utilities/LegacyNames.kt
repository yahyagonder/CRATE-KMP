//
//  LegacyNames.kt
//  crate
//
//  Decodes archive file names that carry no encoding marker.
//

package com.inkcreative.crate.utilities

expect object LegacyNames {
    fun decode(bytes: ByteArray): String
    fun strictUtf8(bytes: ByteArray): String?
}
