//
//  PlatformOutputActions.kt
//  crate
//

package com.inkcreative.crate.platform

expect object PlatformOutputActions {
    val revealFolderLabel: String
    val secondaryFileActionLabel: String
    val supportsExternalPeekOpen: Boolean
    fun revealFolder(folder: PlatformFile): Boolean
    fun openOrShareFile(file: PlatformFile): Boolean
    fun openPeekBytesExternally(fileName: String, bytes: ByteArray): Boolean
    fun copyToClipboard(text: String): Boolean
}
