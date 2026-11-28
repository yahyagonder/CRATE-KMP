//
//  Formatting.kt
//  crate
//
//  Byte, percent and date formatting.
//

package com.inkcreative.crate.utilities

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import kotlin.math.roundToInt

object Fmt {
    fun bytes(bytes: Long): String {
        val value = bytes.toDouble()
        return when {
            value < 1_000 -> "$bytes B"
            // Locale-aware decimal separator: 1.5 MB in English, 1,5 MB in Turkish and Spanish.
            value < 1_000_000 -> String.format(Locale.getDefault(), "%.1f KB", value / 1_000)
            value < 1_000_000_000 -> String.format(Locale.getDefault(), "%.1f MB", value / 1_000_000)
            else -> String.format(Locale.getDefault(), "%.2f GB", value / 1_000_000_000)
        }
    }

    fun index(value: Int): String = String.format(Locale.ROOT, "%02d", value)

    /// Never rounds a partial saving up to a misleading 100%.
    fun percent(fraction: Double): String {
        val clamped = fraction.coerceIn(0.0, 1.0)
        val value = (clamped * 100).roundToInt()
        return String.format(Locale.ROOT, "%02d%%", if (clamped < 1) minOf(value, 99) else value)
    }

    /// `yyyy-MM-dd HH:mm` in the device's time zone, from seconds since 1970.
    fun stamp(epochSeconds: Long): String {
        val calendar = GregorianCalendar()
        calendar.timeInMillis = epochSeconds * 1_000
        return String.format(
            Locale.ROOT, "%04d-%02d-%02d %02d:%02d",
            calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH),
            calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE)
        )
    }
}
