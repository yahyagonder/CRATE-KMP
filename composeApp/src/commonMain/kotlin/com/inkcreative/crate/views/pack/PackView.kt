//
//  PackView.kt
//  crate
//
//  PACK & SEAL screen.
//

package com.inkcreative.crate.views.pack

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.BottomDock
import com.inkcreative.crate.designsystem.components.ConsolePanel
import com.inkcreative.crate.designsystem.components.Hairline
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.KeyVariant
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.ShrinkingText
import com.inkcreative.crate.designsystem.components.StandbyConsoleBar
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.OperationConsole
import com.inkcreative.crate.viewmodels.PackViewModel

@Composable
fun PackView(
    model: PackViewModel,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    modifier: Modifier = Modifier,
    isExpanded: Boolean = false,
    topContentPadding: Dp = 0.dp,
) {
    if (isExpanded) {
        ExpandedPackView(
            model = model,
            onAddFiles = onAddFiles,
            onAddFolder = onAddFolder,
            topContentPadding = topContentPadding,
            modifier = modifier
        )
    } else {
        CompactPackView(
            model = model,
            onAddFiles = onAddFiles,
            onAddFolder = onAddFolder,
            topContentPadding = topContentPadding,
            modifier = modifier
        )
    }
}

@Composable
private fun CompactPackView(
    model: PackViewModel,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    topContentPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Content keeps to a readable column on tablets and unfolded screens.
            val side = maxOf(CrateMetrics.gutter, (maxWidth - CrateMetrics.contentWidth) / 2 + CrateMetrics.gutter)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = side, end = side, top = topContentPadding + 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                StagingQueueCard(model, onAddFiles, onAddFolder)
                FormatCard(model)
                CompressionCard(model)
                HygieneCard(model)
            }
        }

        BottomDock(model.console, footnote = if (model.console.isRunning) null else model.sealBlocker) {
            SealCtaButton(model)
        }
    }
}

@Composable
private fun ExpandedPackView(
    model: PackViewModel,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    topContentPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val theme = LocalCrateTheme.current
    Row(modifier.fillMaxSize()) {
        // Left pane: Pack Format, Compression, Hygiene & Seal CTA (scrolls underneath frosted header)
        Column(Modifier.width(440.dp).fillMaxHeight()) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = topContentPadding + 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FormatCard(model)
                CompressionCard(model)
                HygieneCard(model)
            }
            Hairline()
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val footnote = if (model.console.isRunning) null else model.sealBlocker
                if (footnote != null) {
                    Text(
                        text = footnote,
                        modifier = Modifier.fillMaxWidth(),
                        style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                        color = theme.accent
                    )
                }
                SealCtaButton(model)
            }
        }

        // Vertical industrial divider
        Box(
            Modifier
                .padding(top = topContentPadding)
                .width(1.dp)
                .fillMaxHeight()
                .background(theme.border)
        )

        // Right pane: Staging Queue & Live Console
        Column(Modifier.weight(1f).fillMaxHeight()) {
            if (model.staged.isEmpty()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = topContentPadding + 16.dp, bottom = 16.dp)
                ) {
                    StagingQueueCard(
                        model = model,
                        onAddFiles = onAddFiles,
                        onAddFolder = onAddFolder,
                        modifier = Modifier.fillMaxSize(),
                        fillHeight = true
                    )
                }
            } else {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = topContentPadding + 16.dp, bottom = 16.dp)
                ) {
                    StagingQueueCard(
                        model = model,
                        onAddFiles = onAddFiles,
                        onAddFolder = onAddFolder,
                        fillHeight = false
                    )
                }
            }
            Hairline()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                AnimatedVisibility(
                    visible = model.console.phase != OperationConsole.Phase.IDLE,
                    enter = expandVertically(tween(250), expandFrom = Alignment.Top) + fadeIn(tween(250)),
                    exit = shrinkVertically(tween(250), shrinkTowards = Alignment.Top) + fadeOut(tween(180))
                ) {
                    ConsolePanel(model.console)
                }
                if (model.console.phase == OperationConsole.Phase.IDLE) {
                    StandbyConsoleBar()
                }
            }
        }
    }
}

@Composable
private fun SealCtaButton(model: PackViewModel) {
    MechanicalButton(
        onClick = model::seal,
        modifier = Modifier.fillMaxWidth(),
        variant = KeyVariant.PRIMARY,
        size = KeySize.LARGE,
        enabled = model.sealBlocker == null && !model.console.isRunning
    ) {
        Icon(if (model.encrypt) CrateIcons.LockFilled else CrateIcons.BoxFilled, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        ShrinkingText(
            L("SEAL ARCHIVE %s", model.format.fileExtension.uppercase()),
            style = CrateType.mono(TextSize.CALLOUT, CrateType.Heavy),
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text("≈ ${Fmt.bytes(model.estimatedBytes)}", style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold), maxLines = 1, softWrap = false)
    }
}
