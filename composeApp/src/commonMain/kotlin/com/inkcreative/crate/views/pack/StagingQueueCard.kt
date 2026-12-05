//
//  StagingQueueCard.kt
//  crate
//
//  Staged files and the drop zone.
//

package com.inkcreative.crate.views.pack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CrateCard
import com.inkcreative.crate.designsystem.components.Hairline
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.designsystem.components.Tag
import com.inkcreative.crate.designsystem.components.dashedBorder
import com.inkcreative.crate.designsystem.icon
import com.inkcreative.crate.models.StagedFile
import com.inkcreative.crate.platform.platformFileDropTarget
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.PackViewModel

@Composable
fun StagingQueueCard(
    model: PackViewModel,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
) {
    val theme = LocalCrateTheme.current
    var isDropTargeted by remember { mutableStateOf(false) }
    val inner = RoundedCornerShape(8.dp)

    CrateCard(
        modifier
            .platformFileDropTarget(
                onDropStateChange = { isDropTargeted = it },
                onFilesDropped = { model.addPicked(it) }
            )
            .dashedBorder(if (isDropTargeted) theme.accent else Color.Transparent, radius = CrateMetrics.cardRadius, width = 2.dp, dash = 6f, gap = 4f)
    ) {
        Column(
            modifier = if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(L("B1 // STAGING QUEUE"), Modifier.weight(1f))
                SectionLabel(L("%s FILES · %s", Fmt.index(model.staged.size), Fmt.bytes(model.stagedBytes)))
            }

            if (model.staged.isEmpty()) {
                DropZone(
                    modifier = if (fillHeight) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth(),
                    centered = fillHeight
                )
            } else {
                val listContent: @Composable () -> Unit = {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(inner)
                            .background(theme.background)
                            .border(1.dp, theme.border, inner)
                    ) {
                        model.staged.forEachIndexed { index, file ->
                            StagedRow(index = index + 1, file = file, willPurge = model.willPurge(file)) { model.remove(file) }
                            if (index < model.staged.lastIndex) Hairline()
                        }
                    }
                }
                if (fillHeight) {
                    Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        listContent()
                    }
                } else {
                    listContent()
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                MechanicalButton(onClick = onAddFiles, size = KeySize.COMPACT) {
                    Icon(CrateIcons.AddFiles, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(L("ADD FILES"), maxLines = 1, softWrap = false)
                }
                MechanicalButton(onClick = onAddFolder, size = KeySize.COMPACT) {
                    Icon(CrateIcons.AddFolder, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(L("ADD FOLDER"), maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.weight(1f))
                if (model.staged.isNotEmpty()) {
                    MechanicalButton(L("CLEAR"), onClick = model::clearQueue, size = KeySize.COMPACT)
                }
            }
        }
    }
}

@Composable
private fun DropZone(modifier: Modifier = Modifier, centered: Boolean = false) {
    val theme = LocalCrateTheme.current
    Column(
        modifier
            .dashedBorder(theme.border, radius = 8.dp, dash = 5f, gap = 4f)
            .padding(vertical = 26.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (centered) Arrangement.spacedBy(8.dp, Alignment.CenterVertically) else Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            CrateIcons.DropTray,
            contentDescription = null,
            modifier = Modifier.size(if (centered) 32.dp else 28.dp),
            tint = theme.accent
        )
        Text(L("DROP FILES HERE"), style = CrateType.mono(TextSize.CAPTION, CrateType.Heavy))
        Text(L("OR USE ADD FILES · FILES AND FOLDERS"), style = CrateType.mono(TextSize.CAPTION2), color = theme.secondaryText)
    }
}

@Composable
private fun StagedRow(index: Int, file: StagedFile, willPurge: Boolean, onRemove: () -> Unit) {
    val theme = LocalCrateTheme.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            Fmt.index(index),
            modifier = Modifier.width(24.dp),
            style = CrateType.mono(TextSize.CAPTION, FontWeight.SemiBold),
            color = theme.secondaryText,
            maxLines = 1,
            softWrap = false
        )
        Icon(
            file.kind.icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (file.isSystemJunk) theme.secondaryText else theme.primaryText
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                file.name,
                style = CrateType.mono(TextSize.FOOTNOTE, FontWeight.SemiBold),
                textDecoration = if (willPurge) TextDecoration.LineThrough else null,
                color = if (willPurge) theme.secondaryText else theme.primaryText,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis
            )
            Text(
                "${Fmt.bytes(file.bytes)} · ${if (file.isDirectory) L("FOLDER") else L("FILE")}",
                style = CrateType.mono(TextSize.CAPTION2),
                color = theme.secondaryText,
                maxLines = 1
            )
        }
        if (willPurge) {
            Tag(L("PURGE"), filled = true)
        } else if (file.isSystemJunk) {
            Tag(L("JUNK"))
        }
        Box(
            Modifier
                .size(24.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(CrateIcons.Close, contentDescription = L("Remove %s", file.name), modifier = Modifier.size(14.dp), tint = theme.secondaryText)
        }
    }
}
