//
//  Primitives.kt
//  crate
//
//  Labels, cards, readouts, meters and the search well.
//

package com.inkcreative.crate.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateTheme
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import kotlin.math.roundToInt

// MARK: - Modifiers

/// A dashed outline, for drop zones and dotted keys.
fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.dp, dash: Float = 4f, gap: Float = 3f): Modifier = drawBehind {
    val stroke = width.toPx()
    val corner = minOf(radius.toPx(), size.minDimension / 2)
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(corner),
        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash * density, gap * density)))
    )
}

/// Where a row sits inside a card that is laid out as separate list items.
enum class CardSegment { TOP, MIDDLE, BOTTOM, WHOLE }

/// Draws one slice of a `CrateCard`, so a long index can be a lazy list and still read as one card.
fun Modifier.cardSegment(theme: CrateTheme, segment: CardSegment): Modifier {
    val radius = CrateMetrics.cardRadius
    val shape = when (segment) {
        CardSegment.TOP -> RoundedCornerShape(topStart = radius, topEnd = radius)
        CardSegment.MIDDLE -> RectangleShape
        CardSegment.BOTTOM -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
        CardSegment.WHOLE -> RoundedCornerShape(radius)
    }
    return clip(shape)
        .background(theme.surface)
        .drawWithContent {
            drawContent()
            // One rounded outline, extended past the edges this slice doesn't own; the clip hides the rest.
            val stroke = 1.dp.toPx()
            val corner = radius.toPx()
            val overshoot = corner * 2
            val top = if (segment == CardSegment.TOP || segment == CardSegment.WHOLE) stroke / 2 else -overshoot
            val bottom = if (segment == CardSegment.BOTTOM || segment == CardSegment.WHOLE) size.height - stroke / 2 else size.height + overshoot
            drawRoundRect(
                color = theme.border,
                topLeft = Offset(stroke / 2, top),
                size = Size(size.width - stroke, bottom - top),
                cornerRadius = CornerRadius(corner),
                style = Stroke(stroke)
            )
        }
}

// MARK: - Primitives

/// A one-pixel rule in the border tone.
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalCrateTheme.current.border))
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
        letterSpacing = 1.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = LocalCrateTheme.current.secondaryText
    )
}

@Composable
fun CrateCard(modifier: Modifier = Modifier, padding: Dp = 14.dp, content: @Composable () -> Unit) {
    val theme = LocalCrateTheme.current
    val shape = RoundedCornerShape(CrateMetrics.cardRadius)
    Box(
        modifier
            .fillMaxWidth()
            .background(theme.surface, shape)
            .border(1.dp, theme.border, shape)
            .padding(padding)
    ) {
        content()
    }
}

@Composable
fun Readout(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    alignment: Alignment.Horizontal = Alignment.Start,
) {
    val theme = LocalCrateTheme.current
    Column(modifier, horizontalAlignment = alignment, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
            letterSpacing = 1.sp,
            maxLines = 1,
            color = theme.secondaryText
        )
        ShrinkingText(
            value,
            style = CrateType.mono(TextSize.CALLOUT, FontWeight.SemiBold),
            color = if (highlighted) theme.accent else theme.primaryText
        )
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, filled: Boolean = false) {
    val theme = LocalCrateTheme.current
    val shape = RoundedCornerShape(3.dp)
    Text(
        text = text,
        modifier = modifier
            .background(if (filled) theme.accent else Color.Transparent, shape)
            .border(1.dp, theme.accent, shape)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
        letterSpacing = 0.5.sp,
        maxLines = 1,
        softWrap = false,
        color = if (filled) theme.onAccent else theme.accent
    )
}

