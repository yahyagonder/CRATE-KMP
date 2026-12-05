//
//  DesktopWindowChrome.kt
//  crate
//
//  OS-aware 32.dp top window chrome strip for Desktop (macOS transparent titlebar
//  with native traffic lights; Windows/Linux custom industrial controls & edge resize).
//

package com.inkcreative.crate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import com.inkcreative.crate.designsystem.CrateTheme
import java.awt.Cursor
import java.awt.MouseInfo
import java.awt.Point
import kotlin.math.roundToInt

internal fun isMacOSName(osName: String?): Boolean =
    osName.orEmpty().lowercase().contains("mac")

internal val isMacOSHost: Boolean by lazy {
    isMacOSName(System.getProperty("os.name"))
}

internal fun awtThemeBackground(isDark: Boolean): java.awt.Color =
    if (isDark) java.awt.Color(0x0D, 0x0D, 0x0D) else java.awt.Color(0xF6, 0xF5, 0xF0)

internal enum class ResizeEdge(
    val north: Boolean,
    val south: Boolean,
    val west: Boolean,
    val east: Boolean,
    val awtCursor: Int,
) {
    N(north = true, south = false, west = false, east = false, awtCursor = Cursor.N_RESIZE_CURSOR),
    S(north = false, south = true, west = false, east = false, awtCursor = Cursor.S_RESIZE_CURSOR),
    W(north = false, south = false, west = true, east = false, awtCursor = Cursor.W_RESIZE_CURSOR),
    E(north = false, south = false, west = false, east = true, awtCursor = Cursor.E_RESIZE_CURSOR),
    NW(north = true, south = false, west = true, east = false, awtCursor = Cursor.NW_RESIZE_CURSOR),
    NE(north = true, south = false, west = false, east = true, awtCursor = Cursor.NE_RESIZE_CURSOR),
    SW(north = false, south = true, west = true, east = false, awtCursor = Cursor.SW_RESIZE_CURSOR),
    SE(north = false, south = true, west = false, east = true, awtCursor = Cursor.SE_RESIZE_CURSOR),
}

internal data class WindowBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

internal fun computeResizedBounds(
    start: WindowBounds,
    dx: Int,
    dy: Int,
    minWidth: Int,
    minHeight: Int,
    edge: ResizeEdge,
): WindowBounds {
    var nextX = start.x
    var nextY = start.y
    var nextWidth = start.width
    var nextHeight = start.height

    if (edge.east) {
        nextWidth = (start.width + dx).coerceAtLeast(minWidth)
    }
    if (edge.south) {
        nextHeight = (start.height + dy).coerceAtLeast(minHeight)
    }
    if (edge.west) {
        val clampedDx = dx.coerceAtMost(start.width - minWidth)
        nextX = start.x + clampedDx
        nextWidth = start.width - clampedDx
    }
    if (edge.north) {
        val clampedDy = dy.coerceAtMost(start.height - minHeight)
        nextY = start.y + clampedDy
        nextHeight = start.height - clampedDy
    }

    return WindowBounds(x = nextX, y = nextY, width = nextWidth, height = nextHeight)
}

