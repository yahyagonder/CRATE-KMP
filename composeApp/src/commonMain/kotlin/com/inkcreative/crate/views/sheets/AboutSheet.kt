//
//  AboutSheet.kt
//  crate
//
//  What CRATE is, and the open-source libraries it is built on.
//

package com.inkcreative.crate.views.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkcreative.crate.app.AppSettings
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CrateCard
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.LED
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.designsystem.components.Tag
import com.inkcreative.crate.generated.resources.Res
import com.inkcreative.crate.platform.AboutComponent
import com.inkcreative.crate.platform.PlatformInfo
import com.inkcreative.crate.utilities.L

@Composable
fun AboutSheet(onDismiss: () -> Unit) {
    val theme = LocalCrateTheme.current
    val activeLang = AppSettings.activeLanguage
    val components = remember(activeLang) { PlatformInfo.aboutComponents() }
    val appVersion = remember(activeLang) { L("VERSION %s", PlatformInfo.appVersion()) }

    CrateSheet(onDismiss) {
        // CLOSE stays pinned above the scrolling content; the sheet needs no title of its own.
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp)) {
            Spacer(Modifier.weight(1f))
            MechanicalButton(L("CLOSE"), onClick = onDismiss, size = KeySize.COMPACT)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("CRATE", style = CrateType.mono(30, CrateType.Heavy), letterSpacing = 4.sp)
                Text(
                    L("ARCHIVE INSPECTOR & PACKER · %s", appVersion),
                    style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                    color = theme.secondaryText
                )
                Text(
                    L("ZERO TELEMETRY · NO ACCOUNTS · NO NETWORK. EVERY ARCHIVE IS READ, DECODED AND WRITTEN ON THIS DEVICE."),
                    modifier = Modifier.padding(top = 4.dp),
                    style = CrateType.mono(TextSize.CAPTION, FontWeight.SemiBold)
                )
                MechanicalButton(
                    L("REPLAY INTRO"),
                    onClick = {
                        onDismiss()
                        AppSettings.hasSeenIntro = false
                    },
                    modifier = Modifier.padding(top = 8.dp),
                    size = KeySize.COMPACT
                )
            }

            LanguageSelectorCard(activeLang)

            SectionLabel(L("OPEN SOURCE // LICENSES"))
            for (component in components) {
                ComponentCard(component)
            }
            Text(
                L("RAR ARCHIVES ARE READ AND EXTRACTED WITH RARLAB'S UNRAR. THE UNRAR LICENSE FORBIDS RE-CREATING THE RAR COMPRESSOR, SO CRATE NEVER WRITES .RAR FILES."),
                style = CrateType.mono(TextSize.CAPTION2),
                color = theme.secondaryText
            )
            // Same style as the subtitle under the wordmark.
            Text(
                L("CREATED BY YAHYA GÖNDER"),
                modifier = Modifier.padding(top = 4.dp),
                style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                color = theme.secondaryText
            )
        }
    }
}

@Composable
private fun LanguageSelectorCard(activeLang: String) {
    val theme = LocalCrateTheme.current
    val pillShape = RoundedCornerShape(8.dp)
    val languages = listOf(
        "en" to "ENGLISH",
        "tr" to "TÜRKÇE",
        "es" to "ESPAÑOL",
    )
    CrateCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel(L("LANGUAGE"))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((code, nativeName) in languages) {
                    val isOn = activeLang == code
                    Row(
                        Modifier
                            .weight(1f)
                            .semantics(mergeDescendants = true) {
                                role = Role.RadioButton
                                selected = isOn
                            }
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (!isOn) {
                                    Haptics.impact(Haptics.Impact.RIGID)
                                    AppSettings.languageOverride = code
                                }
                            }
                            .background(if (isOn) theme.raised else theme.background, pillShape)
                            .border(if (isOn) 1.5.dp else 1.dp, if (isOn) theme.accent else theme.border, pillShape)
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LED(isOn = isOn)
                        Column {
                            Text(
                                code.uppercase(),
                                style = CrateType.mono(TextSize.CAPTION, CrateType.Heavy),
                                color = if (isOn) theme.primaryText else theme.secondaryText,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                nativeName,
                                style = CrateType.mono(TextSize.CAPTION2),
                                color = theme.secondaryText,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComponentCard(component: AboutComponent) {
    val theme = LocalCrateTheme.current
    var expanded by rememberSaveable(component.name) { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "disclosure")

    CrateCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(component.name, modifier = Modifier.weight(1f), style = CrateType.header(TextSize.HEADLINE))
                Tag(component.license)
            }
            Text(
                "${component.version} · ${component.role}",
                style = CrateType.mono(TextSize.CAPTION2, FontWeight.Bold),
                color = theme.secondaryText
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    L("FULL LICENSE TEXT"),
                    modifier = Modifier.weight(1f),
                    style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold),
                    color = theme.accent
                )
                Icon(CrateIcons.Disclosure, contentDescription = null, modifier = Modifier.size(18.dp).rotate(chevron), tint = theme.accent)
            }
            AnimatedVisibility(expanded) {
                var text by remember(component.resource) { mutableStateOf("") }
                LaunchedEffect(component.resource) {
                    text = try {
                        Res.readBytes("files/licenses/${component.resource}.txt").decodeToString()
                    } catch (_: Exception) {
                        L("LICENSE TEXT MISSING FROM THIS BUILD")
                    }
                }
                SelectionContainer {
                    Text(
                        text,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        style = CrateType.mono(TextSize.CAPTION2),
                        color = theme.primaryText
                    )
                }
            }
        }
    }
}
