//
//  MechanicalControls.kt
//  crate
//
//  Tactile keys, switches and selectors.
//

package com.inkcreative.crate.designsystem.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.utilities.L

enum class KeyVariant { PRIMARY, SECONDARY }
enum class KeySize { COMPACT, REGULAR, LARGE }

/// Single-line text that shrinks (down to `minimumScale`) before it truncates,
/// like SwiftUI's `minimumScaleFactor`.
@Composable
fun ShrinkingText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    minimumScale: Float = 0.7f,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = 1,
        softWrap = true,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(
            minFontSize = style.fontSize * minimumScale,
            maxFontSize = style.fontSize,
            stepSize = 0.5.sp
        )
    )
}

/// A key with a visible skirt: it travels down when pressed and springs back.
@Composable
fun MechanicalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: KeyVariant = KeyVariant.SECONDARY,
    size: KeySize = KeySize.REGULAR,
    enabled: Boolean = true,
    label: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val theme = LocalCrateTheme.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val travel = if (size == KeySize.COMPACT) 1.5.dp else 3.dp
    val drop by animateDpAsState(
        if (pressed) travel else 0.dp,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessHigh),
        label = "keyTravel"
    )
    LaunchedEffect(pressed) {
        if (pressed) Haptics.impact(if (size == KeySize.LARGE) Haptics.Impact.MEDIUM else Haptics.Impact.LIGHT)
    }

    val primary = variant == KeyVariant.PRIMARY
    val shape = RoundedCornerShape(CrateMetrics.keyRadius)
    // In SILENT STAGE the raised tone equals the border, so keys use the
    // surface tone to keep their skirt visible.
    val face = if (primary) theme.accent else if (theme.isDark) theme.surface else theme.raised
    val font = when (size) {
        KeySize.COMPACT -> CrateType.mono(TextSize.CAPTION2, FontWeight.Bold)
        KeySize.REGULAR -> CrateType.mono(TextSize.CAPTION, FontWeight.Bold)
        KeySize.LARGE -> CrateType.mono(TextSize.CALLOUT, CrateType.Heavy)
    }.copy(letterSpacing = if (size == KeySize.LARGE) 1.2.sp else 0.8.sp)
    val horizontal = when (size) {
        KeySize.COMPACT -> 8.dp
        KeySize.REGULAR -> 12.dp
        KeySize.LARGE -> 18.dp
    }
    val vertical = when (size) {
        KeySize.COMPACT -> 5.dp
        KeySize.REGULAR -> 9.dp
        KeySize.LARGE -> 16.dp
    }

    Box(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (label != null) contentDescription = label
            }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(bottom = travel),
        propagateMinConstraints = true
    ) {
        Box(
            Modifier
                .matchParentSize()
                .offset(y = travel)
                .background(if (primary) theme.accentShadow else theme.border, shape)
        )
        Row(
            Modifier
                .offset(y = drop)
                .background(face, shape)
                .border(1.dp, if (primary) theme.accentShadow.copy(alpha = 0.5f) else theme.border, shape)
                .padding(horizontal = horizontal, vertical = vertical),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompositionLocalProvider(
                LocalContentColor provides if (primary) theme.onAccent else theme.primaryText,
                LocalTextStyle provides font
            ) {
                content()
            }
        }
    }
}

/// A text-only key.
@Composable
fun MechanicalButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: KeyVariant = KeyVariant.SECONDARY,
    size: KeySize = KeySize.REGULAR,
    enabled: Boolean = true,
) {
    MechanicalButton(onClick, modifier, variant, size, enabled) {
        Text(title, maxLines = 1, softWrap = false)
    }
}