@Composable
internal fun WindowScope.DesktopTitleBar(
    isMacOS: Boolean,
    isMaximized: Boolean,
    theme: CrateTheme,
    monoFont: FontFamily,
    onToggleMaximize: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
) {
    var lastPressNanos by remember { mutableLongStateOf(0L) }
    var lastPressOffset by remember { mutableStateOf(Offset.Zero) }

    // Peek at Initial pass without consuming down so WindowDraggableArea still starts drags reliably.
    val doubleClickModifier = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press && event.buttons.isPrimaryPressed) {
                    val pos = event.changes.firstOrNull()?.position ?: Offset.Zero
                    val now = System.nanoTime()
                    val isDoubleClick =
                        lastPressNanos != 0L &&
                            (now - lastPressNanos) <= 350_000_000L &&
                            (pos - lastPressOffset).getDistance() <= 8f
                    if (isDoubleClick) {
                        lastPressNanos = 0L
                        onToggleMaximize()
                    } else {
                        lastPressNanos = now
                        lastPressOffset = pos
                    }
                }
            }
        }
    }

    // Transparent background so the unified parent Haze frosted surface spans both the 32.dp strip and HeaderBar.
    Box(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
    ) {
        if (isMacOS) {
            // Keep the leading 76.dp clear so native macOS traffic lights sit cleanly centered.
            WindowDraggableArea(
                Modifier
                    .fillMaxSize()
                    .padding(start = 76.dp)
                    .then(doubleClickModifier)
            )
        } else {
            Row(Modifier.fillMaxSize()) {
                WindowDraggableArea(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(doubleClickModifier)
                )
                Row(
                    Modifier.fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WindowControlButton(
                        glyph = "—",
                        description = "Minimize",
                        hoverBackground = theme.surface,
                        idleTextColor = theme.secondaryText,
                        hoverTextColor = theme.primaryText,
                        monoFont = monoFont,
                        onClick = onMinimize
                    )
                    WindowControlButton(
                        glyph = "□",
                        description = if (isMaximized) "Restore" else "Maximize",
                        hoverBackground = theme.surface,
                        idleTextColor = theme.secondaryText,
                        hoverTextColor = theme.primaryText,
                        monoFont = monoFont,
                        onClick = onToggleMaximize
                    )
                    WindowControlButton(
                        glyph = "×",
                        description = "Close",
                        hoverBackground = theme.accent,
                        idleTextColor = theme.secondaryText,
                        hoverTextColor = theme.onAccent,
                        monoFont = monoFont,
                        onClick = onClose
                    )
                }
            }
        }

        Text(
            text = "CRATE // ARCHIVE INSPECTOR",
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = if (isMacOS) 84.dp else 144.dp),
            style = TextStyle(
                fontFamily = monoFont,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.5.sp
            ),
            color = theme.secondaryText,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun WindowControlButton(
    glyph: String,
    description: String,
    hoverBackground: Color,
    idleTextColor: Color,
    hoverTextColor: Color,
    monoFont: FontFamily,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Box(
        Modifier
            .width(42.dp)
            .fillMaxHeight()
            .background(if (hovered) hoverBackground else Color.Transparent)
            .hoverable(interaction)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = glyph,
            style = TextStyle(
                fontFamily = monoFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (hovered) hoverTextColor else idleTextColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun WindowScope.UndecoratedResizeHandles() {
    val edgeThickness = 5.dp
    val cornerSize = 8.dp

    Box(Modifier.fillMaxSize()) {
        // Edges (inset past corners)
        ResizeHandle(ResizeEdge.N, Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = cornerSize).height(edgeThickness))
        ResizeHandle(ResizeEdge.S, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = cornerSize).height(edgeThickness))
        ResizeHandle(ResizeEdge.W, Modifier.align(Alignment.CenterStart).fillMaxHeight().padding(vertical = cornerSize).width(edgeThickness))
        ResizeHandle(ResizeEdge.E, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = cornerSize).width(edgeThickness))

        // Corners
        ResizeHandle(ResizeEdge.NW, Modifier.align(Alignment.TopStart).size(cornerSize))
        ResizeHandle(ResizeEdge.NE, Modifier.align(Alignment.TopEnd).size(cornerSize))
        ResizeHandle(ResizeEdge.SW, Modifier.align(Alignment.BottomStart).size(cornerSize))
        ResizeHandle(ResizeEdge.SE, Modifier.align(Alignment.BottomEnd).size(cornerSize))
    }
}

@Composable
private fun WindowScope.ResizeHandle(
    edge: ResizeEdge,
    modifier: Modifier,
) {
    val cursor = remember(edge) { PointerIcon(Cursor.getPredefinedCursor(edge.awtCursor)) }
    Box(
        modifier
            .pointerHoverIcon(cursor)
            .pointerInput(window, edge) {
                var startMouse = Point(0, 0)
                var startBounds = WindowBounds(window.x, window.y, window.width, window.height)
                var active = false

                detectDragGestures(
                    onDragStart = {
                        val pointer = MouseInfo.getPointerInfo()?.location
                        if (pointer != null) {
                            startMouse = pointer
                            startBounds = WindowBounds(window.x, window.y, window.width, window.height)
                            active = true
                        } else {
                            active = false
                        }
                    },
                    onDragEnd = { active = false },
                    onDragCancel = { active = false },
                    onDrag = { change, dragAmount ->
                        if (!active) return@detectDragGestures
                        change.consume()
                        val pointer = MouseInfo.getPointerInfo()?.location
                        val dx = if (pointer != null) pointer.x - startMouse.x else dragAmount.x.roundToInt()
                        val dy = if (pointer != null) pointer.y - startMouse.y else dragAmount.y.roundToInt()
                        val minW = window.minimumSize.width.coerceAtLeast(880)
                        val minH = window.minimumSize.height.coerceAtLeast(620)
                        val next = computeResizedBounds(startBounds, dx, dy, minW, minH, edge)
                        window.setBounds(next.x, next.y, next.width, next.height)
                    }
                )
            }
    )
}