@Composable
fun LED(modifier: Modifier = Modifier, isOn: Boolean = true, size: Dp = 6.dp) {
    val theme = LocalCrateTheme.current
    val glow = isOn && theme.isDark
    Box(
        modifier
            .size(size)
            .drawBehind {
                if (glow) {
                    // The lamp bleeds a little light onto carbon.
                    val radius = this.size.minDimension * 1.6f
                    drawCircle(
                        brush = Brush.radialGradient(listOf(theme.accent.copy(alpha = 0.55f), Color.Transparent), radius = radius),
                        radius = radius
                    )
                }
            }
            .background(if (isOn) theme.accent else theme.border, RoundedCornerShape(size * 0.2f))
    )
}

@Composable
fun SegmentedMeter(fraction: Double, modifier: Modifier = Modifier, segments: Int = 32, height: Dp = 14.dp) {
    val theme = LocalCrateTheme.current
    val target = (fraction.coerceIn(0.0, 1.0) * segments).roundToInt()
    val lit by animateFloatAsState(target.toFloat(), spring(dampingRatio = 0.9f, stiffness = 220f), label = "meter")
    val percent = Fmt.percent(fraction)
    val label = L("Meter")
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                contentDescription = label
                stateDescription = percent
            }
    ) {
        val gap = 2.dp.toPx()
        val width = (size.width - gap * (segments - 1)) / segments
        val corner = CornerRadius(1.5.dp.toPx())
        val count = lit.roundToInt()
        for (index in 0 until segments) {
            drawRoundRect(
                color = if (index < count) theme.accent else theme.border,
                topLeft = Offset(index * (width + gap), 0f),
                size = Size(width, size.height),
                cornerRadius = corner
            )
        }
    }
}

// MARK: - Text input

/// Notifies the Desktop window root when any editable text field gains or loses focus,
/// so keyboard shortcuts such as `Cmd/Ctrl + A` never override native text selection.
val LocalTextFieldFocusObserver = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

/// A bare text field in the mono face; wells and sheets draw their own frame around it.
@Composable
fun CrateTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    secure: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onSubmit: (() -> Unit)? = null,
) {
    val theme = LocalCrateTheme.current
    val focusObserver = LocalTextFieldFocusObserver.current
    var wasFocused by remember { mutableStateOf(false) }
    DisposableEffect(focusObserver) {
        onDispose {
            if (wasFocused) {
                focusObserver?.invoke(false)
                wasFocused = false
            }
        }
    }
    var fieldState by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val field = if (fieldState.text == value) fieldState else TextFieldValue(value, TextRange(value.length))
    BasicTextField(
        value = field,
        onValueChange = { next ->
            fieldState = next
            if (next.text != value) onValueChange(next.text)
        },
        modifier = modifier.onFocusChanged { state ->
            if (state.isFocused != wasFocused) {
                wasFocused = state.isFocused
                focusObserver?.invoke(state.isFocused)
            }
        },
        singleLine = true,
        textStyle = style.copy(color = theme.primaryText),
        cursorBrush = SolidColor(theme.accent),
        visualTransformation = if (secure) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = if (secure) KeyboardType.Password else KeyboardType.Text,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(onAny = { onSubmit?.invoke() ?: defaultKeyboardAction(imeAction) }),
        decorationBox = { innerField ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(placeholder, style = style, color = theme.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                innerField()
            }
        }
    )
}

@Composable
fun SearchWell(
    text: String,
    onTextChange: (String) -> Unit,
    prompt: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val theme = LocalCrateTheme.current
    val shape = RoundedCornerShape(8.dp)
    val clearLabel = L("Clear filter")
    Row(
        modifier
            .fillMaxWidth()
            .background(theme.background, shape)
            .border(1.dp, theme.border, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(CrateIcons.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.secondaryText)
        CrateTextField(
            value = text,
            onValueChange = onTextChange,
            placeholder = prompt,
            style = CrateType.mono(TextSize.FOOTNOTE),
            modifier = if (focusRequester != null) Modifier.weight(1f).focusRequester(focusRequester) else Modifier.weight(1f),
            imeAction = ImeAction.Search
        )
        if (text.isNotEmpty()) {
            Icon(
                CrateIcons.ClearField,
                contentDescription = clearLabel,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTextChange("") },
                tint = theme.secondaryText
            )
        }
    }
}
