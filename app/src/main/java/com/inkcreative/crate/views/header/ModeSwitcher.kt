//
//  ModeSwitcher.kt
//  crate
//
//  The two-position mode switch.
//

package com.inkcreative.crate.views.header

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.ShrinkingText
import com.inkcreative.crate.viewmodels.CrateMode

@Composable
fun ModeSwitcher(mode: CrateMode, onSelect: (CrateMode) -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    val track = RoundedCornerShape(10.dp)
    val plate = RoundedCornerShape(7.dp)
    val gap = 4.dp
    val modes = CrateMode.entries

    BoxWithConstraints(
        modifier
            .background(theme.surface, track)
            .border(1.dp, theme.border, track)
            .padding(4.dp)
    ) {
        val slot = (maxWidth - gap * (modes.size - 1)) / modes.size
        // The raised plate slides between positions, like matchedGeometryEffect on iOS.
        val plateOffset by animateDpAsState(
            (slot + gap) * modes.indexOf(mode),
            spring(dampingRatio = 0.9f, stiffness = 500f),
            label = "modePlate"
        )
        Box(
            Modifier
                .matchParentSize()
        ) {
            Box(
                Modifier
                    .offset(x = plateOffset)
                    .width(slot)
                    .fillMaxHeight()
                    .background(theme.raised, plate)
                    .border(1.dp, theme.border, plate),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(Modifier.padding(bottom = 4.dp).size(width = 22.dp, height = 2.dp).background(theme.accent, CircleShape))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (option in modes) {
                val active = option == mode
                Box(
                    Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            selected = active
                        }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (!active) {
                                Haptics.impact(Haptics.Impact.RIGID)
                                onSelect(option)
                            }
                        }
                        .padding(vertical = 12.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ShrinkingText(
                        option.title,
                        style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold).copy(textAlign = TextAlign.Center),
                        color = if (active) theme.primaryText else theme.secondaryText,
                        minimumScale = 0.6f
                    )
                }
            }
        }
    }
}
