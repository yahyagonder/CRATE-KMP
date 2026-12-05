//
//  PlatformFilePicker.android.kt
//  crate
//

package com.inkcreative.crate.platform

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.inkcreative.crate.viewmodels.ImportPurpose
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope

@Composable
actual fun PlatformFilePickerEffect(
    request: ImportPurpose?,
    scope: CoroutineScope,
    onPresented: () -> Unit,
    onResult: (List<PlatformFile>) -> Unit,
    onError: (Throwable) -> Unit,
) {
    val archivePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onResult(listOfNotNull(uri?.let(::PlatformFile)))
    }
    val filesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        onResult(uris.map(::PlatformFile))
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        onResult(listOfNotNull(uri?.let(::PlatformFile)))
    }

    LaunchedEffect(request) {
        val purpose = request ?: return@LaunchedEffect
        try {
            when (purpose) {
                ImportPurpose.ARCHIVE -> archivePicker.launch(arrayOf("*/*"))
                ImportPurpose.STAGE -> filesPicker.launch(arrayOf("*/*"))
                ImportPurpose.STAGE_FOLDER, ImportPurpose.EXTRACT_DESTINATION, ImportPurpose.SEAL_DESTINATION -> folderPicker.launch(null)
            }
            onPresented()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            onError(error)
        }
    }
}
