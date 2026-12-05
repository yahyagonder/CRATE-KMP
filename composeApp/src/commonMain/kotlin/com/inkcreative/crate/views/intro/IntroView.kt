//
//  IntroView.kt
//  crate
//
//  First-launch walkthrough: one page per mode.
//

package com.inkcreative.crate.views.intro

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkcreative.crate.designsystem.CrateIcons
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateType
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.TextSize
import com.inkcreative.crate.designsystem.components.CrateCard
import com.inkcreative.crate.designsystem.components.KeySize
import com.inkcreative.crate.designsystem.components.KeyVariant
import com.inkcreative.crate.designsystem.components.LED
import com.inkcreative.crate.designsystem.components.MechanicalButton
import com.inkcreative.crate.designsystem.components.SectionLabel
import com.inkcreative.crate.designsystem.components.ShrinkingText
import com.inkcreative.crate.utilities.L
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// MARK: - Content

private class IntroFeature(val symbol: ImageVector, val title: String, val detail: String)

private class IntroPage(
    val label: String,
    val symbol: ImageVector,
    val formats: String,
    val title: String,
    val summary: String,
    val features: List<IntroFeature>,
)

@Composable
private fun introPages(): List<IntroPage> = listOf(
    IntroPage(
        label = L("INSPECT & EXTRACT"),
        symbol = CrateIcons.Box,
        formats = "ZIP · 7Z · RAR · TAR · GZ · XZ · BZ2",
        title = L("LOOK INSIDE BEFORE YOU UNPACK"),
        summary = L("OPEN AN ARCHIVE TO SEE EVERY FILE, ITS REAL SIZE AND HOW IT WAS COMPRESSED."),
        features = listOf(
            IntroFeature(CrateIcons.Eye, L("PEEK"), L("PREVIEW TEXT AND IMAGES WITHOUT EXTRACTING ANYTHING.")),
            IntroFeature(CrateIcons.Lock, L("LOCKED ARCHIVES"), L("UNLOCK PASSWORD-PROTECTED ZIP, 7Z AND RAR FILES.")),
            IntroFeature(CrateIcons.Extract, L("EXTRACT"), L("EVERYTHING, OR JUST THE FILES YOU SELECT, INTO A FOLDER YOU CHOOSE."))
        )
    ),
    IntroPage(
        label = L("PACK & SEAL"),
        symbol = CrateIcons.ArchiveBox,
        formats = ".ZIP · .7Z · .TAR.GZ",
        title = L("PACK CLEAN, PRIVATE ARCHIVES"),
        summary = L("STAGE FILES AND FOLDERS, PICK A FORMAT AND LEVEL, THEN SEAL."),
        features = listOf(
            IntroFeature(CrateIcons.Trash, L("STRIP MACOS JUNK"), L(".DS_STORE AND __MACOSX NEVER MAKE IT INTO THE ARCHIVE.")),
            IntroFeature(CrateIcons.History, L("SCRUB METADATA"), L("RESET TIMESTAMPS AND OWNERS SO NOTHING LEAKS ABOUT YOUR MACHINE.")),
            IntroFeature(CrateIcons.Shield, "AES-256", L("SEAL THE CONTENTS WITH A PASSWORD."))
        )
    )
)

// MARK: - Intro

@Composable
fun IntroView(onFinish: () -> Unit, topInset: Dp = 0.dp) {
    val theme = LocalCrateTheme.current
    val pages = introPages()
    var page by rememberSaveable { mutableIntStateOf(0) }
    var isForward by remember { mutableStateOf(true) }
    val isLast = page == pages.lastIndex

    fun go(target: Int) {
        Haptics.impact(Haptics.Impact.RIGID)
        isForward = target > page
        page = target
    }

    fun finish() {
        Haptics.impact(Haptics.Impact.HEAVY)
        onFinish()
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(theme.background)
            // The intro covers the app; touches must not reach the screen underneath.
            .pointerInput(Unit) { detectTapGestures { } }
            .pointerInput(page) {
                var travelled = 0f
                detectHorizontalDragGestures(
                    onDragStart = { travelled = 0f },
                    onDragEnd = {
                        if (travelled < -60.dp.toPx() && page < pages.lastIndex) go(page + 1)
                        if (travelled > 60.dp.toPx() && page > 0) go(page - 1)
                    }
                ) { _, amount -> travelled += amount }
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        val margin = if (maxWidth >= 600.dp) 40.dp else CrateMetrics.gutter
        Column(Modifier.widthIn(max = 1240.dp).fillMaxSize()) {
            // Top bar.
            Row(Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 12.dp + topInset), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LED(isOn = true, size = 7.dp)
                    Text("CRATE", style = CrateType.mono(18, CrateType.Heavy), letterSpacing = 3.sp)
                }
                MechanicalButton(L("SKIP"), onClick = ::finish, modifier = Modifier.alpha(if (isLast) 0f else 1f), size = KeySize.COMPACT, enabled = !isLast)
            }

            AnimatedContent(
                targetState = page,
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                transitionSpec = {
                    val direction = if (isForward) 1 else -1
                    (slideInHorizontally(tween(350)) { it * direction } + fadeIn(tween(350))) togetherWith
                        (slideOutHorizontally(tween(350)) { -it * direction } + fadeOut(tween(350)))
                },
                label = "introPage"
            ) { index ->
                IntroPageView(pages[index], margin)
            }

            // Controls.
            val pageLabel = L("Page %d of %d", page + 1, pages.size)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = pageLabel },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (index in pages.indices) {
                        Box(
                            Modifier
                                .size(width = if (index == page) 22.dp else 8.dp, height = 6.dp)
                                .background(if (index == page) theme.accent else theme.border, CircleShape)
                        )
                    }
                }
                if (page > 0) {
                    MechanicalButton(L("BACK"), onClick = { go(page - 1) }, size = KeySize.LARGE)
                }
                MechanicalButton(onClick = { if (isLast) finish() else go(page + 1) }, variant = KeyVariant.PRIMARY, size = KeySize.LARGE) {
                    Text(if (isLast) L("START") else L("NEXT"), maxLines = 1, softWrap = false)
                    Spacer(Modifier.size(8.dp))
                    Icon(if (isLast) CrateIcons.Power else CrateIcons.ArrowRight, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

// MARK: - Page

@Composable
private fun IntroPageView(page: IntroPage, margin: Dp) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = margin)) {
        val isWide = maxWidth >= 640.dp && maxWidth > maxHeight * 1.15f
        // Display type only where there is height to spare (tablets), not on a landscape phone.
        val isLarge = maxWidth >= 600.dp && maxHeight >= 560.dp
        val viewport = maxHeight
        if (isWide) {
            Row(Modifier.fillMaxSize().padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                IntroHero(page, Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.widthIn(max = 460.dp).weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    IntroCopy(page, isLarge)
                }
            }
        } else {
            // The hero grows into whatever height the copy leaves, so the page always fills
            // the screen; on short screens it keeps a minimum and the page scrolls instead.
            var copyHeight by remember { mutableFloatStateOf(0f) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 20.dp)) {
                val spacing = 28.dp
                val free = viewport - 40.dp - spacing - with(LocalDensity.current) { copyHeight.toDp() }
                IntroHero(page, Modifier.fillMaxWidth().height(maxOf(free, 230.dp)))
                Spacer(Modifier.height(spacing))
                Box(Modifier.onSizeChanged { copyHeight = it.height.toFloat() }) {
                    IntroCopy(page, isLarge)
                }
            }
        }
    }
}

