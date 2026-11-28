//
//  InspectViewModel.kt
//  crate
//
//  State and intents for INSPECT & EXTRACT.
//

package com.inkcreative.crate.viewmodels

import android.net.Uri
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.engine.ArchiveEngine
import com.inkcreative.crate.engine.ArchiveEngineRegistry
import com.inkcreative.crate.engine.Documents
import com.inkcreative.crate.engine.EngineError
import com.inkcreative.crate.engine.ExtractScope
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.utilities.L
import kotlinx.coroutines.CoroutineScope
import java.util.UUID

class InspectViewModel(private val registry: ArchiveEngineRegistry, scope: CoroutineScope) {
    sealed interface PendingAction {
        class Peek(val entry: ArchiveEntry) : PendingAction
        data object Extract : PendingAction
    }

    class PeekRequest(val entry: ArchiveEntry, val archive: ArchiveDescriptor) {
        val id: String get() = archive.id.toString() + entry.id
    }

    var archives by mutableStateOf(emptyList<ArchiveDescriptor>())
        private set
    var selectedArchiveID by mutableStateOf<UUID?>(null)
        private set
    var isProbing by mutableStateOf(false)
        private set
    var selection by mutableStateOf(emptySet<String>())
    var searchText by mutableStateOf("")
    var hideJunk by mutableStateOf(false)
    var passwordPrompt by mutableStateOf<PendingAction?>(null)
    var peekRequest by mutableStateOf<PeekRequest?>(null)
    var banner by mutableStateOf<String?>(null)
    val console = OperationConsole(scope)

    /// Asks the root to present the destination folder picker.
    var requestFolder: (() -> Unit)? = null

    // Observable so the lock badge follows an unlock; the keys themselves never reach the UI.
    private var unlockedKeys by mutableStateOf(emptyMap<UUID, String>())
    private var queuedAction: PendingAction? = null

    // MARK: Derived state

    /// The archive on screen; `null` until the first import.
    val archive: ArchiveDescriptor? by derivedStateOf { archives.firstOrNull { it.id == selectedArchiveID } }

    val engine: ArchiveEngine? get() = archive?.let { registry.reader(it.format) }

    val isLocked: Boolean
        get() {
            val archive = archive ?: return false
            return archive.isEncrypted && unlockedKeys[archive.id] == null
        }

    val isUnlocked: Boolean
        get() {
            val archive = archive ?: return false
            return archive.isEncrypted && unlockedKeys[archive.id] != null
        }

    val visibleEntries: List<ArchiveEntry> by derivedStateOf {
        val archive = archive ?: return@derivedStateOf emptyList()
        val query = searchText.trim(' ')
        if (!hideJunk && query.isEmpty()) return@derivedStateOf archive.entries
        archive.entries.filter { entry ->
            (!hideJunk || !entry.isSystemJunk) && (query.isEmpty() || entry.path.contains(query, ignoreCase = true))
        }
    }

    val selectedVisible: List<ArchiveEntry> by derivedStateOf {
        val selection = selection
        if (selection.isEmpty()) emptyList() else visibleEntries.filter { it.id in selection }
    }

    val allVisibleSelected: Boolean by derivedStateOf {
        val visible = visibleEntries
        visible.isNotEmpty() && selectedVisible.size == visible.size
    }

    private val isFiltering: Boolean get() = searchText.trim(' ').isNotEmpty()

    /// Picked files, else what a search shows, else the whole archive read from disk.
    /// The last case never depends on the index, which may stop at `ArchiveProbe.MAX_ENTRIES`.
    val extractScope: ExtractScope
        get() {
            val picked = selectedVisible
            if (picked.isNotEmpty()) return ExtractScope.Entries(picked)
            if (isFiltering) return ExtractScope.Entries(visibleEntries)
            return ExtractScope.Everything(skipJunk = hideJunk)
        }

    val extractBytes: Long by derivedStateOf {
        val archive = archive ?: return@derivedStateOf 0L
        val picked = selectedVisible
        when {
            picked.isNotEmpty() -> picked.sumOf { it.uncompressedBytes }
            isFiltering -> visibleEntries.sumOf { it.uncompressedBytes }
            archive.entries.isEmpty() || archive.isIndexTruncated -> archive.originalBytes ?: archive.archiveBytes
            else -> visibleEntries.sumOf { it.uncompressedBytes }
        }
    }

    val ctaTitle: String
        get() {
            val archive = archive ?: return L("EXTRACT")
            if (archive.entries.isEmpty()) {
                return if (isLocked) L("UNLOCK & EXTRACT ALL") else L("EXTRACT FULL STREAM")
            }
            val picked = selectedVisible.size
            val count = if (picked == 0) visibleEntries.size else picked
            if (picked > 0) return L("EXTRACT SELECTED (%d ITEMS)", count)
            if (isFiltering) return L("EXTRACT MATCHES (%d ITEMS)", count)
            if (archive.isIndexTruncated) return L("EXTRACT ALL (%d+ ITEMS)", count)
            return L("EXTRACT ALL (%d ITEMS)", count)
        }

