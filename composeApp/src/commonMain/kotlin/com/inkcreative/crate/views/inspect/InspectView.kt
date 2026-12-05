//
//  InspectView.kt
//  crate
//
//  INSPECT & EXTRACT screen.
//

package com.inkcreative.crate.views.inspect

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.BottomDock
import com.inkcreative.crate.designsystem.components.CardSegment
import com.inkcreative.crate.designsystem.components.ConsolePanel
import com.inkcreative.crate.designsystem.components.Hairline
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.KeyVariant
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.ShrinkingText
import com.inkcreative.crate.designsystem.components.StandbyConsoleBar
import com.inkcreative.crate.designsystem.components.cardSegment
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.InspectViewModel
import com.inkcreative.crate.viewmodels.OperationConsole
import com.inkcreative.crate.views.sheets.PasswordSheet
import com.inkcreative.crate.views.sheets.PeekSheet

@Composable
fun InspectView(
    model: InspectViewModel,
    onImport: () -> Unit,
    onLoadSample: () -> Unit,
    modifier: Modifier = Modifier,
    isExpanded: Boolean = false,
    searchFocusRequester: FocusRequester? = null,
    searchFocusTrigger: Int = 0,
    topContentPadding: Dp = 0.dp,
) {
    val archive = model.archive

    if (isExpanded) {
        ExpandedInspectView(
            model = model,
            archive = archive,
            onImport = onImport,
            onLoadSample = onLoadSample,
            searchFocusRequester = searchFocusRequester,
            searchFocusTrigger = searchFocusTrigger,
            topContentPadding = topContentPadding,
            modifier = modifier
        )
    } else {
        CompactInspectView(
            model = model,
            archive = archive,
            onImport = onImport,
            onLoadSample = onLoadSample,
            searchFocusRequester = searchFocusRequester,
            searchFocusTrigger = searchFocusTrigger,
            topContentPadding = topContentPadding,
            modifier = modifier
        )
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
            isVerifying = model.isVerifyingPassword,
            attempts = model.passwordAttempts,
            onSubmit = model::submitPassword,
            onCancel = model::cancelPasswordPrompt
        )
    }

    model.peekRequest?.let { request ->
        PeekSheet(
            entry = request.entry,
            archive = request.archive,
            state = model.peekState,
            onDismiss = model::dismissPeek
        )
    }
}

@Composable
private fun CompactInspectView(
    model: InspectViewModel,
    archive: ArchiveDescriptor?,
    onImport: () -> Unit,
    onLoadSample: () -> Unit,
    searchFocusRequester: FocusRequester?,
    searchFocusTrigger: Int,
    topContentPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val theme = LocalCrateTheme.current
    val listState = rememberLazyListState()
    LaunchedEffect(searchFocusTrigger, archive?.id) {
        if (searchFocusTrigger > 0 && archive != null) {
            listState.scrollToItem(0)
            try {
                searchFocusRequester?.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Content keeps to a readable column on tablets and unfolded screens.
            val side = maxOf(CrateMetrics.gutter, (maxWidth - CrateMetrics.contentWidth) / 2 + CrateMetrics.gutter)
            val entries = model.visibleEntries
            val selection = model.selection
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = side, end = side, top = topContentPadding + 16.dp, bottom = 16.dp)
            ) {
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
                    item(key = "empty") { EmptyArchiveCard(isProbing = model.isProbing, onImport = onImport, onLoadSample = onLoadSample) }
                } else {
                    item(key = "telemetry") {
                        TelemetryCard(
                            archive = archive,
                            engineName = model.engine?.backingLibrary,
                            isLocked = model.isLocked,
                            isUnlocked = model.isUnlocked,
                            sha256 = model.currentSha256,
                            onCopySha256 = model::copyCurrentSha256
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                    if (archive.notes.isNotEmpty()) {
                        item(key = "notes") {
                            NotesCard(archive.notes)
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                    item(key = "filter") {
                        FilterStrip(model, searchFocusRequester = searchFocusRequester)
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
                ExtractCtaButton(model)
            }
        }
    }
}

@Composable
private fun ExpandedInspectView(
    model: InspectViewModel,
    archive: ArchiveDescriptor?,
    onImport: () -> Unit,
    onLoadSample: () -> Unit,
    searchFocusRequester: FocusRequester?,
    searchFocusTrigger: Int,
    topContentPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val theme = LocalCrateTheme.current
    if (archive == null) {
        Box(
            modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = topContentPadding + 24.dp, bottom = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (model.archives.isNotEmpty()) {
                    ArchiveSelectorStrip(model, onImport)
                }
                model.banner?.let { banner ->
                    BannerCard(banner, onDismiss = { model.banner = null })
                }
                EmptyArchiveCard(isProbing = model.isProbing, onImport = onImport, onLoadSample = onLoadSample)
            }
        }
        return
    }

    val entries = model.visibleEntries
    val selection = model.selection
    val listState = rememberLazyListState()
    LaunchedEffect(searchFocusTrigger, archive.id) {
        if (searchFocusTrigger > 0) {
            listState.scrollToItem(0)
            try {
                searchFocusRequester?.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    Row(modifier.fillMaxSize()) {
        // Left pane: Archive Source, Telemetry, Notes & Extract CTA
        Column(Modifier.width(380.dp).fillMaxHeight()) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = topContentPadding + 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ArchiveSelectorStrip(model, onImport)
                model.banner?.let { banner ->
                    BannerCard(banner, onDismiss = { model.banner = null })
                }
                TelemetryCard(
                    archive = archive,
                    engineName = model.engine?.backingLibrary,
                    isLocked = model.isLocked,
                    isUnlocked = model.isUnlocked,
                    sha256 = model.currentSha256,
                    onCopySha256 = model::copyCurrentSha256
                )
                if (archive.notes.isNotEmpty()) {
                    NotesCard(archive.notes)
                }
            }
            Hairline()
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                ExtractCtaButton(model)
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

        // Right pane: Filter Strip, File Index & Live Console (scrolls underneath the frosted header)
        Column(Modifier.weight(1f).fillMaxHeight()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topContentPadding + 14.dp, bottom = 16.dp)
            ) {
                item(key = "filter") {
                    FilterStrip(
                        model = model,
                        searchFocusRequester = searchFocusRequester
                    )
                    Spacer(Modifier.height(14.dp))
                }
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
private fun ExtractCtaButton(model: InspectViewModel) {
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
