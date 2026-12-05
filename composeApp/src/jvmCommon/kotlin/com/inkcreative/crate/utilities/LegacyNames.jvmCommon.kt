//
//  LegacyNames.jvmCommon.kt
//  crate
//

package com.inkcreative.crate.utilities

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

actual object LegacyNames {
    actual fun decode(bytes: ByteArray): String {
        strictUtf8(bytes)?.let { return it }
        return String(bytes, oemCharset)
    }

    actual fun strictUtf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    val oemCharset: Charset by lazy {
        val locale = Locale.getDefault()
        val page = when (locale.language) {
            "tr", "az" -> "IBM857"
            "ru", "uk", "be", "bg", "sr", "mk", "kk" -> "IBM866"
            "el" -> "x-IBM737"
            "pl", "cs", "sk", "hu", "sl", "hr", "ro", "bs" -> "IBM852"
            "he", "iw" -> "IBM862"
            "ar", "fa" -> "IBM864"
            "lt", "lv", "et" -> "IBM775"
            "ja" -> "windows-31j"
            "ko" -> "x-windows-949"
            "zh" -> if (locale.script == "Hant" || locale.country in setOf("TW", "HK", "MO")) "Big5" else "GBK"
            "en" -> "IBM437"
            else -> "IBM850"
        }
        charset(page) ?: charset("IBM437") ?: Charsets.ISO_8859_1
    }

    private fun charset(name: String): Charset? = try {
        Charset.forName(name)
    } catch (_: Exception) {
        null
    }
}