    val canExtract: Boolean
        get() {
            val archive = archive ?: return false
            return engine != null && !console.isRunning && (archive.entries.isEmpty() || visibleEntries.isNotEmpty())
        }

    // MARK: Intents

    fun selectArchive(id: UUID) {
        if (id == selectedArchiveID) return
        Haptics.tick()
        selectedArchiveID = id
        selection = emptySet()
        searchText = ""
        if (!console.isRunning) console.reset()
    }

    fun toggle(entry: ArchiveEntry) {
        Haptics.tick()
        selection = if (entry.id in selection) selection - entry.id else selection + entry.id
    }

    fun toggleAllVisible() {
        Haptics.impact(Haptics.Impact.MEDIUM)
        val ids = visibleEntries.map { it.id }
        selection = if (allVisibleSelected) selection - ids.toSet() else selection + ids
    }

    fun requestPeek(entry: ArchiveEntry) {
        val archive = archive ?: return
        Haptics.impact(Haptics.Impact.LIGHT)
        if (isLocked) {
            passwordPrompt = PendingAction.Peek(entry)
        } else {
            peekRequest = PeekRequest(entry, archive)
        }
    }

    fun requestExtract() {
        if (isLocked) {
            Haptics.notify(Haptics.Outcome.WARNING)
            passwordPrompt = PendingAction.Extract
        } else {
            beginExtract()
        }
    }

    /// Extraction writes real files, so it asks where to put them first.
    private fun beginExtract() {
        if (engine == null || console.isRunning) return
        requestFolder?.invoke()
    }

    suspend fun submitPassword(passphrase: String): Boolean {
        val engine = engine ?: return false
        val target = archive ?: return false
        val pending = passwordPrompt ?: return false
        if (!engine.verify(passphrase, target)) return false
        unlockedKeys = unlockedKeys + (target.id to passphrase)
        revealIndex(target, engine, passphrase)
        Haptics.notify(Haptics.Outcome.SUCCESS)
        queuedAction = pending
        passwordPrompt = null
        return true
    }

    /// Archives with an encrypted file list arrive empty; once unlocked, swap in the real index.
    private suspend fun revealIndex(target: ArchiveDescriptor, engine: ArchiveEngine, password: String) {
        try {
            val revealed = engine.reindex(target, password) ?: return
            val position = archives.indexOfFirst { it.id == target.id }
            if (position < 0) return
            archives = archives.toMutableList().also { it[position] = revealed }
            unlockedKeys = unlockedKeys + (revealed.id to password)
            selectedArchiveID = revealed.id
            selection = emptySet()
        } catch (error: Exception) {
            banner = L("INDEX DECRYPT FAILED · %s", OperationConsole.describe(error))
        }
    }

    /// Runs the action that triggered the password sheet once it has fully dismissed.
    fun flushQueuedAction() {
        val action = queuedAction ?: return
        queuedAction = null
        when (action) {
            is PendingAction.Peek -> archive?.let { peekRequest = PeekRequest(action.entry, it) }
            PendingAction.Extract -> beginExtract()
        }
    }

    suspend fun loadPeek(request: PeekRequest): PeekContent {
        val engine = registry.reader(request.archive.format) ?: throw EngineError.NoReader(request.archive.badge)
        return engine.peek(request.entry, request.archive, unlockedKeys[request.archive.id])
    }

    fun runExtract(destination: Uri) {
        val engine = engine ?: return
        val target = archive ?: return
        if (console.isRunning) return
        console.run(
            L("EXTRACT · %s", target.fileName),
            engine.extract(extractScope, target, unlockedKeys[target.id], destination)
        )
    }

    suspend fun importArchive(uri: Uri) {
        isProbing = true
        try {
            val descriptor = registry.inspect(uri)
            // Re-importing the same file replaces it rather than listing it twice.
            archives = archives.filter { it.uri != descriptor.uri } + descriptor
            banner = null
            selectArchive(descriptor.id)
            Haptics.notify(Haptics.Outcome.SUCCESS)
        } catch (error: Exception) {
            val name = try {
                Documents.displayName(uri)
            } catch (_: Exception) {
                uri.lastPathSegment ?: ""
            }
            banner = L("IMPORT FAILED · %s · %s", name, OperationConsole.describe(error))
            Haptics.notify(Haptics.Outcome.ERROR)
        } finally {
            isProbing = false
        }
    }
}
