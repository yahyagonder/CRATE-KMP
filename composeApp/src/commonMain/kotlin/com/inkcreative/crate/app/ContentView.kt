//
//  ContentView.kt
//  crate
//
//  Root view: floating frosted header, mode switcher, and the active scroll-under mode.
//

package com.inkcreative.crate.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateTheme
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.designsystem.LocalCrateMonoFont
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.ThemeTransition
import com.inkcreative.crate.designsystem.components.dashedBorder
import com.inkcreative.crate.designsystem.rememberCrateMonoFont
import com.inkcreative.crate.platform.PlatformFilePickerEffect
import com.inkcreative.crate.viewmodels.CrateMode
import com.inkcreative.crate.viewmodels.CrateViewModel
import com.inkcreative.crate.viewmodels.ImportPurpose
import com.inkcreative.crate.views.header.HeaderBar
import com.inkcreative.crate.views.header.ModeSwitcher
import com.inkcreative.crate.views.inspect.InspectView
import com.inkcreative.crate.views.intro.IntroView
import com.inkcreative.crate.views.pack.PackView
import com.inkcreative.crate.views.sheets.AboutSheet
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@Composable
fun ContentView(
    model: CrateViewModel,
    isExternalDropTargeted: Boolean = false,
    topChromeBar: (@Composable () -> Unit)? = null,
    introTopInset: Dp = 0.dp,
    searchFocusRequester: FocusRequester? = null,
    searchFocusTrigger: Int = 0,
) {
    val isSilentStage = AppSettings.isSilentStage
    val theme = ThemeTransition.animate(if (isSilentStage) CrateTheme.Dark else CrateTheme.Light)
    val monoFont = rememberCrateMonoFont()

    PlatformFilePickerEffect(
        request = model.importRequest,
        scope = model.appScope,
        onPresented = model::importerPresented,
        onResult = model::handleImport,
        onError = model::importerUnavailable
    )

    CompositionLocalProvider(
        LocalCrateMonoFont provides monoFont,
        LocalCrateTheme provides theme,
        LocalContentColor provides theme.primaryText
    ) {
        val hazeState = rememberHazeState()
        val density = LocalDensity.current
        val topSafePadding = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        var measuredHeaderHeight by remember { mutableStateOf(0.dp) }

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(theme.background)
        ) {
            val isExpanded = maxWidth >= CrateMetrics.desktopExpandedThreshold
            val fallbackHeaderHeight =
                topSafePadding + (if (topChromeBar != null) 32.dp else 0.dp) + (if (isExpanded) 76.dp else 130.dp)
            val effectiveHeaderHeight = if (measuredHeaderHeight > 0.dp) measuredHeaderHeight else fallbackHeaderHeight

            // Layer 1: Scrollable main workspace passing cleanly underneath the frosted header bar.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(theme.background)
                    .hazeSource(state = hazeState)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            ) {
                when (model.mode) {
                    CrateMode.INSPECT -> InspectView(
                        model = model.inspect,
                        onImport = { model.presentImporter(ImportPurpose.ARCHIVE) },
                        onLoadSample = model::loadSampleArchive,
                        isExpanded = isExpanded,
                        searchFocusRequester = searchFocusRequester,
                        searchFocusTrigger = searchFocusTrigger,
                        topContentPadding = effectiveHeaderHeight
                    )
                    CrateMode.PACK -> PackView(
                        model = model.pack,
                        onAddFiles = { model.presentImporter(ImportPurpose.STAGE) },
                        onAddFolder = { model.presentImporter(ImportPurpose.STAGE_FOLDER) },
                        isExpanded = isExpanded,
                        topContentPadding = effectiveHeaderHeight
                    )
                }
            }

            // Layer 2: Unified frosted-matte header bar (Desktop 32.dp chrome strip + CRATE instrument bar).
            val hazeStyle = HazeStyle(
                backgroundColor = theme.background,
                tint = HazeTint(theme.background.copy(alpha = 0.80f)),
                blurRadius = 18.dp,
                noiseFactor = 0.05f,
                fallbackTint = HazeTint(theme.background.copy(alpha = 0.94f))
            )
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        val heightDp = with(density) { size.height.toDp() }
                        if (heightDp != measuredHeaderHeight) measuredHeaderHeight = heightDp
                    }
                    .hazeEffect(state = hazeState, style = hazeStyle)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            ) {
                topChromeBar?.invoke()
                HeaderBar(
                    isSilentStage = isSilentStage,
                    onToggleTheme = {
                        Haptics.impact(Haptics.Impact.HEAVY)
                        AppSettings.isSilentStage = !isSilentStage
                    },
                    onAbout = { model.isAboutPresented = true },
                    onImport = { model.presentImporter(ImportPurpose.ARCHIVE) },
                    expanded = isExpanded,
                    centerContent = if (isExpanded) {
                        {
                            ModeSwitcher(
                                mode = model.mode,
                                onSelect = { model.mode = it },
                                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()
                            )
                        }
                    } else null
                )
                if (!isExpanded) {
                    ModeSwitcher(
                        mode = model.mode,
                        onSelect = { model.mode = it },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .widthIn(max = CrateMetrics.contentWidth)
                            .fillMaxWidth()
                            .padding(horizontal = CrateMetrics.gutter)
                            .padding(top = 4.dp, bottom = 12.dp)
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(theme.border.copy(alpha = 0.85f))
                )
            }

            if (isExternalDropTargeted) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .dashedBorder(theme.accent, radius = 14.dp, width = 2.dp, dash = 8f, gap = 5f)
                )
            }

            AnimatedVisibility(visible = !AppSettings.hasSeenIntro, enter = fadeIn(tween(350)), exit = fadeOut(tween(350))) {
                Box(Modifier.fillMaxSize()) {
                    IntroView(onFinish = { AppSettings.hasSeenIntro = true }, topInset = introTopInset)
                    if (topChromeBar != null) {
                        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
                            topChromeBar()
                        }
                    }
                }
            }

            if (model.isAboutPresented) {
                AboutSheet(onDismiss = { model.isAboutPresented = false })
            }
        }
    }
}
