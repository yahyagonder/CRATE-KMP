//
//  ContentView.kt
//  crate
//
//  Root view: header, mode switcher and the active mode.
//

package com.inkcreative.crate.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.inkcreative.crate.designsystem.CrateMetrics
import com.inkcreative.crate.designsystem.CrateTheme
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.designsystem.LocalCrateTheme
import com.inkcreative.crate.designsystem.ThemeTransition
import com.inkcreative.crate.designsystem.components.Hairline
import com.inkcreative.crate.viewmodels.CrateMode
import com.inkcreative.crate.viewmodels.CrateViewModel
import com.inkcreative.crate.viewmodels.ImportPurpose
import com.inkcreative.crate.views.header.HeaderBar
import com.inkcreative.crate.views.header.ModeSwitcher
import com.inkcreative.crate.views.inspect.InspectView
import com.inkcreative.crate.views.intro.IntroView
import com.inkcreative.crate.views.pack.PackView
import com.inkcreative.crate.views.sheets.AboutSheet

@Composable
fun ContentView(model: CrateViewModel) {
    val isSilentStage = AppSettings.isSilentStage
    val theme = ThemeTransition.animate(if (isSilentStage) CrateTheme.Dark else CrateTheme.Light)

    // Android's document pickers, standing in for SwiftUI's fileImporter: one each
    // for a single archive, several files to stage, and a folder.
    val archivePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        model.handleImport(listOfNotNull(uri))
    }
    val filesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        model.handleImport(uris)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        model.handleImport(listOfNotNull(uri))
    }
    LaunchedEffect(model.importRequest) {
        val purpose = model.importRequest ?: return@LaunchedEffect
        try {
            when (purpose) {
                ImportPurpose.ARCHIVE -> archivePicker.launch(arrayOf("*/*"))
                ImportPurpose.STAGE -> filesPicker.launch(arrayOf("*/*"))
                ImportPurpose.STAGE_FOLDER, ImportPurpose.EXTRACT_DESTINATION, ImportPurpose.SEAL_DESTINATION -> folderPicker.launch(null)
            }
            model.importerPresented()
        } catch (error: Exception) {
            model.importerUnavailable(error)
        }
    }

    CompositionLocalProvider(LocalCrateTheme provides theme, LocalContentColor provides theme.primaryText) {
        Box(Modifier.fillMaxSize().background(theme.background)) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                // Header and mode switcher, shared by both screens.
                HeaderBar(
                    isSilentStage = isSilentStage,
                    onToggleTheme = {
                        Haptics.impact(Haptics.Impact.HEAVY)
                        AppSettings.isSilentStage = !isSilentStage
                    },
                    onAbout = { model.isAboutPresented = true },
                    onImport = { model.presentImporter(ImportPurpose.ARCHIVE) }
                )
                ModeSwitcher(
                    mode = model.mode,
                    onSelect = { model.mode = it },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = CrateMetrics.contentWidth)
                        .fillMaxWidth()
                        .padding(horizontal = CrateMetrics.gutter)
                        .padding(top = 8.dp, bottom = 12.dp)
                )
                Hairline()
                Box(Modifier.weight(1f)) {
                    when (model.mode) {
                        CrateMode.INSPECT -> InspectView(model.inspect, onImport = { model.presentImporter(ImportPurpose.ARCHIVE) })
                        CrateMode.PACK -> PackView(
                            model.pack,
                            onAddFiles = { model.presentImporter(ImportPurpose.STAGE) },
                            onAddFolder = { model.presentImporter(ImportPurpose.STAGE_FOLDER) }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !AppSettings.hasSeenIntro, enter = fadeIn(tween(350)), exit = fadeOut(tween(350))) {
                IntroView(onFinish = { AppSettings.hasSeenIntro = true })
            }

            if (model.isAboutPresented) {
                AboutSheet(onDismiss = { model.isAboutPresented = false })
            }
        }
    }
}
