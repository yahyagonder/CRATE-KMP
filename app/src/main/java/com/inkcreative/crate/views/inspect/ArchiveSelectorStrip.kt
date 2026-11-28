//
//  ArchiveSelectorStrip.kt
//  crate
//
//  Horizontal strip of imported archives.
//

package com.inkcreative.crate.views.inspect

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.LED
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.designsystem.components.dashedBorder
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.InspectViewModel

@Composable
fun ArchiveSelectorStrip(model: InspectViewModel, onImport: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(L("A0 // SOURCE"))
            Spacer(Modifier.weight(1f))
            if (model.isProbing) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(10.dp), color = theme.accent, strokeWidth = 1.5.dp)
                    Text(L("PROBING HEADERS…"), style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold), color = theme.accent)
                }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (archive in model.archives) {
                ArchivePill(archive, selected = archive.id == model.selectedArchiveID) { model.selectArchive(archive.id) }
            }
            Row(
                Modifier
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onImport)
                    .dashedBorder(theme.border, radius = 100.dp, dash = 3f, gap = 3f)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(CrateIcons.Plus, contentDescription = null, modifier = Modifier.size(13.dp), tint = theme.secondaryText)
                Text(L("IMPORT"), style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold), color = theme.secondaryText)
            }
        }
    }
}

@Composable
private fun ArchivePill(archive: ArchiveDescriptor, selected: Boolean, onSelect: () -> Unit) {
    val theme = LocalCrateTheme.current
    Row(
        Modifier
            .semantics { this.selected = selected }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onSelect)
            .background(if (selected) theme.surface else Color.Transparent, CircleShape)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) theme.accent else theme.border, CircleShape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LED(isOn = selected)
        Text(
            archive.badge,
            style = CrateType.mono(TextSize.CAPTION2, CrateType.Heavy),
            color = if (selected) theme.accent else theme.secondaryText,
            maxLines = 1
        )
        Text(
            archive.fileName,
            style = CrateType.mono(TextSize.CAPTION, if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (selected) theme.primaryText else theme.secondaryText,
            maxLines = 1
        )
    }
}
