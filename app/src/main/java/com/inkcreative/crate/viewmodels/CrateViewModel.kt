//
//  CrateViewModel.kt
//  crate
//
//  Root view model: mode, document picker routing and child view models.
//

package com.inkcreative.crate.viewmodels

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.engine.ArchiveEngineRegistry
import com.inkcreative.crate.utilities.L
import kotlinx.coroutines.launch

enum class CrateMode {
    INSPECT, PACK;

    val title: String get() = if (this == INSPECT) L("INSPECT & EXTRACT") else L("PACK & SEAL")
}

/// What a document picker is being shown for. Android has separate pickers for
/// files and folders, so staging has one purpose for each.
enum class ImportPurpose { ARCHIVE, STAGE, STAGE_FOLDER, EXTRACT_DESTINATION, SEAL_DESTINATION }

class CrateViewModel : ViewModel() {
    private val registry = ArchiveEngineRegistry()

    var mode by mutableStateOf(CrateMode.INSPECT)
    var isAboutPresented by mutableStateOf(false)

    /// The picker the root view should present next; `null` when none is pending.
    var importRequest by mutableStateOf<ImportPurpose?>(null)
        private set
    private var importPurpose = ImportPurpose.ARCHIVE

    val inspect = InspectViewModel(registry, viewModelScope)
    val pack = PackViewModel(registry, viewModelScope)

    init {
        inspect.requestFolder = { presentImporter(ImportPurpose.EXTRACT_DESTINATION) }
        pack.requestFolder = { presentImporter(ImportPurpose.SEAL_DESTINATION) }
    }

    fun presentImporter(purpose: ImportPurpose) {
        Haptics.impact(Haptics.Impact.MEDIUM)
        importPurpose = purpose
        importRequest = purpose
    }

    /// The root view calls this once it has launched the picker for `importRequest`.
    fun importerPresented() {
        importRequest = null
    }

    /// The picker could not be shown at all (no documents app on the device).
    fun importerUnavailable(error: Throwable) {
        importRequest = null
        inspect.banner = L("IMPORT FAILED · %s", OperationConsole.describe(error))
        Haptics.notify(Haptics.Outcome.ERROR)
    }

    /// The picked documents; empty when the picker was dismissed.
    fun handleImport(uris: List<Uri>) {
        when (importPurpose) {
            ImportPurpose.ARCHIVE -> {
                val uri = uris.firstOrNull() ?: return
                openArchive(uri)
            }
            ImportPurpose.STAGE, ImportPurpose.STAGE_FOLDER -> pack.addPicked(uris)
            ImportPurpose.EXTRACT_DESTINATION -> {
                val folder = uris.firstOrNull() ?: return
                inspect.runExtract(folder)
            }
            ImportPurpose.SEAL_DESTINATION -> {
                val folder = uris.firstOrNull() ?: return
                pack.runSeal(folder)
            }
        }
    }

    /// Opens an archive, whether it came from the picker or from another app ("Open with").
    fun openArchive(uri: Uri) {
        mode = CrateMode.INSPECT
        viewModelScope.launch { inspect.importArchive(uri) }
    }
}
