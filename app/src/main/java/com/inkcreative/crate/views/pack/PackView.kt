//
//  PackView.kt
//  crate
//
//  PACK & SEAL screen.
//

package com.inkcreative.crate.views.pack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.BottomDock
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.KeyVariant
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.ShrinkingText
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.PackViewModel
import java.util.Locale

@Composable
fun PackView(model: PackViewModel, onAddFiles: () -> Unit, onAddFolder: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Content keeps to a readable column on tablets and unfolded screens.
            val side = maxOf(CrateMetrics.gutter, (maxWidth - CrateMetrics.contentWidth) / 2 + CrateMetrics.gutter)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = side, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                StagingQueueCard(model, onAddFiles, onAddFolder)
                FormatCard(model)
                CompressionCard(model)
                HygieneCard(model)
            }
        }

        BottomDock(model.console, footnote = if (model.console.isRunning) null else model.sealBlocker) {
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
                    L("SEAL ARCHIVE %s", model.format.fileExtension.uppercase(Locale.ROOT)),
                    style = CrateType.mono(TextSize.CALLOUT, CrateType.Heavy),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text("≈ ${Fmt.bytes(model.estimatedBytes)}", style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold), maxLines = 1, softWrap = false)
            }
        }
    }
}
