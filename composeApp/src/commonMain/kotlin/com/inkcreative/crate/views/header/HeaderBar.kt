//
//  HeaderBar.kt
//  crate
//
//  Brand lockup and header actions.
//

package com.inkcreative.crate.views.header

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.LED
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.ShrinkingText
import com.inkcreative.crate.utilities.L

@Composable
fun HeaderBar(
    isSilentStage: Boolean,
    onToggleTheme: () -> Unit,
    onAbout: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    centerContent: (@Composable () -> Unit)? = null,
) {
    val theme = LocalCrateTheme.current
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // Narrow phones drop the second word, then the label, rather than squeezing the brand.
        val importTitle = when {
            maxWidth >= 400.dp -> L("IMPORT FILE")
            maxWidth >= 340.dp -> L("IMPORT")
            else -> null
        }
        Row(
            Modifier
                .then(if (expanded) Modifier.fillMaxWidth() else Modifier.widthIn(max = CrateMetrics.contentWidth).fillMaxWidth())
                .padding(horizontal = CrateMetrics.gutter, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val subtitle = if (isSilentStage) L("SILENT STAGE") else L("ARCHIVE INSPECTOR")
            Column(
                Modifier
                    .then(if (centerContent == null) Modifier.weight(1f) else Modifier)
                    .clearAndSetSemantics { contentDescription = "CRATE, $subtitle" },
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "CRATE",
                    style = CrateType.mono(30, CrateType.Heavy),
                    letterSpacing = 4.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val subtitleStyle = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold).copy(letterSpacing = 1.5.sp)
                    LED(isOn = true)
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (centerContent != null) {
                            Text(
                                L("SILENT STAGE"),
                                style = subtitleStyle,
                                color = Color.Transparent,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                            Text(
                                L("ARCHIVE INSPECTOR"),
                                style = subtitleStyle,
                                color = Color.Transparent,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                        // Shrinks a touch on narrow phones instead of pushing the row past the gutters.
                        Crossfade(subtitle, label = "subtitle") { text ->
                            ShrinkingText(
                                text,
                                style = subtitleStyle,
                                color = if (isSilentStage) theme.accent else theme.secondaryText
                            )
                        }
                    }
                }
            }

            if (centerContent != null) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    centerContent()
                }
            }

            MechanicalButton(
                onClick = onToggleTheme,
                label = if (isSilentStage) L("Switch to light mode") else L("Switch to Silent Stage dark mode")
            ) {
                Crossfade(isSilentStage, label = "themeKey") { dark ->
                    Icon(if (dark) CrateIcons.Moon else CrateIcons.Sun, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            MechanicalButton(onClick = onAbout, label = L("About CRATE and licenses")) {
                Icon(CrateIcons.Info, contentDescription = null, modifier = Modifier.size(18.dp))
            }

            MechanicalButton(onClick = onImport, label = L("Import file")) {
                Icon(CrateIcons.Import, contentDescription = null, modifier = Modifier.size(if (importTitle == null) 18.dp else 15.dp))
                if (importTitle != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(importTitle, maxLines = 1, softWrap = false, lineHeight = 18.sp)
                }
            }
        }
    }
}
