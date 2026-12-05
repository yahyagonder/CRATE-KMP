//
//  PlatformPrimitives.kt
//  crate
//
//  Minimal platform primitives for IDs, locking, locale formatting, and raw deflate inflation.
//

package com.inkcreative.crate.platform

expect class PlatformLock()

expect inline fun <T> withPlatformLock(lock: PlatformLock, block: () -> T): T

expect object PlatformPrimitives {
    fun randomId(): String
    fun nextSequenceId(): Long
    fun currentLanguage(): String
    fun localizedUppercase(text: String, language: String): String
    fun formatTemplate(template: String, vararg args: Any?): String
    fun formatDecimal(value: Double, decimals: Int): String
    fun formatInteger(value: Int): String
    fun formatStamp(epochSeconds: Long): String
    fun todayArchiveName(): String
    fun rawDeflate(bytes: ByteArray, level: Int = 6): ByteArray
    fun rawInflate(bytes: ByteArray, offset: Int, length: Int): ByteArray?
}
