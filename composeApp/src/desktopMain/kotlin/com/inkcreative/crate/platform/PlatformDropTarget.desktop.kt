//
//  PlatformDropTarget.desktop.kt
//  crate
//

package com.inkcreative.crate.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import java.awt.datatransfer.DataFlavor
import java.io.File

/// Desktop window-level drag-and-drop already forwards dropped files to the active
/// mode (`Inspect` or `Pack`); this Compose-level drop target also highlights the
/// staging card directly when files are dragged over it.
val LocalDesktopWindowDragActive = compositionLocalOf { false }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun Modifier.platformFileDropTarget(
    onDropStateChange: (Boolean) -> Unit,
    onFilesDropped: (List<PlatformFile>) -> Unit,
): Modifier {
    val target = androidx.compose.runtime.remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                onDropStateChange(true)
            }

            override fun onExited(event: DragAndDropEvent) {
                onDropStateChange(false)
            }

            override fun onEnded(event: DragAndDropEvent) {
                onDropStateChange(false)
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                onDropStateChange(false)
                val transferable = event.awtTransferable
                if (!transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return false
                @Suppress("UNCHECKED_CAST")
                val files = (transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>).orEmpty()
                if (files.isEmpty()) return false
                onFilesDropped(files.map(::PlatformFile))
                return true
            }
        }
    }
    return dragAndDropTarget(
        shouldStartDragAndDrop = { event ->
            event.awtTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)
        },
        target = target
    )
}
