//
//  PasswordSheet.kt
//  crate
//
//  Passphrase entry for encrypted archives.
//

package com.inkcreative.crate.views.sheets

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CrateTextField
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.KeyVariant
import com.inkcreative.crate.designsystem.components.LED
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PasswordSheet(archive: ArchiveDescriptor, reason: String, onSubmit: suspend (String) -> Boolean, onCancel: () -> Unit) {
    val theme = LocalCrateTheme.current
    var passphrase by remember { mutableStateOf("") }
    var attempts by remember { mutableIntStateOf(0) }
    var isVerifying by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val shake = remember { Animatable(0f) }

    fun submit() {
        if (passphrase.isEmpty() || isVerifying) return
        isVerifying = true
        scope.launch {
            val accepted = onSubmit(passphrase)
            isVerifying = false
            if (!accepted) {
                passphrase = ""
                attempts += 1
                Haptics.notify(Haptics.Outcome.ERROR)
                focus.requestFocus()
            }
        }
    }

    // A rejected key shakes the field.
    LaunchedEffect(attempts) {
        if (attempts == 0) return@LaunchedEffect
        for (offset in listOf(-12f, 10f, -7f, 4f, 0f)) {
            shake.animateTo(offset, tween(50, easing = LinearEasing))
        }
    }

    CrateSheet(onDismiss = onCancel, background = theme.surface, dismissable = !isVerifying) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        Column(Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(L("SECURE CHANNEL // %s", archive.cipher ?: L("ENCRYPTED")), Modifier.weight(1f))
                LED(isOn = true, size = 7.dp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(52.dp).background(theme.accent, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Icon(CrateIcons.LockFilled, contentDescription = null, modifier = Modifier.size(26.dp), tint = theme.onAccent)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(L("ENCRYPTED ARCHIVE"), style = CrateType.header())
                    Text(
                        archive.fileName,
                        style = CrateType.mono(TextSize.FOOTNOTE),
                        color = theme.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis
                    )
                    Text(
                        reason,
                        style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                        color = theme.accent,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(L("PASSPHRASE"))
                val well = RoundedCornerShape(6.dp)
                Box(
                    Modifier
                        .offset { IntOffset((shake.value * density).roundToInt(), 0) }
                        .fillMaxWidth()
                        .background(theme.background, well)
                        .border(1.5.dp, if (attempts > 0) theme.accent else theme.border, well)
                        .padding(12.dp)
                ) {
                    CrateTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        placeholder = "••••••••",
                        style = CrateType.mono(TextSize.BODY, FontWeight.SemiBold),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        secure = true,
                        onSubmit = ::submit
                    )
                }
                Text(
                    text = when {
                        isVerifying -> L("DERIVING KEY · PBKDF2-HMAC-SHA256…")
                        attempts > 0 -> "[ERR] " + L("KEY REJECTED · ATTEMPT %s", Fmt.index(attempts))
                        else -> L("KEY IS VERIFIED ON-DEVICE · NEVER TRANSMITTED")
                    },
                    style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                    color = if (attempts > 0) theme.accent else theme.secondaryText
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                MechanicalButton(L("CANCEL"), onClick = onCancel, size = KeySize.LARGE, enabled = !isVerifying)
                MechanicalButton(
                    onClick = ::submit,
                    modifier = Modifier.weight(1f),
                    variant = KeyVariant.PRIMARY,
                    size = KeySize.LARGE,
                    enabled = passphrase.isNotEmpty() && !isVerifying
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = theme.onAccent, strokeWidth = 2.dp)
                    } else {
                        Icon(CrateIcons.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (isVerifying) L("VERIFYING") else L("UNLOCK"), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
