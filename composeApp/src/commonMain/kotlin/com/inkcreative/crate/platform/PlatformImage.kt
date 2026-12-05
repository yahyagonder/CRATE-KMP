//
//  PlatformImage.kt
//  crate
//

package com.inkcreative.crate.platform

import androidx.compose.ui.graphics.ImageBitmap

expect fun decodePlatformImage(data: ByteArray): ImageBitmap?
