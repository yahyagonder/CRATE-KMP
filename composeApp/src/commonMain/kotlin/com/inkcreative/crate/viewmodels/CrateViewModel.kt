//
//  CrateViewModel.kt
//  crate
//
//  Root view model: mode, document picker routing and child view models.
//

package com.inkcreative.crate.viewmodels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.engine.ArchiveEngineRegistry
import com.inkcreative.crate.platform.PlatformFile
import com.inkcreative.crate.utilities.L
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

enum class CrateMode {
    INSPECT, PACK;

    val title: String get() = if (this == INSPECT) L("INSPECT & EXTRACT") else L("PACK & SEAL")
}

/// What a document picker is being shown for. Pickers separate files and folders,
/// so staging has one purpose for each.
enum class ImportPurpose { ARCHIVE, STAGE, STAGE_FOLDER, EXTRACT_DESTINATION, SEAL_DESTINATION }

class CrateViewModel : ViewModel() {
    private val registry = ArchiveEngineRegistry()

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var mode by mutableStateOf(CrateMode.INSPECT)
    var isAboutPresented by mutableStateOf(false)

    /// The picker the root view should present next; `null` when none is pending.
    var importRequest by mutableStateOf<ImportPurpose?>(null)
        private set
    private var importPurpose = ImportPurpose.ARCHIVE

    val inspect = InspectViewModel(registry, appScope)
    val pack = PackViewModel(registry, appScope)

    init {
        inspect.requestFolder = { presentImporter(ImportPurpose.EXTRACT_DESTINATION) }
        pack.requestFolder = { presentImporter(ImportPurpose.SEAL_DESTINATION) }
    }

    override fun onCleared() {
        appScope.cancel()
        super.onCleared()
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

    /// The picker could not be shown at all.
    fun importerUnavailable(error: Throwable) {
        if (error is CancellationException) return
        importRequest = null
        inspect.banner = L("IMPORT FAILED · %s", OperationConsole.describe(error))
        Haptics.notify(Haptics.Outcome.ERROR)
    }

    /// The picked documents; empty when the picker was dismissed.
    fun handleImport(files: List<PlatformFile>) {
        when (importPurpose) {
            ImportPurpose.ARCHIVE -> {
                val file = files.firstOrNull() ?: return
                openArchive(file)
            }
            ImportPurpose.STAGE, ImportPurpose.STAGE_FOLDER -> pack.addPicked(files)
            ImportPurpose.EXTRACT_DESTINATION -> {
                val folder = files.firstOrNull() ?: return
                inspect.runExtract(folder)
            }
            ImportPurpose.SEAL_DESTINATION -> {
                val folder = files.firstOrNull() ?: return
                pack.runSeal(folder)
            }
        }
    }

    /// Opens an archive, whether it came from the picker, Drag & Drop, or "Open with".
    fun openArchive(file: PlatformFile) {
        mode = CrateMode.INSPECT
        appScope.launch { inspect.importArchive(file) }
    }

    /// Generates and opens the built-in demo archive for evaluators.
    fun loadSampleArchive() {
        mode = CrateMode.INSPECT
        appScope.launch { inspect.importSampleArchive() }
    }

    /// Opens one or more dropped archives sequentially (selecting the last dropped one).
    fun openArchives(files: List<PlatformFile>) {
        if (files.isEmpty()) return
        mode = CrateMode.INSPECT
        appScope.launch {
            for (file in files) {
                inspect.importArchive(file)
            }
        }
    }
}