/// A two-position slide switch; the whole row is the hit target.
@Composable
fun TactileSwitch(
    isOn: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable () -> Unit,
) {
    val theme = LocalCrateTheme.current
    val state = if (isOn) L("On") else L("Off")
    val thumbOffset by animateDpAsState(if (isOn) 22.dp else 0.dp, tween(180), label = "switchThumb")
    Row(
        modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                stateDescription = state
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled) {
                Haptics.impact(Haptics.Impact.RIGID)
                onToggle(!isOn)
            },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) { label() }
        val track = RoundedCornerShape(5.dp)
        Box(
            Modifier
                .size(width = 50.dp, height = 28.dp)
                .background(if (isOn) theme.accent else theme.background, track)
                .border(1.dp, if (isOn) theme.accentShadow else theme.border, track)
                .padding(3.dp)
        ) {
            val thumb = RoundedCornerShape(3.5.dp)
            Column(
                Modifier
                    .offset(x = thumbOffset)
                    .size(22.dp)
                    .shadow(1.dp, thumb)
                    .background(if (isOn) theme.onAccent else theme.raised, thumb)
                    .border(if (isOn) 0.dp else 1.dp, if (isOn) Color.Transparent else theme.border, thumb),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Grip ridges.
                repeat(3) {
                    Box(Modifier.size(width = 8.dp, height = 1.dp).background(if (isOn) theme.accent.copy(alpha = 0.6f) else theme.border))
                }
            }
        }
    }
}

@Composable
fun CheckSquare(isOn: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier
            .size(18.dp)
            .background(if (isOn) theme.accent else Color.Transparent, shape)
            .border(1.2.dp, if (isOn) theme.accent else theme.secondaryText.copy(alpha = 0.7f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (isOn) Icon(CrateIcons.Check, contentDescription = null, modifier = Modifier.size(13.dp), tint = theme.onAccent)
    }
}

/// A latching chip: a small lamp and a label that stays lit while on.
@Composable
fun LatchChip(title: String, isOn: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    val shape = RoundedCornerShape(CrateMetrics.keyRadius)
    val lamp = RoundedCornerShape(2.dp)
    Row(
        modifier
            .semantics(mergeDescendants = true) {
                role = Role.Checkbox
                selected = isOn
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                Haptics.impact(Haptics.Impact.RIGID)
                onToggle(!isOn)
            }
            .background(if (isOn) theme.raised else theme.background, shape)
            .border(1.dp, if (isOn) theme.accent else theme.border, shape)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(if (isOn) theme.accent else Color.Transparent, lamp)
                .border(1.2.dp, if (isOn) theme.accent else theme.secondaryText, lamp)
        )
        ShrinkingText(
            title,
            style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
            color = if (isOn) theme.primaryText else theme.secondaryText,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

/// A row of equal keys, one lit: the format and compression pickers.
@Composable
fun <Option> KeySelector(
    options: List<Option>,
    selection: Option,
    onSelect: (Option) -> Unit,
    title: (Option) -> String,
    caption: (Option) -> String,
    modifier: Modifier = Modifier,
) {
    val theme = LocalCrateTheme.current
    val shape = RoundedCornerShape(8.dp)
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (option in options) {
            val isOn = option == selection
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .semantics(mergeDescendants = true) {
                        role = Role.RadioButton
                        selected = isOn
                    }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        if (!isOn) {
                            Haptics.impact(Haptics.Impact.RIGID)
                            onSelect(option)
                        }
                    }
                    .background(if (isOn) theme.raised else theme.background, shape)
                    .border(if (isOn) 1.5.dp else 1.dp, if (isOn) theme.accent else theme.border, shape)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LED(isOn = isOn)
                ShrinkingText(
                    title(option),
                    style = CrateType.mono(TextSize.CAPTION, CrateType.Heavy),
                    modifier = Modifier.fillMaxWidth(),
                    color = if (isOn) theme.primaryText else theme.secondaryText,
                    minimumScale = 0.55f
                )
                ShrinkingText(
                    caption(option),
                    style = CrateType.mono(TextSize.CAPTION2),
                    modifier = Modifier.fillMaxWidth(),
                    color = theme.secondaryText,
                    minimumScale = 0.55f
                )
            }
        }
    }
}
