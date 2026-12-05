//
//  PlatformDropTarget.kt
//  crate
//

package com.inkcreative.crate.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun Modifier.platformFileDropTarget(
    onDropStateChange: (Boolean) -> Unit,
    onFilesDropped: (List<PlatformFile>) -> Unit,
): Modifier
