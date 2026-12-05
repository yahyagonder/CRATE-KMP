//
//  Formatting.kt
//  crate
//
//  Byte, percent and date formatting.
//

package com.inkcreative.crate.utilities

import com.inkcreative.crate.platform.PlatformPrimitives
import kotlin.math.roundToInt

object Fmt {
    fun bytes(bytes: Long): String {
        val value = bytes.toDouble()
        return when {
            value < 1_000 -> "$bytes B"
            // Locale-aware decimal separator: 1.5 MB in English, 1,5 MB in Turkish and Spanish.
            value < 1_000_000 -> "${PlatformPrimitives.formatDecimal(value / 1_000, 1)} KB"
            value < 1_000_000_000 -> "${PlatformPrimitives.formatDecimal(value / 1_000_000, 1)} MB"
            else -> "${PlatformPrimitives.formatDecimal(value / 1_000_000_000, 2)} GB"
        }
    }

    fun index(value: Int): String = value.toString().padStart(2, '0')

    /// Never rounds a partial saving up to a misleading 100%.
    fun percent(fraction: Double): String {
        val clamped = fraction.coerceIn(0.0, 1.0)
        val value = (clamped * 100).roundToInt()
        val shown = if (clamped < 1) minOf(value, 99) else value
        return "${shown.toString().padStart(2, '0')}%"
    }

    /// `yyyy-MM-dd HH:mm` in the device's time zone, from seconds since 1970.
    fun stamp(epochSeconds: Long): String = PlatformPrimitives.formatStamp(epochSeconds)
}
