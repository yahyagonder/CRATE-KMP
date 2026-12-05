//
//  FileIndex.kt
//  crate
//
//  Filter strip and the archive index rows.
//

package com.inkcreative.crate.views.inspect

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CheckSquare
import com.inkcreative.crate.designsystem.components.Hairline
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.LatchChip
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.SearchWell
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.designsystem.components.Tag
import com.inkcreative.crate.designsystem.icon
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.InspectViewModel

@Composable
fun FilterStrip(
    model: InspectViewModel,
    modifier: Modifier = Modifier,
    searchFocusRequester: FocusRequester? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SearchWell(
            text = model.searchText,
            onTextChange = { model.searchText = it },
            prompt = L("FILTER INDEX…"),
            focusRequester = searchFocusRequester
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            LatchChip(
                title = L("[ HIDE SYSTEM JUNK (.DS_Store) ]"),
                isOn = model.hideJunk,
                onToggle = { model.hideJunk = it },
                modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
            )
            MechanicalButton(
                title = if (model.allVisibleSelected) L("CLEAR") else L("SELECT ALL"),
                onClick = model::toggleAllVisible,
                size = KeySize.COMPACT,
                enabled = model.visibleEntries.isNotEmpty()
            )
        }
    }
}

/// The index card's header row; the rows below it are separate list items.
@Composable
fun FileIndexHeader(selectedCount: Int, shownCount: Int, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(L("A2 // INDEX"), Modifier.weight(1f))
            SectionLabel(L("%s SEL · %s SHOWN", Fmt.index(selectedCount), Fmt.index(shownCount)))
        }
        Hairline()
    }
}

@Composable
fun FileIndexEmptyState(archive: ArchiveDescriptor, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    Column(
        modifier.fillMaxWidth().padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            if (archive.entries.isEmpty()) CrateIcons.Lock else CrateIcons.Filter,
            contentDescription = null,
            modifier = Modifier.size(26.dp),
            tint = theme.secondaryText
        )
        Text(
            text = when {
                archive.entries.isNotEmpty() -> L("NO ENTRIES MATCH FILTER")
                archive.isEncrypted -> L("INDEX SEALED · UNLOCK TO LIST")
                else -> L("ARCHIVE IS EMPTY")
            },
            style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold),
            color = theme.secondaryText
        )
    }
}

@Composable
fun FileRow(
    index: Int,
    entry: ArchiveEntry,
    isSelected: Boolean,
    isLast: Boolean,
    onToggle: () -> Unit,
    onPeek: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalCrateTheme.current
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .semantics { selected = isSelected }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
                .background(if (isSelected) theme.accent.copy(alpha = 0.07f) else Color.Transparent)
                .drawBehind {
                    if (isSelected) drawRect(theme.accent, size = Size(3.dp.toPx(), size.height))
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                Fmt.index(index),
                modifier = Modifier.width(if (index >= 1000) 40.dp else if (index >= 100) 30.dp else 20.dp),
                style = CrateType.mono(TextSize.CAPTION, FontWeight.SemiBold),
                color = if (isSelected) theme.accent else theme.secondaryText,
                maxLines = 1,
                softWrap = false
            )
            CheckSquare(isOn = isSelected)
            Icon(
                entry.kind.icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (entry.isSystemJunk) theme.secondaryText else theme.primaryText
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entry.name,
                        modifier = Modifier.weight(1f, fill = false),
                        style = CrateType.mono(TextSize.FOOTNOTE, FontWeight.SemiBold),
                        color = if (entry.isSystemJunk) theme.secondaryText else theme.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis
                    )
                    if (entry.isEncrypted) {
                        Icon(CrateIcons.LockFilled, contentDescription = null, modifier = Modifier.size(10.dp), tint = theme.accent)
                    }
                    if (entry.isSystemJunk) Tag(L("JUNK"))
                }
                Text(
                    "${entry.folder} · ${Fmt.bytes(entry.uncompressedBytes)}",
                    style = CrateType.mono(TextSize.CAPTION2),
                    color = theme.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    ratioText(entry),
                    style = CrateType.mono(TextSize.CAPTION2, CrateType.Heavy),
                    color = if ((entry.savedFraction ?: 0.0) >= 0.5) theme.accent else theme.secondaryText,
                    maxLines = 1,
                    softWrap = false
                )
                MechanicalButton(L("PEEK"), onClick = onPeek, size = KeySize.COMPACT)
            }
        }
        if (!isLast) {
            Box(Modifier.padding(start = 12.dp)) { Hairline() }
        }
    }
}

/// `-77%`, or `≈-77%` when the format only knows a shared (solid) compressed size.
private fun ratioText(entry: ArchiveEntry): String {
    val saved = entry.savedFraction ?: return "—"
    val value = if (saved < 0.005) Fmt.percent(saved) else "-${Fmt.percent(saved)}"
    return if (entry.compressedIsEstimate) "≈$value" else value
}
