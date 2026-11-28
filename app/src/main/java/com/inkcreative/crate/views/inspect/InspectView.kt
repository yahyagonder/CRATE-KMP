//
//  InspectView.kt
//  crate
//
//  INSPECT & EXTRACT screen.
//

package com.inkcreative.crate.views.inspect

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.BottomDock
import com.inkcreative.crate.designsystem.components.CardSegment
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.KeyVariant
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.ShrinkingText
import com.inkcreative.crate.designsystem.components.cardSegment
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.InspectViewModel
import com.inkcreative.crate.views.sheets.PasswordSheet
import com.inkcreative.crate.views.sheets.PeekSheet

@Composable
fun InspectView(model: InspectViewModel, onImport: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    val archive = model.archive

    Column(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Content keeps to a readable column on tablets and unfolded screens.
            val side = maxOf(CrateMetrics.gutter, (maxWidth - CrateMetrics.contentWidth) / 2 + CrateMetrics.gutter)
            val entries = model.visibleEntries
            val selection = model.selection
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = side, vertical = 16.dp)) {
                if (model.archives.isNotEmpty()) {
                    item(key = "strip") {
                        ArchiveSelectorStrip(model, onImport)
                        Spacer(Modifier.height(16.dp))
                    }
                }
                model.banner?.let { banner ->
                    item(key = "banner") {
                        BannerCard(banner, onDismiss = { model.banner = null })
                        Spacer(Modifier.height(16.dp))
                    }
                }
                if (archive == null) {
                    item(key = "empty") { EmptyArchiveCard(isProbing = model.isProbing, onImport = onImport) }
                } else {
                    item(key = "telemetry") {
                        TelemetryCard(archive, engineName = model.engine?.backingLibrary, isLocked = model.isLocked, isUnlocked = model.isUnlocked)
                        Spacer(Modifier.height(16.dp))
                    }
                    if (archive.notes.isNotEmpty()) {
                        item(key = "notes") {
                            NotesCard(archive.notes)
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                    item(key = "filter") {
                        FilterStrip(model)
                        Spacer(Modifier.height(16.dp))
                    }
                    // The index is one card drawn as list items, so 20,000 rows stay lazy.
                    item(key = "index-header") {
                        FileIndexHeader(
                            selectedCount = model.selectedVisible.size,
                            shownCount = entries.size,
                            modifier = Modifier.cardSegment(theme, CardSegment.TOP)
                        )
                    }
                    if (entries.isEmpty()) {
                        item(key = "index-empty") {
                            FileIndexEmptyState(archive, Modifier.cardSegment(theme, CardSegment.BOTTOM))
                        }
                    } else {
                        itemsIndexed(entries, contentType = { _, _ -> "row" }) { index, entry ->
                            val isLast = index == entries.lastIndex
                            FileRow(
                                index = index + 1,
                                entry = entry,
                                isSelected = entry.id in selection,
                                isLast = isLast,
                                onToggle = { model.toggle(entry) },
                                onPeek = { model.requestPeek(entry) },
                                modifier = Modifier.cardSegment(theme, if (isLast) CardSegment.BOTTOM else CardSegment.MIDDLE)
                            )
                        }
                    }
                }
            }
        }

        // Nothing to extract yet: the empty-state card carries the import button.
        if (archive != null) {
            BottomDock(model.console) {
                MechanicalButton(
                    onClick = model::requestExtract,
                    modifier = Modifier.fillMaxWidth(),
                    variant = KeyVariant.PRIMARY,
                    size = KeySize.LARGE,
                    enabled = model.canExtract
                ) {
                    Icon(if (model.isLocked) CrateIcons.LockFilled else CrateIcons.Extract, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    ShrinkingText(
                        model.ctaTitle,
                        style = CrateType.mono(TextSize.CALLOUT, CrateType.Heavy),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(Fmt.bytes(model.extractBytes), style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold), maxLines = 1, softWrap = false)
                }
            }
        }
    }

    val prompt = model.passwordPrompt
    // Runs the action that asked for the key once the sheet is gone.
    LaunchedEffect(prompt) {
        if (prompt == null) model.flushQueuedAction()
    }
    if (prompt != null && archive != null) {
        PasswordSheet(
            archive = archive,
            reason = when (prompt) {
                is InspectViewModel.PendingAction.Peek -> L("PEEK › %s", prompt.entry.name)
                InspectViewModel.PendingAction.Extract -> model.ctaTitle
            },
            onSubmit = { model.submitPassword(it) },
            onCancel = { model.passwordPrompt = null }
        )
    }

    model.peekRequest?.let { request ->
        PeekSheet(entry = request.entry, archive = request.archive, load = { model.loadPeek(request) }, onDismiss = { model.peekRequest = null })
    }
}
