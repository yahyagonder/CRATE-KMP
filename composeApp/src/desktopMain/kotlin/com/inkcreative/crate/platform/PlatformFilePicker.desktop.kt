//
//  PlatformFilePicker.desktop.kt
//  crate
//

package com.inkcreative.crate.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.viewmodels.ImportPurpose
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

private val pickerOpen = AtomicBoolean(false)

@Composable
actual fun PlatformFilePickerEffect(
    request: ImportPurpose?,
    scope: CoroutineScope,
    onPresented: () -> Unit,
    onResult: (List<PlatformFile>) -> Unit,
    onError: (Throwable) -> Unit,
) {
    val currentOnResult by rememberUpdatedState(onResult)
    val currentOnError by rememberUpdatedState(onError)

    LaunchedEffect(request) {
        val purpose = request ?: return@LaunchedEffect
        onPresented()
        if (!pickerOpen.compareAndSet(false, true)) return@LaunchedEffect
        val title = when (purpose) {
            ImportPurpose.ARCHIVE -> L("IMPORT FILE")
            ImportPurpose.STAGE -> L("ADD FILES")
            ImportPurpose.STAGE_FOLDER -> L("ADD FOLDER")
            ImportPurpose.EXTRACT_DESTINATION, ImportPurpose.SEAL_DESTINATION -> "CRATE"
        }
        // Launch on the ViewModel's long-lived scope so clearing `importRequest` in `onPresented()`
        // never cancels the suspended native dialog await with LeftCompositionCancellationException.
        scope.launch {
            try {
                val picked = showDesktopPicker(purpose, title)
                currentOnResult(picked)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                currentOnError(error)
            } finally {
                pickerOpen.set(false)
            }
        }
    }
}

private suspend fun showDesktopPicker(purpose: ImportPurpose, title: String): List<PlatformFile> {
    val result = CompletableDeferred<List<PlatformFile>>()
    val isMac = System.getProperty("os.name").orEmpty().contains("mac", ignoreCase = true)

    SwingUtilities.invokeLater {
        try {
            val owner = Frame.getFrames().firstOrNull { it.isVisible }
            val files: List<File> = when (purpose) {
                ImportPurpose.ARCHIVE -> {
                    val dialog = FileDialog(owner, title, FileDialog.LOAD)
                    try {
                        dialog.isMultipleMode = false
                        dialog.isVisible = true
                        dialog.files.toList()
                    } finally {
                        dialog.dispose()
                    }
                }
                ImportPurpose.STAGE -> {
                    val dialog = FileDialog(owner, title, FileDialog.LOAD)
                    try {
                        dialog.isMultipleMode = true
                        dialog.isVisible = true
                        dialog.files.toList()
                    } finally {
                        dialog.dispose()
                    }
                }
                ImportPurpose.STAGE_FOLDER,
                ImportPurpose.EXTRACT_DESTINATION,
                ImportPurpose.SEAL_DESTINATION -> {
                    if (isMac) {
                        val previous = System.getProperty("apple.awt.fileDialogForDirectories")
                        System.setProperty("apple.awt.fileDialogForDirectories", "true")
                        try {
                            val dialog = FileDialog(owner, title, FileDialog.LOAD)
                            try {
                                dialog.isMultipleMode = purpose == ImportPurpose.STAGE_FOLDER
                                dialog.isVisible = true
                                dialog.files.filter { it.isDirectory }
                            } finally {
                                dialog.dispose()
                            }
                        } finally {
                            if (previous != null) {
                                System.setProperty("apple.awt.fileDialogForDirectories", previous)
                            } else {
                                System.clearProperty("apple.awt.fileDialogForDirectories")
                            }
                        }
                    } else {
                        val chooser = JFileChooser().apply {
                            dialogTitle = title
                            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                            isMultiSelectionEnabled = purpose == ImportPurpose.STAGE_FOLDER
                        }
                        if (chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION) {
                            if (chooser.isMultiSelectionEnabled) chooser.selectedFiles.toList()
                            else listOfNotNull(chooser.selectedFile)
                        } else {
                            emptyList()
                        }
                    }
                }
            }
            result.complete(files.map(::PlatformFile))
        } catch (error: Throwable) {
            result.completeExceptionally(error)
        }
    }
    return result.await()
}
