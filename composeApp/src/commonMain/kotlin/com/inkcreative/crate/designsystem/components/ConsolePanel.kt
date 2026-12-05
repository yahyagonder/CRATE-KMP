//
//  ConsolePanel.kt
//  crate
//
//  The operation console and the bottom dock that hosts it.
//

package com.inkcreative.crate.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateTheme
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.engine.EngineEvent
import com.inkcreative.crate.platform.PlatformOutputActions
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.ConsoleLine
import com.inkcreative.crate.viewmodels.OperationConsole
import kotlinx.coroutines.delay

@Composable
fun ConsolePanel(console: OperationConsole, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    // The console screen stays carbon in both modes, like an LCD window.
    val screen = CrateTheme.Dark
    val card = RoundedCornerShape(CrateMetrics.cardRadius)
    val window = RoundedCornerShape(8.dp)

    Column(
        modifier
            .fillMaxWidth()
            .background(theme.surface, card)
            .border(1.dp, theme.border, card)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LED(isOn = console.isRunning, size = 7.dp)
            SectionLabel(L("CONSOLE"))
            Text(
                text = when (console.phase) {
                    OperationConsole.Phase.IDLE -> L("STANDBY")
                    OperationConsole.Phase.RUNNING -> L("RUNNING")
                    OperationConsole.Phase.COMPLETE -> L("DONE")
                    OperationConsole.Phase.FAILED -> L("HALTED")
                },
                style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                color = theme.accent,
                maxLines = 1
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = Fmt.percent(console.progress),
                style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold),
                color = theme.primaryText
            )
            if (console.isRunning) {
                MechanicalButton(L("ABORT"), onClick = console::cancel, size = KeySize.COMPACT)
            } else {
                MechanicalButton(L("CLEAR"), onClick = console::reset, size = KeySize.COMPACT)
            }
        }
        SegmentedMeter(fraction = console.progress, segments = 40, height = 6.dp)

        val scroll = rememberScrollState()
        // Keep the newest line in view, like a tape feed.
        LaunchedEffect(console.lines.size, console.isRunning) { scroll.scrollTo(scroll.maxValue) }
        Column(
            Modifier
                .fillMaxWidth()
                .height(124.dp)
                .background(screen.background, window)
                .border(1.dp, screen.border, window)
                .verticalScroll(scroll)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (line in console.lines) {
                Text(
                    text = line.text,
                    modifier = Modifier.fillMaxWidth(),
                    style = CrateType.mono(TextSize.CAPTION2, if (line.tone == ConsoleLine.Tone.SIGNAL) FontWeight.Bold else FontWeight.Normal),
                    color = when (line.tone) {
                        ConsoleLine.Tone.NORMAL -> screen.primaryText
                        ConsoleLine.Tone.DETAIL -> screen.secondaryText
                        ConsoleLine.Tone.SIGNAL -> screen.accent
                    }
                )
            }
            if (console.isRunning) {
                var visible by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(450)
                        visible = !visible
                    }
                }
                Text("█", modifier = Modifier.alpha(if (visible) 1f else 0f), style = CrateType.mono(TextSize.CAPTION2), color = theme.accent)
            }
        }
        val output = console.output
        if (console.phase == OperationConsole.Phase.COMPLETE && output != null) {
            OutputActions(output) { console.note(L("FILES CAN'T OPEN THIS LOCATION")) }
        }
    }
}

/// Compact industrial standby bar shown in the expanded Desktop console dock when idle.
@Composable
fun StandbyConsoleBar(modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    val shape = RoundedCornerShape(CrateMetrics.cardRadius)
    Row(
        modifier
            .fillMaxWidth()
            .background(theme.surface, shape)
            .border(1.dp, theme.border, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LED(isOn = false, size = 7.dp)
        SectionLabel(L("CONSOLE"))
        Text(
            text = L("STANDBY"),
            style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
            color = theme.secondaryText,
            maxLines = 1
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = L("ON-DEVICE"),
            style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
            color = theme.secondaryText,
            maxLines = 1
        )
    }
}

/// Where a finished run's result went: its folder in the system file manager, and for a
/// sealed archive the share/open action, so nobody has to go looking for it.
@Composable
private fun OutputActions(output: EngineEvent.Output, onUnreachable: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MechanicalButton(
            onClick = { if (!PlatformOutputActions.revealFolder(output.folder)) onUnreachable() },
            modifier = Modifier.weight(1f),
            size = KeySize.COMPACT
        ) {
            ActionLabel(CrateIcons.Folder, PlatformOutputActions.revealFolderLabel)
        }
        val file = output.file
        if (file != null) {
            MechanicalButton(
                onClick = { PlatformOutputActions.openOrShareFile(file) },
                modifier = Modifier.weight(1f),
                size = KeySize.COMPACT
            ) {
                ActionLabel(CrateIcons.Share, PlatformOutputActions.secondaryFileActionLabel)
            }
        }
    }
}

@Composable
private fun ActionLabel(icon: ImageVector, title: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp))
    Spacer(Modifier.width(6.dp))
    // Half-width keys on a phone: longer translations shrink rather than truncate.
    Text(
        title,
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = LocalTextStyle.current.fontSize)
    )
}

/// Pinned under each screen: the console (once something has run), an optional
/// footnote explaining why the action is unavailable, and the primary action.
@Composable
fun BottomDock(console: OperationConsole, modifier: Modifier = Modifier, footnote: String? = null, cta: @Composable () -> Unit) {
    val theme = LocalCrateTheme.current
    Column(modifier.fillMaxWidth().background(theme.background)) {
        Hairline()
        Column(
            Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = CrateMetrics.contentWidth)
                .fillMaxWidth()
                .padding(horizontal = CrateMetrics.gutter)
                .padding(top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = console.phase != OperationConsole.Phase.IDLE,
                enter = expandVertically(tween(300), expandFrom = Alignment.Top) + fadeIn(tween(300)),
                exit = shrinkVertically(tween(300), shrinkTowards = Alignment.Top) + fadeOut(tween(200))
            ) {
                ConsolePanel(console)
            }
            if (footnote != null) {
                Text(
                    text = footnote,
                    modifier = Modifier.fillMaxWidth(),
                    style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                    color = theme.accent
                )
            }
            Box { cta() }
        }
    }
}
