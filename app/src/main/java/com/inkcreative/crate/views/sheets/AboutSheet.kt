//
//  AboutSheet.kt
//  crate
//
//  What CRATE is, and the open-source libraries it is built on.
//

package com.inkcreative.crate.views.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkcreative.crate.app.AppSettings
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CrateCard
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.designsystem.components.Tag
import com.inkcreative.crate.engine.libarchive.LibArchiveComponents
import com.inkcreative.crate.engine.plzma.PLzmaComponents
import com.inkcreative.crate.engine.unrar.UnrarComponents
import com.inkcreative.crate.utilities.L

private class Component(val name: String, val version: String, val license: String, val role: String, val resource: String)

@Composable
fun AboutSheet(onDismiss: () -> Unit) {
    val theme = LocalCrateTheme.current
    val context = LocalContext.current

    val components = remember {
        listOfNotNull(
            Component("libarchive", LibArchiveComponents.version, "BSD 2-CLAUSE", "ZIP · TAR · GZ · XZ · BZ2", "License-libarchive"),
            Component("PLzmaSDK", PLzmaComponents.version, L("MIT · LZMA SDK PUBLIC DOMAIN"), "7Z", "License-PLzmaSDK"),
            Component("UnRAR", UnrarComponents.version, L("UNRAR LICENSE"), L("RAR · READ/EXTRACT ONLY"), "License-UnRAR"),
            // Built alongside libarchive here; on iOS the system's libarchive brings its own.
            LibArchiveComponents.linked("liblzma")?.let { Component("XZ Utils", "LIBLZMA $it", "0BSD", "XZ · LZMA", "License-xz") },
            LibArchiveComponents.linked("bz2lib")?.let { Component("bzip2", "BZIP2 $it", "BZIP2 LICENSE", "BZ2", "License-bzip2") },
            LibArchiveComponents.linked("mbedtls")?.let { Component("Mbed TLS", "MBED TLS $it", "APACHE 2.0", "ZIP AES-256", "License-MbedTLS") },
            Component("JetBrains Mono", "2.304", "SIL OFL 1.1", L("TYPEFACE"), "License-JetBrainsMono"),
            // Stands in for SF Symbols, which only Apple platforms may use.
            Component("Material Symbols", "ROUNDED", "APACHE 2.0", L("ICONS"), "License-MaterialSymbols")
        )
    }
    val appVersion = remember {
        val name = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: Exception) {
            null
        }
        L("VERSION %s", name ?: "—")
    }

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
private fun ComponentCard(component: Component) {
    val theme = LocalCrateTheme.current
    val context = LocalContext.current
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
                val text = remember(component.resource) {
                    try {
                        context.assets.open("licenses/${component.resource}.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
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
