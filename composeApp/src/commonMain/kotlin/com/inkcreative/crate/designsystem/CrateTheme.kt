//
//  CrateTheme.kt
//  crate
//
//  Colors, type and metrics.
//

package com.inkcreative.crate.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkcreative.crate.generated.resources.Res
import com.inkcreative.crate.generated.resources.jetbrains_mono_bold
import com.inkcreative.crate.generated.resources.jetbrains_mono_extrabold
import com.inkcreative.crate.generated.resources.jetbrains_mono_medium
import com.inkcreative.crate.generated.resources.jetbrains_mono_regular
import com.inkcreative.crate.generated.resources.jetbrains_mono_semibold
import org.jetbrains.compose.resources.Font

@Immutable
data class CrateTheme(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val border: Color,
    val primaryText: Color,
    val secondaryText: Color,
    /// A plate that reads as "raised" against `surface` in either mode.
    val raised: Color,
) {
    /// International Orange.
    val accent: Color get() = Color(0xFFFF4F00)

    /// Ink placed on top of the accent (≈6:1 contrast on orange).
    val onAccent: Color get() = Color(0xFF141413)

    /// The darker "key skirt" drawn beneath orange keys.
    val accentShadow: Color get() = Color(0xFFA83400)

    companion object {
        val Light = CrateTheme(
            isDark = false,
            background = Color(0xFFF6F5F0),
            surface = Color(0xFFEBE9E2),
            border = Color(0xFFD8D5CD),
            primaryText = Color(0xFF141413),
            secondaryText = Color(0xFF6E6C66),
            raised = Color(0xFFF6F5F0)
        )

        /// "SILENT STAGE" · matte carbon.
        val Dark = CrateTheme(
            isDark = true,
            background = Color(0xFF0D0D0D),
            surface = Color(0xFF161616),
            border = Color(0xFF262626),
            primaryText = Color(0xFFF4F3EE),
            secondaryText = Color(0xFF8A8882),
            raised = Color(0xFF262626)
        )
    }
}

val LocalCrateTheme = compositionLocalOf { CrateTheme.Light }
val LocalCrateMonoFont = compositionLocalOf<FontFamily> { FontFamily.Monospace }

@Composable
fun rememberCrateMonoFont(): FontFamily {
    return FontFamily(
        Font(Res.font.jetbrains_mono_regular, FontWeight.Normal),
        Font(Res.font.jetbrains_mono_medium, FontWeight.Medium),
        Font(Res.font.jetbrains_mono_semibold, FontWeight.SemiBold),
        Font(Res.font.jetbrains_mono_bold, FontWeight.Bold),
        Font(Res.font.jetbrains_mono_extrabold, FontWeight.ExtraBold)
    )
}

object ThemeTransition {
    const val DURATION_MILLIS = 450

    /// Cross-fades every theme color at once, so a theme switch reads as one dissolve
    /// (the iOS app fades a snapshot of the window for the same effect).
    @Composable
    fun animate(target: CrateTheme): CrateTheme {
        val spec = tween<Color>(DURATION_MILLIS, easing = FastOutSlowInEasing)
        val background by animateColorAsState(target.background, spec, label = "background")
        val surface by animateColorAsState(target.surface, spec, label = "surface")
        val border by animateColorAsState(target.border, spec, label = "border")
        val primaryText by animateColorAsState(target.primaryText, spec, label = "primaryText")
        val secondaryText by animateColorAsState(target.secondaryText, spec, label = "secondaryText")
        val raised by animateColorAsState(target.raised, spec, label = "raised")
        return CrateTheme(target.isDark, background, surface, border, primaryText, secondaryText, raised)
    }
}

/// The iOS text styles the design is specified in, at their default sizes.
enum class TextSize(val points: Int) {
    CAPTION2(11), CAPTION(12), FOOTNOTE(13), CALLOUT(16), BODY(17), HEADLINE(17), TITLE3(20), TITLE2(22), LARGE_TITLE(34)
}

object CrateType {
    /// JetBrains Mono (SIL OFL 1.1), bundled via Compose Multiplatform resources.
    val Mono: FontFamily
        @Composable get() = LocalCrateMonoFont.current

    /// SwiftUI's `.heavy` and `.black`; the heaviest face the bundled family has.
    val Heavy = FontWeight.ExtraBold

    @Composable
    fun mono(size: TextSize, weight: FontWeight = FontWeight.Normal): TextStyle =
        TextStyle(fontFamily = Mono, fontSize = size.points.sp, fontWeight = weight)

    @Composable
    fun mono(points: Int, weight: FontWeight = FontWeight.Normal): TextStyle =
        TextStyle(fontFamily = Mono, fontSize = points.sp, fontWeight = weight)

    fun header(size: TextSize = TextSize.TITLE3): TextStyle =
        TextStyle(fontFamily = FontFamily.Default, fontSize = size.points.sp, fontWeight = FontWeight.ExtraBold)
}

object CrateMetrics {
    val gutter = 16.dp
    val contentWidth = 720.dp
    val desktopExpandedThreshold = 840.dp
    val cardRadius = 12.dp
    val keyRadius = 6.dp
}
