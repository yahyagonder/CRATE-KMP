//
//  main.kt
//  crate
//
//  Desktop (JVM: macOS, Windows, Linux) entry point.
//

package com.inkcreative.crate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.inkcreative.crate.app.AppSettings
import com.inkcreative.crate.app.ContentView
import com.inkcreative.crate.designsystem.CrateTheme
import com.inkcreative.crate.designsystem.ThemeTransition
import com.inkcreative.crate.designsystem.components.LocalTextFieldFocusObserver
import com.inkcreative.crate.designsystem.rememberCrateMonoFont
import com.inkcreative.crate.generated.resources.Res
import com.inkcreative.crate.generated.resources.crate_icon
import com.inkcreative.crate.platform.PlatformDocuments
import com.inkcreative.crate.platform.PlatformFile
import com.inkcreative.crate.viewmodels.CrateMode
import com.inkcreative.crate.viewmodels.CrateViewModel
import com.inkcreative.crate.viewmodels.ImportPurpose
import org.jetbrains.compose.resources.painterResource
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.awt.dnd.DropTargetListener
import java.io.File
import javax.swing.UIManager
import kotlin.concurrent.thread

fun main() {
    val isMacOS = isMacOSHost
    if (isMacOS) {
        System.setProperty("apple.awt.application.name", "CRATE")
        System.setProperty("apple.awt.application.appearance", "system")
    }
    try {
        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
    } catch (_: Throwable) {
    }
    thread(name = "crate-desktop-cache-purge", isDaemon = true) {
        PlatformDocuments.purgeCaches()
    }

    application {
        val windowState = rememberWindowState(width = 1120.dp, height = 740.dp)
        val viewModelStore = remember { ViewModelStore() }
        val model = remember(viewModelStore) {
            ViewModelProvider.create(viewModelStore)[CrateViewModel::class]
        }
        var isExternalDropTargeted by remember { mutableStateOf(false) }
        var focusedTextFieldCount by remember { mutableIntStateOf(0) }
        var searchFocusTrigger by remember { mutableIntStateOf(0) }
        val searchFocusRequester = remember { FocusRequester() }

        DisposableEffect(viewModelStore) {
            onDispose { viewModelStore.clear() }
        }

        fun closeApp() {
            PlatformDocuments.purgeCaches()
            exitApplication()
        }

        fun dismissTopModal(): Boolean {
            if (model.inspect.peekRequest != null) {
                model.inspect.dismissPeek()
                return true
            }
            if (model.inspect.passwordPrompt != null) {
                if (!model.inspect.isVerifyingPassword) {
                    model.inspect.cancelPasswordPrompt()
                }
                return true
            }
            if (model.isAboutPresented) {
                model.isAboutPresented = false
                return true
            }
            return false
        }

        Window(
            onCloseRequest = ::closeApp,
            title = "CRATE // ARCHIVE INSPECTOR",
            state = windowState,
            undecorated = !isMacOS,
            icon = painterResource(Res.drawable.crate_icon),
            onPreviewKeyEvent = { event ->
                if (event.type != KeyEventType.KeyDown) return@Window false
                if (event.key == Key.Escape) {
                    return@Window dismissTopModal()
                }

                val hasOpenModal =
                    model.inspect.peekRequest != null ||
                        model.inspect.passwordPrompt != null ||
                        model.isAboutPresented
                if (!AppSettings.hasSeenIntro || hasOpenModal) return@Window false

                val primaryMod = if (isMacOS) {
                    event.isMetaPressed && !event.isCtrlPressed && !event.isAltPressed
                } else {
                    event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed
                }
                if (!primaryMod) return@Window false

                when (event.key) {
                    Key.O -> {
                        val purpose = if (model.mode == CrateMode.INSPECT) {
                            ImportPurpose.ARCHIVE
                        } else {
                            ImportPurpose.STAGE
                        }
                        model.presentImporter(purpose)
                        true
                    }
                    Key.F -> {
                        if (model.inspect.archive != null) {
                            model.mode = CrateMode.INSPECT
                            searchFocusTrigger += 1
                            true
                        } else {
                            false
                        }
                    }
                    Key.One -> {
                        model.mode = CrateMode.INSPECT
                        true
                    }
                    Key.Two -> {
                        model.mode = CrateMode.PACK
                        true
                    }
                    Key.A -> {
                        if (focusedTextFieldCount == 0 && model.mode == CrateMode.INSPECT && model.inspect.visibleEntries.isNotEmpty()) {
                            model.inspect.toggleAllVisible()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
        ) {
            val isSilentStage = AppSettings.isSilentStage
            val theme = ThemeTransition.animate(if (isSilentStage) CrateTheme.Dark else CrateTheme.Light)
            val monoFont = rememberCrateMonoFont()

            if (isMacOS) {
                LaunchedEffect(window) {
                    window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                }
            }

            // Sync AWT window background with the active CRATE theme so resizes never flash white.
            LaunchedEffect(window, isSilentStage) {
                val bg = awtThemeBackground(isSilentStage)
                window.background = bg
                window.rootPane.background = bg
                window.contentPane?.background = bg
            }

            DisposableEffect(window, model) {
                window.minimumSize = Dimension(880, 620)

                val listener = object : DropTargetListener {
                    private fun accepts(dtde: DropTargetDragEvent): Boolean =
                        dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)

                    override fun dragEnter(dtde: DropTargetDragEvent) {
                        if (accepts(dtde)) {
                            dtde.acceptDrag(DnDConstants.ACTION_COPY)
                            isExternalDropTargeted = true
                        } else {
                            dtde.rejectDrag()
                        }
                    }

                    override fun dragOver(dtde: DropTargetDragEvent) {
                        if (accepts(dtde)) {
                            dtde.acceptDrag(DnDConstants.ACTION_COPY)
                        } else {
                            dtde.rejectDrag()
                        }
                    }

                    override fun dropActionChanged(dtde: DropTargetDragEvent) = Unit

                    override fun dragExit(dte: DropTargetEvent) {
                        isExternalDropTargeted = false
                    }

                    override fun drop(dtde: DropTargetDropEvent) {
                        isExternalDropTargeted = false
                        if (!dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                            dtde.rejectDrop()
                            return
                        }
                        dtde.acceptDrop(DnDConstants.ACTION_COPY)
                        val dropped = try {
                            @Suppress("UNCHECKED_CAST")
                            (dtde.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>).orEmpty()
                        } catch (_: Throwable) {
                            emptyList()
                        }
                        dtde.dropComplete(dropped.isNotEmpty())
                        if (dropped.isEmpty()) return

                        val platformFiles = dropped.map(::PlatformFile)
                        when (model.mode) {
                            CrateMode.INSPECT -> {
                                val filesOnly = dropped.filter { it.isFile }.map(::PlatformFile)
                                if (filesOnly.isNotEmpty()) {
                                    model.openArchives(filesOnly)
                                } else {
                                    model.mode = CrateMode.PACK
                                    model.pack.addPicked(platformFiles)
                                }
                            }
                            CrateMode.PACK -> model.pack.addPicked(platformFiles)
                        }
                    }
                }
                val previous = window.dropTarget
                window.dropTarget = DropTarget(window, DnDConstants.ACTION_COPY, listener, true)
                onDispose {
                    window.dropTarget = previous
                }
            }

            val isMaximized = windowState.placement == WindowPlacement.Maximized
            val frameBorderModifier = if (!isMacOS && !isMaximized) {
                Modifier.border(1.dp, theme.border)
            } else {
                Modifier
            }

            fun toggleMaximize() {
                windowState.placement = if (isMaximized) WindowPlacement.Floating else WindowPlacement.Maximized
            }

            CompositionLocalProvider(
                LocalTextFieldFocusObserver provides { focused ->
                    focusedTextFieldCount = if (focused) {
                        focusedTextFieldCount + 1
                    } else {
                        maxOf(0, focusedTextFieldCount - 1)
                    }
                }
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(theme.background)
                        .then(frameBorderModifier)
                ) {
                    ContentView(
                        model = model,
                        isExternalDropTargeted = isExternalDropTargeted,
                        topChromeBar = {
                            DesktopTitleBar(
                                isMacOS = isMacOS,
                                isMaximized = isMaximized,
                                theme = theme,
                                monoFont = monoFont,
                                onToggleMaximize = ::toggleMaximize,
                                onMinimize = { windowState.isMinimized = true },
                                onClose = ::closeApp
                            )
                        },
                        introTopInset = 32.dp,
                        searchFocusRequester = searchFocusRequester,
                        searchFocusTrigger = searchFocusTrigger
                    )
                    if (!isMacOS && !isMaximized) {
                        UndecoratedResizeHandles()
                    }
                }
            }
        }
    }
}
