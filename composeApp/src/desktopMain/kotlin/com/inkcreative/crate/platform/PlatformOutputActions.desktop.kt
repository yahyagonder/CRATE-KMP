//
//  PlatformOutputActions.desktop.kt
//  crate
//

package com.inkcreative.crate.platform

import com.inkcreative.crate.utilities.L
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File

actual object PlatformOutputActions {
    private val isMac: Boolean
        get() = System.getProperty("os.name").orEmpty().contains("mac", ignoreCase = true)

    actual val revealFolderLabel: String
        get() = if (isMac) L("SHOW IN FINDER") else L("SHOW IN FILES")

    actual val secondaryFileActionLabel: String
        get() = "OPEN"

    actual val supportsExternalPeekOpen: Boolean = true

    actual fun revealFolder(folder: PlatformFile): Boolean = openFileNative(folder.file)

    actual fun openOrShareFile(file: PlatformFile): Boolean = openFileNative(file.file)

    actual fun openPeekBytesExternally(fileName: String, bytes: ByteArray): Boolean = try {
        val temp = PlatformDocuments.newScratchFile(fileName)
        temp.writeBytes(bytes)
        openFileNative(temp)
    } catch (_: Throwable) {
        false
    }

    actual fun copyToClipboard(text: String): Boolean = try {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        true
    } catch (_: Throwable) {
        false
    }

    private fun openFileNative(target: File): Boolean {
        if (!target.exists()) return false
        return try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(target)
                true
            } else {
                fallbackOpen(target)
            }
        } catch (_: Throwable) {
            fallbackOpen(target)
        }
    }

    private fun fallbackOpen(target: File): Boolean = try {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val command = when {
            os.contains("mac") -> listOf("open", target.absolutePath)
            os.contains("win") -> listOf("cmd", "/c", "start", "", target.absolutePath)
            else -> listOf("xdg-open", target.absolutePath)
        }
        ProcessBuilder(command).start()
        true
    } catch (_: Throwable) {
        false
    }
}
