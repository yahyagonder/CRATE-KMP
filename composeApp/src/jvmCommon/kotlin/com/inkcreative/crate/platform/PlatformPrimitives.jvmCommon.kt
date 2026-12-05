//
//  PlatformPrimitives.jvmCommon.kt
//  crate
//

package com.inkcreative.crate.platform

import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.Deflater
import java.util.zip.Inflater

actual class PlatformLock

actual inline fun <T> withPlatformLock(lock: PlatformLock, block: () -> T): T = synchronized(lock, block)

actual object PlatformPrimitives {
    private val sequence = AtomicLong()

    actual fun randomId(): String = UUID.randomUUID().toString()

    actual fun nextSequenceId(): Long = sequence.incrementAndGet()

    actual fun currentLanguage(): String = Locale.getDefault().language

    actual fun localizedUppercase(text: String, language: String): String =
        text.uppercase(Locale.forLanguageTag(language))

    actual fun formatTemplate(template: String, vararg args: Any?): String =
        String.format(Locale.getDefault(), template, *args)

    actual fun formatDecimal(value: Double, decimals: Int): String =
        String.format(Locale.getDefault(), "%.${decimals}f", value)

    actual fun formatInteger(value: Int): String =
        NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)

    actual fun formatStamp(epochSeconds: Long): String {
        val calendar = GregorianCalendar()
        calendar.timeInMillis = epochSeconds * 1_000
        return String.format(
            Locale.ROOT, "%04d-%02d-%02d %02d:%02d",
            calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH),
            calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE)
        )
    }

    actual fun todayArchiveName(): String {
        val today = GregorianCalendar()
        return String.format(
            Locale.ROOT, "Crate_%04d%02d%02d",
            today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1, today.get(Calendar.DAY_OF_MONTH)
        )
    }

    actual fun rawDeflate(bytes: ByteArray, level: Int): ByteArray {
        val deflater = Deflater(level.coerceIn(0, 9), true)
        return try {
            deflater.setInput(bytes)
            deflater.finish()
            val output = ByteArrayOutputStream(maxOf(64, bytes.size / 2))
            val buffer = ByteArray(16 * 1024)
            while (!deflater.finished()) {
                val count = deflater.deflate(buffer)
                if (count > 0) output.write(buffer, 0, count)
            }
            output.toByteArray()
        } finally {
            deflater.end()
        }
    }

    actual fun rawInflate(bytes: ByteArray, offset: Int, length: Int): ByteArray? {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(bytes, offset, length)
            val output = ByteArrayOutputStream(length * 3)
            val buffer = ByteArray(64 * 1024)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                output.write(buffer, 0, count)
            }
            if (inflater.finished()) output.toByteArray() else null
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }
}
