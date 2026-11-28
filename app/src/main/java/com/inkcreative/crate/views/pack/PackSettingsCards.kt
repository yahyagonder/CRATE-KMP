//
//  PackSettingsCards.kt
//  crate
//
//  Format, compression and hygiene settings.
//

package com.inkcreative.crate.views.pack

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CrateCard
import com.inkcreative.crate.designsystem.components.CrateTextField
import com.inkcreative.crate.designsystem.components.Hairline
import com.inkcreative.crate.designsystem.components.KeySelector
import com.inkcreative.crate.designsystem.components.Readout
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.designsystem.components.SegmentedMeter
import com.inkcreative.crate.designsystem.components.TactileSwitch
import com.inkcreative.crate.models.ArchiveFormat
import com.inkcreative.crate.models.CompressionLevel
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.PackViewModel
import java.util.Locale

@Composable
fun FormatCard(model: PackViewModel, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    val well = RoundedCornerShape(8.dp)
    CrateCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel(L("B2 // CONTAINER FORMAT"))
            KeySelector(
                options = ArchiveFormat.packable,
                selection = model.format,
                onSelect = { model.format = it },
                title = { "[ ${it.fileExtension.uppercase(Locale.ROOT)} ]" },
                caption = { it.packCaption }
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(theme.background, well)
                    .border(1.dp, theme.border, well)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CrateTextField(
                    value = model.archiveName,
                    onValueChange = { model.archiveName = it },
                    placeholder = L("Archive name"),
                    style = CrateType.mono(TextSize.FOOTNOTE, FontWeight.SemiBold),
                    modifier = Modifier.weight(1f)
                )
                Text(model.format.fileExtension, style = CrateType.mono(TextSize.FOOTNOTE, CrateType.Heavy), color = theme.accent)
            }
            Text(
                L("NOTE: .RAR IS PROPRIETARY & SUPPORTED IN READ/EXTRACT MODE ONLY."),
                style = CrateType.mono(TextSize.CAPTION2),
                color = theme.secondaryText
            )
        }
    }
}

@Composable
fun CompressionCard(model: PackViewModel, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    CrateCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel(L("B3 // COMPRESSION LEVEL"))
            KeySelector(
                options = CompressionLevel.entries,
                selection = model.level,
                onSelect = { model.level = it },
                title = { it.label },
                caption = { it.setting(model.format) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                Readout(L("INPUT"), Fmt.bytes(model.inputBytes))
                Icon(CrateIcons.ArrowRight, contentDescription = null, modifier = Modifier.padding(bottom = 3.dp).size(14.dp), tint = theme.secondaryText)
                Readout(L("EST. OUTPUT"), Fmt.bytes(model.estimatedBytes))
            }
            SegmentedMeter(fraction = model.estimatedSaved, segments = 32, height = 10.dp)
            Text(
                L("RATIO: %s SAVED · ESTIMATE", Fmt.percent(model.estimatedSaved)),
                style = CrateType.mono(TextSize.CAPTION, CrateType.Heavy),
                color = theme.accent
            )
        }
    }
}

@Composable
fun HygieneCard(model: PackViewModel, modifier: Modifier = Modifier) {
    CrateCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionLabel(L("B4 // PRIVACY & HYGIENE"))

            TactileSwitch(isOn = model.stripJunk, onToggle = { model.stripJunk = it }) {
                SwitchLabel(L("STRIP MACOS JUNK"), L("(.DS_Store & __MACOSX) · %s FOUND", Fmt.index(model.junkCount)))
            }

            Hairline()

            TactileSwitch(isOn = model.scrubMetadata, onToggle = { model.scrubMetadata = it }) {
                SwitchLabel(L("SCRUB METADATA & TIMESTAMPS"), L("MTIME → 1980 · OWNER → 0 · XATTRS DROPPED"))
            }

            Hairline()

            TactileSwitch(isOn = model.encrypt, onToggle = { model.encrypt = it }, enabled = model.format.supportsAES) {
                SwitchLabel(
                    L("AES-256 PASSWORD PROTECTION"),
                    if (model.format.supportsAES) L("PBKDF2-SHA256 KEY DERIVATION") else L("UNAVAILABLE FOR .TAR.GZ · USE .ZIP OR .7Z")
                )
            }

            AnimatedVisibility(
                visible = model.encrypt,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                PassphraseWells(model)
            }
        }
    }
}

private enum class PassphraseField { ENTRY, CONFIRMATION }

