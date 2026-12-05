//
//  PlatformOutputActions.android.kt
//  crate
//

package com.inkcreative.crate.platform

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import com.inkcreative.crate.app.AndroidAppContext
import com.inkcreative.crate.utilities.L

actual object PlatformOutputActions {
    actual val revealFolderLabel: String get() = L("SHOW IN FILES")
    actual val secondaryFileActionLabel: String get() = L("SHARE")
    actual val supportsExternalPeekOpen: Boolean = false

    actual fun revealFolder(folder: PlatformFile): Boolean {
        val context = AndroidAppContext.application
        val uri = folder.uri
        val document = try {
            DocumentsContract.buildDocumentUri(uri.authority, DocumentsContract.getDocumentId(uri))
        } catch (_: IllegalArgumentException) {
            return false
        }
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(document, DocumentsContract.Document.MIME_TYPE_DIR)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(view)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    actual fun openOrShareFile(file: PlatformFile): Boolean {
        val context = AndroidAppContext.application
        val uri = file.uri
        val send = Intent(Intent.ACTION_SEND).apply {
            type = context.contentResolver.getType(uri) ?: "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    actual fun openPeekBytesExternally(fileName: String, bytes: ByteArray): Boolean = false

    actual fun copyToClipboard(text: String): Boolean = try {
        val clipboard = AndroidAppContext.application.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText("CRATE", text))
        true
    } catch (_: Throwable) {
        false
    }
}
