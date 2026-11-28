//
//  TelemetryCard.kt
//  crate
//
//  Archive summary, notes and import banner.
//

package com.inkcreative.crate.views.inspect

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CrateCard
import com.inkcreative.crate.designsystem.components.Hairline
import com.inkcreative.crate.designsystem.components.LED
import com.inkcreative.crate.designsystem.components.Readout
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.designsystem.components.SegmentedMeter
import com.inkcreative.crate.designsystem.components.dashedBorder
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L

@Composable
fun BannerCard(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .fillMaxWidth()
            .background(theme.accent.copy(alpha = 0.08f), shape)
            .border(1.dp, theme.accent, shape)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(CrateIcons.Warning, contentDescription = null, modifier = Modifier.size(18.dp), tint = theme.accent)
        Text(text, modifier = Modifier.weight(1f), style = CrateType.mono(TextSize.CAPTION, FontWeight.SemiBold))
        Icon(
            CrateIcons.Close,
            contentDescription = L("Dismiss"),
            modifier = Modifier
                .size(18.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            tint = theme.secondaryText
        )
    }
}

@Composable
fun TelemetryCard(archive: ArchiveDescriptor, engineName: String?, isLocked: Boolean, isUnlocked: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    CrateCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val roomy = maxWidth >= 330.dp
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("[${archive.badge}]", style = CrateType.mono(TextSize.CALLOUT, CrateType.Heavy), color = theme.accent, maxLines = 1)
                    if (archive.isEncrypted) {
                        Row(
                            Modifier
                                .background(if (isUnlocked) Color.Transparent else theme.accent, CircleShape)
                                .border(1.dp, theme.accent, CircleShape)
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val ink = if (isUnlocked) theme.accent else theme.onAccent
                            Icon(
                                if (isLocked) CrateIcons.LockFilled else CrateIcons.LockOpenFilled,
                                contentDescription = null,
                                modifier = Modifier.size(10.dp),
                                tint = ink
                            )
                            Text(
                                "${archive.cipher ?: L("ENCRYPTED")} · ${if (isLocked) L("LOCKED") else L("UNLOCKED")}",
                                style = CrateType.mono(TextSize.CAPTION2, CrateType.Heavy),
                                color = ink,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    SectionLabel(if (roomy || !archive.isEncrypted) L("A1 // TELEMETRY") else "A1")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(archive.fileName, style = CrateType.header(), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                Text(L("FORMAT: %s", archive.spec), style = CrateType.mono(TextSize.CAPTION), color = theme.secondaryText)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                Readout(L("ORIGINAL"), archive.originalBytes?.let(Fmt::bytes) ?: "— —")
                Icon(CrateIcons.ArrowRight, contentDescription = null, modifier = Modifier.padding(bottom = 3.dp).size(14.dp), tint = theme.secondaryText)
                Readout(L("ARCHIVE"), Fmt.bytes(archive.archiveBytes))
                Spacer(Modifier.weight(1f))
                Readout(L("ITEMS"), Fmt.index(archive.entries.size), alignment = Alignment.End)
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SegmentedMeter(fraction = archive.savedFraction ?: 0.0, segments = 32)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        archive.savedFraction?.let { L("RATIO: %s SAVED", Fmt.percent(it)) } ?: L("RATIO: PENDING DECODE"),
                        modifier = Modifier.weight(1f),
                        style = CrateType.mono(TextSize.CAPTION, CrateType.Heavy),
                        color = theme.accent
                    )
                    Text(
                        L("JUNK %s", Fmt.index(archive.junkCount)),
                        style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                        color = theme.secondaryText
                    )
                }
            }

            Hairline()

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold)
                LED(isOn = engineName != null)
                Spacer(Modifier.width(6.dp))
                Text(L("ENGINE: %s", engineName ?: L("NONE")), modifier = Modifier.weight(1f), style = style, color = theme.secondaryText)
                Text(L("ON-DEVICE"), style = style, color = theme.secondaryText)
            }
        }
    }
}

@Composable
fun NotesCard(notes: List<String>, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    Column(
        modifier
            .fillMaxWidth()
            .dashedBorder(theme.border, radius = 10.dp, dash = 4f, gap = 3f)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (note in notes) {
            Text(L("NOTE: %s", note), style = CrateType.mono(TextSize.CAPTION2, FontWeight.SemiBold), color = theme.secondaryText)
        }
    }
}