@Composable
private fun IntroHero(page: IntroPage, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    CrateCard(modifier.semantics(mergeDescendants = true) {}, padding = 20.dp) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(page.label, Modifier.weight(1f))
                LED(isOn = true)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val plate = (min(maxWidth.value, maxHeight.value) * 0.62f).coerceIn(84f, 240f).dp
                DotGrid(clearRadius = plate * 0.45f, Modifier.fillMaxSize())
                Box(
                    Modifier.size(plate).background(theme.raised, CircleShape).border(1.dp, theme.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(page.symbol, contentDescription = null, modifier = Modifier.size(plate * 0.42f), tint = theme.accent)
                }
            }
            ShrinkingText(page.formats, style = CrateType.mono(TextSize.CAPTION, FontWeight.Bold), color = theme.secondaryText)
        }
    }
}

/// A dot lattice that fades out towards the card's edges.
@Composable
private fun DotGrid(clearRadius: Dp, modifier: Modifier = Modifier) {
    val theme = LocalCrateTheme.current
    Canvas(modifier) {
        val step = 14.dp.toPx()
        val radius = 1.6.dp.toPx()
        val center = Offset(size.width / 2, size.height / 2)
        val start = clearRadius.toPx()
        val end = max(size.width, size.height) * 0.62f
        // Centre the lattice so the margins match on both sides.
        var y = size.height % step / 2 + step / 2
        while (y < size.height) {
            var x = size.width % step / 2 + step / 2
            while (x < size.width) {
                val distance = hypot(x - center.x, y - center.y)
                val fade = if (end > start) 1f - ((distance - start) / (end - start)).coerceIn(0f, 1f) else 1f
                if (fade > 0.01f) drawCircle(theme.secondaryText.copy(alpha = 0.3f * fade), radius, Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

@Composable
private fun IntroCopy(page: IntroPage, isLarge: Boolean) {
    val theme = LocalCrateTheme.current
    Column(Modifier.widthIn(max = if (isLarge) 680.dp else Dp.Unspecified).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (isLarge) 26.dp else 22.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(page.title, style = CrateType.header(if (isLarge) TextSize.LARGE_TITLE else TextSize.TITLE2))
            Text(
                page.summary,
                style = CrateType.mono(if (isLarge) TextSize.CALLOUT else TextSize.CAPTION, FontWeight.SemiBold),
                color = theme.secondaryText
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            for (feature in page.features) {
                FeatureRow(feature, isLarge)
            }
        }
    }
}

@Composable
private fun FeatureRow(feature: IntroFeature, isLarge: Boolean) {
    val theme = LocalCrateTheme.current
    val key = RoundedCornerShape(CrateMetrics.keyRadius)
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier.size(if (isLarge) 48.dp else 38.dp).background(theme.raised, key).border(1.dp, theme.border, key),
            contentAlignment = Alignment.Center
        ) {
            Icon(feature.symbol, contentDescription = null, modifier = Modifier.size(if (isLarge) 22.dp else 18.dp), tint = theme.accent)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(feature.title, style = CrateType.mono(if (isLarge) TextSize.CALLOUT else TextSize.CAPTION, FontWeight.Bold))
            Text(
                feature.detail,
                style = CrateType.mono(if (isLarge) TextSize.FOOTNOTE else TextSize.CAPTION2),
                color = theme.secondaryText
            )
        }
    }
}
