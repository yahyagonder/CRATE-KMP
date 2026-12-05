//
//  PeekSheet.kt
//  crate
//
//  Quick-inspect sheet for a single entry.
//

package com.inkcreative.crate.views.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CrateCard
import com.inkcreative.crate.designsystem.components.Hairline
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.LED
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.Readout
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.designsystem.icon
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.platform.PlatformOutputActions
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.InspectViewModel

@Composable
fun PeekSheet(
    entry: ArchiveEntry,
    archive: ArchiveDescriptor,
    state: InspectViewModel.PeekState,
    onDismiss: () -> Unit,
) {
    val theme = LocalCrateTheme.current

    // Solid formats only know a block's compressed size, so per-file figures are shares.
    fun estimate(value: String): String = if (entry.compressedIsEstimate) "≈ $value" else value

    CrateSheet(onDismiss) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LED(isOn = true, size = 7.dp)
            SectionLabel(L("PEEK // QUICK INSPECT"), Modifier.weight(1f))
            if (PlatformOutputActions.supportsExternalPeekOpen) {
                val loaded = (state as? InspectViewModel.PeekState.Loaded)?.content
                val peekBytes = when (loaded) {
                    is PeekContent.Text -> loaded.text.encodeToByteArray()
                    is PeekContent.Binary -> loaded.bytes
                    is PeekContent.Image -> loaded.data
                    else -> null
                }
                if (peekBytes != null) {
                    MechanicalButton(
                        PlatformOutputActions.secondaryFileActionLabel,
                        onClick = { PlatformOutputActions.openPeekBytesExternally(entry.name, peekBytes) },
                        size = KeySize.COMPACT
                    )
                }
            }
            MechanicalButton(L("CLOSE"), onClick = onDismiss, size = KeySize.COMPACT)
        }
        Hairline()

        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Title block.
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                val plate = RoundedCornerShape(8.dp)
                Box(
                    Modifier.size(48.dp).background(theme.surface, plate).border(1.dp, theme.border, plate),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(entry.kind.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(entry.name, style = CrateType.header(TextSize.HEADLINE), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${archive.fileName} › ${entry.folder}",
                        style = CrateType.mono(TextSize.CAPTION2),
                        color = theme.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis
                    )
                }
            }

            // Spec grid.
            CrateCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Readout(L("SIZE"), Fmt.bytes(entry.uncompressedBytes), Modifier.weight(1f))
                        Readout(L("PACKED"), estimate(Fmt.bytes(entry.compressedBytes)), Modifier.weight(1f))
                        Readout(L("SAVED"), entry.savedFraction?.let { estimate(Fmt.percent(it)) } ?: "—", Modifier.weight(1f), highlighted = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Readout(L("METHOD"), entry.method, Modifier.weight(1f))
                        Readout(L("CRC32"), entry.crc32?.let { (it and 0xFFFF_FFFFL).toString(16).uppercase().padStart(8, '0') } ?: "—", Modifier.weight(1f))
                        Readout(L("MODIFIED"), entry.modified ?: "—", Modifier.weight(1f))
                    }
                }
            }

            // Preview window.
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel(L("PREVIEW"))
                val window = RoundedCornerShape(10.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(theme.surface, window)
                        .border(1.dp, theme.border, window)
                        .padding(14.dp)
                ) {
                    when (state) {
                        InspectViewModel.PeekState.Loading -> Row(
                            Modifier.fillMaxWidth().defaultMinSize(minHeight = 120.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = theme.accent, strokeWidth = 2.dp)
                            Text(L("DECODING BLOCK…"), style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold), color = theme.secondaryText)
                        }
                        is InspectViewModel.PeekState.Failed -> PeekPlaceholder(CrateIcons.Failure, state.message)
                        is InspectViewModel.PeekState.Loaded -> PeekContentView(state.content)
                    }
                }
            }

            Text(
                L("PARTIAL STREAM DECODE · 0 BYTES WRITTEN TO DISK"),
                style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                color = theme.secondaryText
            )
            Spacer(Modifier.size(4.dp))
        }
    }
}
