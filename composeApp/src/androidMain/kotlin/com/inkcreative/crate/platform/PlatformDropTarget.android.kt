//
//  PlatformDropTarget.android.kt
//  crate
//

package com.inkcreative.crate.platform

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent

@Composable
actual fun Modifier.platformFileDropTarget(
    onDropStateChange: (Boolean) -> Unit,
    onFilesDropped: (List<PlatformFile>) -> Unit,
): Modifier {
    val activity = LocalActivity.current
    val dropTarget = remember(activity) {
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
                val dragEvent = event.toAndroidDragEvent()
                val clip = dragEvent.clipData ?: return false
                // Grants read access to the dropped documents for as long as this activity lives.
                activity?.requestDragAndDropPermissions(dragEvent)
                val files = ArrayList<PlatformFile>()
                for (index in 0 until clip.itemCount) {
                    clip.getItemAt(index).uri?.let { files += PlatformFile(it) }
                }
                onFilesDropped(files)
                return files.isNotEmpty()
            }
        }
    }
    return dragAndDropTarget(shouldStartDragAndDrop = { true }, target = dropTarget)
}