/// The passphrase is typed, then repeated, and only one of the two is ever an editable
/// field, as in the iOS app (where two secure fields on screen together make AutoFill
/// treat the pair as a sign-up form). Tapping the settled passphrase reopens it and
/// clears the repeat.
@Composable
private fun PassphraseWells(model: PackViewModel) {
    val theme = LocalCrateTheme.current
    val style = CrateType.mono(TextSize.FOOTNOTE, FontWeight.SemiBold)
    var revealed by remember { mutableStateOf(false) }
    var repeating by remember { mutableStateOf(false) }
    var pendingFocus by remember { mutableStateOf<PassphraseField?>(null) }
    val entryFocus = remember { FocusRequester() }
    val repeatFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(model.encrypt) { if (!model.encrypt) repeating = false }
    // A field can only take focus once it is on screen, so the request waits for the next composition.
    LaunchedEffect(pendingFocus) {
        when (pendingFocus) {
            PassphraseField.ENTRY -> entryFocus.requestFocus()
            PassphraseField.CONFIRMATION -> repeatFocus.requestFocus()
            null -> return@LaunchedEffect
        }
        pendingFocus = null
    }

    fun beginRepeat() {
        if (model.password.length < 4) return
        repeating = true
        pendingFocus = PassphraseField.CONFIRMATION
    }

    fun editPassphrase() {
        model.passwordConfirmation = ""
        repeating = false
        pendingFocus = PassphraseField.ENTRY
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (repeating) {
            PassphraseWell(CrateIcons.Key, isLit = true, onClick = { editPassphrase() }, clickLabel = L("Edit passphrase")) {
                Text(
                    if (revealed) model.password else "•".repeat(model.password.length),
                    style = style,
                    color = theme.primaryText,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Icon(CrateIcons.Edit, contentDescription = null, modifier = Modifier.padding(horizontal = 6.dp).size(15.dp), tint = theme.secondaryText)
            }
        } else {
            PassphraseWell(CrateIcons.Key, isLit = true) {
                CrateTextField(
                    value = model.password,
                    onValueChange = { model.password = it },
                    placeholder = L("PASSPHRASE (≥ 4 CHARS)"),
                    style = style,
                    modifier = Modifier.weight(1f).focusRequester(entryFocus),
                    secure = !revealed,
                    imeAction = ImeAction.Next,
                    onSubmit = { beginRepeat() }
                )
                RevealButton(revealed) { revealed = !revealed }
            }
        }

        if (repeating) {
            // Lights up once both entries agree; SEAL stays blocked until then.
            PassphraseWell(CrateIcons.KeyOutline, isLit = model.passwordsMatch) {
                CrateTextField(
                    value = model.passwordConfirmation,
                    onValueChange = { model.passwordConfirmation = it },
                    placeholder = L("REPEAT PASSPHRASE"),
                    style = style,
                    modifier = Modifier.weight(1f).focusRequester(repeatFocus),
                    secure = !revealed,
                    imeAction = ImeAction.Done,
                    onSubmit = { focusManager.clearFocus() }
                )
                if (model.passwordConfirmation.isNotEmpty()) {
                    // The dock's footnote already says when they differ.
                    Icon(
                        if (model.passwordsMatch) CrateIcons.Check else CrateIcons.Close,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = if (model.passwordsMatch) theme.accent else theme.secondaryText
                    )
                }
                RevealButton(revealed) { revealed = !revealed }
            }
        } else {
            PassphraseWell(
                CrateIcons.KeyOutline,
                isLit = false,
                onClick = { beginRepeat() },
                enabled = model.password.length >= 4
            ) {
                Text(L("REPEAT PASSPHRASE"), style = style, color = theme.secondaryText, maxLines = 1, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PassphraseWell(
    icon: ImageVector,
    isLit: Boolean,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    clickLabel: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val theme = LocalCrateTheme.current
    val well = RoundedCornerShape(8.dp)
    val tap = if (onClick == null) Modifier else Modifier
        .clip(well)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { if (clickLabel != null) contentDescription = clickLabel }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .then(tap)
            .background(theme.background, well)
            .border(if (isLit) 1.5.dp else 1.dp, if (isLit) theme.accent else theme.border, well)
            .padding(start = 12.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = theme.accent)
        content()
    }
}

@Composable
private fun RevealButton(revealed: Boolean, onToggle: () -> Unit) {
    val theme = LocalCrateTheme.current
    val label = if (revealed) L("Hide passphrase") else L("Show passphrase")
    Box(
        Modifier
            .size(28.dp)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(if (revealed) CrateIcons.EyeOff else CrateIcons.Eye, contentDescription = null, modifier = Modifier.size(17.dp), tint = theme.secondaryText)
    }
}

@Composable
private fun SwitchLabel(title: String, detail: String) {
    val theme = LocalCrateTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = CrateType.mono(TextSize.CAPTION, CrateType.Heavy), color = theme.primaryText)
        Text(detail, style = CrateType.mono(TextSize.CAPTION2), color = theme.secondaryText)
    }
}
