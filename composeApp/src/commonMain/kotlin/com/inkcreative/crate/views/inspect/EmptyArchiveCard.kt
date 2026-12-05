//
//  EmptyArchiveCard.kt
//  crate
//
//  Shown until the first archive is imported.
//

package com.inkcreative.crate.views.inspect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CrateCard
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.KeyVariant
import com.inkcreative.crate.designsystem.components.LED
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.utilities.L

@Composable
fun EmptyArchiveCard(
    isProbing: Boolean,
    onImport: () -> Unit,
    onLoadSample: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalCrateTheme.current
    CrateCard(modifier, padding = 24.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(L("A1 // NO ARCHIVE LOADED"), Modifier.weight(1f))
                LED(isOn = false)
            }
            Icon(CrateIcons.Box, contentDescription = null, modifier = Modifier.padding(top = 8.dp).size(40.dp), tint = theme.accent)
            Text(L("OPEN AN ARCHIVE TO INSPECT IT"), style = CrateType.header(TextSize.HEADLINE), textAlign = TextAlign.Center)
            Text(
                "ZIP · 7Z · RAR · TAR · GZ · XZ · BZ2",
                style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold),
                color = theme.secondaryText,
                textAlign = TextAlign.Center
            )
            Text(
                L("LISTED, PEEKED AND EXTRACTED ON THIS DEVICE · NOTHING IS UPLOADED"),
                style = CrateType.mono(TextSize.CAPTION2),
                color = theme.secondaryText,
                textAlign = TextAlign.Center
            )
            MechanicalButton(
                onClick = onImport,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                variant = KeyVariant.PRIMARY,
                size = KeySize.LARGE,
                enabled = !isProbing
            ) {
                if (isProbing) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = theme.onAccent, strokeWidth = 2.dp)
                } else {
                    Icon(CrateIcons.Import, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (isProbing) L("PROBING HEADERS…") else L("IMPORT FILE"), maxLines = 1, softWrap = false)
            }
            MechanicalButton(
                onClick = onLoadSample,
                modifier = Modifier.fillMaxWidth(),
                variant = KeyVariant.SECONDARY,
                size = KeySize.REGULAR,
                enabled = !isProbing
            ) {
                Icon(CrateIcons.Box, contentDescription = null, modifier = Modifier.size(15.dp), tint = theme.accent)
                Spacer(Modifier.width(8.dp))
                Text(L("LOAD SAMPLE ARCHIVE"), maxLines = 1, softWrap = false)
            }
        }
    }
}
