//
//  PlatformFilePicker.kt
//  crate
//

package com.inkcreative.crate.platform

import androidx.compose.runtime.Composable
import com.inkcreative.crate.viewmodels.ImportPurpose
import kotlinx.coroutines.CoroutineScope

@Composable
expect fun PlatformFilePickerEffect(
    request: ImportPurpose?,
    scope: CoroutineScope,
    onPresented: () -> Unit,
    onResult: (List<PlatformFile>) -> Unit,
    onError: (Throwable) -> Unit,
)
