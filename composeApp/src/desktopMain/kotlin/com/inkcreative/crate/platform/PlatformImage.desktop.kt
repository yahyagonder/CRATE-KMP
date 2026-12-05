//
//  PlatformImage.desktop.kt
//  crate
//

package com.inkcreative.crate.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image

actual fun decodePlatformImage(data: ByteArray): ImageBitmap? = try {
    Image.makeFromEncoded(data).toComposeImageBitmap()
} catch (_: Throwable) {
    null
}
