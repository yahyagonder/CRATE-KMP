//
//  InspectViewModel.kt
//  crate
//
//  State and intents for INSPECT & EXTRACT.
//

package com.inkcreative.crate.viewmodels

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.engine.ArchiveEngine
import com.inkcreative.crate.engine.ArchiveEngineRegistry
import com.inkcreative.crate.engine.EngineError
import com.inkcreative.crate.engine.ExtractScope
import com.inkcreative.crate.engine.SampleArchive
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.platform.PlatformDocuments
import com.inkcreative.crate.platform.PlatformFile
import com.inkcreative.crate.platform.PlatformOutputActions
import com.inkcreative.crate.utilities.L
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class InspectViewModel(private val registry: ArchiveEngineRegistry, private val scope: CoroutineScope) {
    sealed interface PendingAction {
        class Peek(val entry: ArchiveEntry) : PendingAction
        data object Extract : PendingAction
    }

    class PeekRequest(val entry: ArchiveEntry, val archive: ArchiveDescriptor) {
        val id: String get() = archive.id + entry.id
    }

    sealed interface PeekState {
        data object Loading : PeekState
        class Loaded(val content: PeekContent) : PeekState
        class Failed(val message: String) : PeekState
    }

    var archives by mutableStateOf(emptyList<ArchiveDescriptor>())
        private set
    var selectedArchiveID by mutableStateOf<String?>(null)
        private set
    var isProbing by mutableStateOf(false)
        private set
    var selection by mutableStateOf(emptySet<String>())
    var searchText by mutableStateOf("")
    var hideJunk by mutableStateOf(false)
    var passwordPrompt by mutableStateOf<PendingAction?>(null)
    var isVerifyingPassword by mutableStateOf(false)
        private set
    var passwordAttempts by mutableIntStateOf(0)
        private set
    var peekRequest by mutableStateOf<PeekRequest?>(null)
        private set
    var peekState by mutableStateOf<PeekState>(PeekState.Loading)
        private set
    var banner by mutableStateOf<String?>(null)
    val console = OperationConsole(scope)

    /// Asks the root to present the destination folder picker.
    var requestFolder: (() -> Unit)? = null

    // Observable so the lock badge follows an unlock; the keys themselves never reach the UI.
    private var unlockedKeys by mutableStateOf(emptyMap<String, String>())
    private var sha256ByArchiveId by mutableStateOf(emptyMap<String, String>())
    private var queuedAction: PendingAction? = null
    private var peekJob: Job? = null
    private var passwordJob: Job? = null
    private val hashJobs = mutableMapOf<String, Job>()

    // MARK: Derived state

    /// The archive on screen; `null` until the first import.
    val archive: ArchiveDescriptor? by derivedStateOf { archives.firstOrNull { it.id == selectedArchiveID } }

    val currentSha256: String? get() = selectedArchiveID?.let { sha256ByArchiveId[it] }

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

    fun selectArchive(id: String) {
        if (id == selectedArchiveID) return
        Haptics.tick()
        selectedArchiveID = id
        selection = emptySet()
        searchText = ""
        if (!console.isRunning) console.reset()
        archives.firstOrNull { it.id == id }?.let(::ensureSha256)
    }

    fun copyCurrentSha256() {
        val digest = currentSha256 ?: return
        if (PlatformOutputActions.copyToClipboard(digest)) {
            Haptics.notify(Haptics.Outcome.SUCCESS)
            console.logOk(L("SHA-256 COPIED TO CLIPBOARD"))
        }
    }

    private fun ensureSha256(descriptor: ArchiveDescriptor) {
        if (descriptor.id in sha256ByArchiveId || descriptor.id in hashJobs) return
        val job = scope.launch {
            try {
                val digest = withContext(Dispatchers.IO) {
                    PlatformDocuments.sha256(descriptor.file)
                }
                sha256ByArchiveId = sha256ByArchiveId + (descriptor.id to digest)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
            } finally {
                hashJobs.remove(descriptor.id)
            }
        }
        hashJobs[descriptor.id] = job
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
            passwordAttempts = 0
            passwordPrompt = PendingAction.Peek(entry)
        } else {
            openPeek(entry, archive)
        }
    }

    fun dismissPeek() {
        peekJob?.cancel()
        peekJob = null
        peekRequest = null
    }

    fun requestExtract() {
        if (isLocked) {
            Haptics.notify(Haptics.Outcome.WARNING)
            passwordAttempts = 0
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

    fun cancelPasswordPrompt() {
        passwordJob?.cancel()
        passwordJob = null
        isVerifyingPassword = false
        passwordAttempts = 0
        passwordPrompt = null
    }

    fun submitPassword(passphrase: String) {
        if (passphrase.isEmpty() || isVerifyingPassword) return
        val currentEngine = engine ?: return
        val target = archive ?: return
        val pending = passwordPrompt ?: return
        passwordJob?.cancel()
        isVerifyingPassword = true
        passwordJob = scope.launch {
            try {
                val accepted = currentEngine.verify(passphrase, target)
                if (accepted) {
                    unlockedKeys = unlockedKeys + (target.id to passphrase)
                    revealIndex(target, currentEngine, passphrase)
                    Haptics.notify(Haptics.Outcome.SUCCESS)
                    queuedAction = pending
                    passwordAttempts = 0
                    passwordPrompt = null
                } else {
                    passwordAttempts += 1
                    Haptics.notify(Haptics.Outcome.ERROR)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                passwordAttempts += 1
                banner = OperationConsole.describe(error)
                Haptics.notify(Haptics.Outcome.ERROR)
            } finally {
                isVerifyingPassword = false
            }
        }
    }

    /// Archives with an encrypted file list arrive empty; once unlocked, swap in the real index.
    private suspend fun revealIndex(target: ArchiveDescriptor, engine: ArchiveEngine, password: String) {
        try {
            val revealed = engine.reindex(target, password) ?: return
            val position = archives.indexOfFirst { it.id == target.id }
            if (position < 0) return
            archives = archives.toMutableList().also { it[position] = revealed }
            unlockedKeys = unlockedKeys + (revealed.id to password)
            sha256ByArchiveId[target.id]?.let { existing ->
                sha256ByArchiveId = sha256ByArchiveId + (revealed.id to existing)
            }
            selectedArchiveID = revealed.id
            selection = emptySet()
            ensureSha256(revealed)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            banner = L("INDEX DECRYPT FAILED · %s", OperationConsole.describe(error))
        }
    }

    /// Runs the action that triggered the password sheet once it has fully dismissed.
    fun flushQueuedAction() {
        val action = queuedAction ?: return
        queuedAction = null
        when (action) {
            is PendingAction.Peek -> archive?.let { openPeek(action.entry, it) }
            PendingAction.Extract -> beginExtract()
        }
    }

    private fun openPeek(entry: ArchiveEntry, archive: ArchiveDescriptor) {
        peekJob?.cancel()
        val request = PeekRequest(entry, archive)
        peekRequest = request
        peekState = PeekState.Loading
        peekJob = scope.launch {
            peekState = try {
                PeekState.Loaded(loadPeek(request))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                PeekState.Failed(OperationConsole.describe(error))
            }
        }
    }

    suspend fun loadPeek(request: PeekRequest): PeekContent {
        val engine = registry.reader(request.archive.format) ?: throw EngineError.NoReader(request.archive.badge)
        return engine.peek(request.entry, request.archive, unlockedKeys[request.archive.id])
    }

    fun runExtract(destination: PlatformFile) {
        val engine = engine ?: return
        val target = archive ?: return
        if (console.isRunning) return
        console.run(
            L("EXTRACT · %s", target.fileName),
            engine.extract(extractScope, target, unlockedKeys[target.id], destination)
        )
    }

    suspend fun importSampleArchive() {
        isProbing = true
        val sampleFile = try {
            withContext(Dispatchers.IO) { SampleArchive.createTempArchive() }
        } catch (error: CancellationException) {
            isProbing = false
            throw error
        } catch (error: Exception) {
            isProbing = false
            banner = L("IMPORT FAILED · %s · %s", SampleArchive.FILE_NAME, OperationConsole.describe(error))
            Haptics.notify(Haptics.Outcome.ERROR)
            return
        }
        importArchive(sampleFile)
    }

    suspend fun importArchive(file: PlatformFile) {
        isProbing = true
        try {
            val descriptor = registry.inspect(file)
            // Re-importing the same file replaces it rather than listing it twice.
            archives = archives.filter { it.file != descriptor.file } + descriptor
            banner = null
            selectArchive(descriptor.id)
            ensureSha256(descriptor)
            Haptics.notify(Haptics.Outcome.SUCCESS)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val name = try {
                PlatformDocuments.displayName(file)
            } catch (_: Exception) {
                file.fallbackName
            }
            banner = L("IMPORT FAILED · %s · %s", name, OperationConsole.describe(error))
            Haptics.notify(Haptics.Outcome.ERROR)
        } finally {
            isProbing = false
        }
    }
}
