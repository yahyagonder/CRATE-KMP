//
//  PackViewModel.kt
//  crate
//
//  State and intents for PACK & SEAL.
//

package com.inkcreative.crate.viewmodels

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.engine.ArchiveEngineRegistry
import com.inkcreative.crate.models.ArchiveFormat
import com.inkcreative.crate.models.CompressionLevel
import com.inkcreative.crate.models.PackEstimator
import com.inkcreative.crate.models.PackOptions
import com.inkcreative.crate.models.StagedFile
import com.inkcreative.crate.utilities.L
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

class PackViewModel(private val registry: ArchiveEngineRegistry, private val scope: CoroutineScope) {
    var staged by mutableStateOf(emptyList<StagedFile>())
        private set

    private var formatState by mutableStateOf(ArchiveFormat.ZIP)
    var format: ArchiveFormat
        get() = formatState
        set(value) {
            formatState = value
            if (!value.supportsAES) encrypt = false
        }

    var level by mutableStateOf(CompressionLevel.BALANCED)
    var stripJunk by mutableStateOf(true)
    var scrubMetadata by mutableStateOf(false)

    private var encryptState by mutableStateOf(false)
    var encrypt: Boolean
        get() = encryptState
        set(value) {
            encryptState = value
            if (!value) {
                password = ""
                passwordConfirmation = ""
            }
        }

    var password by mutableStateOf("")
    /// Typed a second time, so one slip of the finger can't seal an archive nobody can open.
    var passwordConfirmation by mutableStateOf("")

    val passwordsMatch: Boolean get() = password.isNotEmpty() && passwordConfirmation == password
    var archiveName by mutableStateOf(defaultName())
    val console = OperationConsole(scope)

    /// Asks the root to present the destination folder picker.
    var requestFolder: (() -> Unit)? = null

    // MARK: Derived state

    val payload: List<StagedFile> get() = if (stripJunk) staged.filter { !it.isSystemJunk } else staged
    val junkCount: Int get() = staged.count { it.isSystemJunk }
    val stagedBytes: Long get() = staged.sumOf { it.bytes }
    val inputBytes: Long get() = payload.sumOf { it.bytes }
    val estimatedBytes: Long get() = PackEstimator.estimate(payload, format, level)

    val estimatedSaved: Double
        get() = if (inputBytes > 0) maxOf(0.0, 1 - estimatedBytes.toDouble() / inputBytes) else 0.0

    val outputFileName: String
        get() = archiveName.trim().ifEmpty { L("Untitled") } + format.fileExtension

    val sealBlocker: String?
        get() = when {
            payload.isEmpty() -> L("STAGE AT LEAST ONE FILE")
            encrypt && password.length < 4 -> L("PASSPHRASE MUST BE ≥ 4 CHARACTERS")
            encrypt && passwordConfirmation.isEmpty() -> L("REPEAT PASSPHRASE")
            encrypt && !passwordsMatch -> L("PASSPHRASES DO NOT MATCH")
            registry.writer(format) == null -> L("NO WRITER FOR %s", format.badge)
            else -> null
        }

    fun willPurge(file: StagedFile): Boolean = stripJunk && file.isSystemJunk

    // MARK: Intents

    fun addPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val files = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    try {
                        StagedFile.fromDisk(uri)
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            staged = staged + files
            Haptics.notify(Haptics.Outcome.SUCCESS)
        }
    }

    fun remove(file: StagedFile) {
        Haptics.impact(Haptics.Impact.LIGHT)
        staged = staged.filter { it.id != file.id }
    }

    fun clearQueue() {
        Haptics.impact(Haptics.Impact.MEDIUM)
        staged = emptyList()
        if (!console.isRunning) console.reset()
    }

    fun seal() {
        if (sealBlocker != null || console.isRunning || registry.writer(format) == null) {
            Haptics.notify(Haptics.Outcome.WARNING)
            return
        }
        // Sealing writes a real archive, so it asks where to put it first.
        requestFolder?.invoke()
    }

    fun runSeal(destination: Uri) {
        if (console.isRunning) return
        val engine = registry.writer(format) ?: return
        val options = PackOptions(
            archiveName = outputFileName,
            format = format,
            level = level,
            stripJunk = stripJunk,
            scrubMetadata = scrubMetadata,
            password = if (encrypt) password else null
        )
        console.run(L("SEAL · %s", outputFileName), engine.pack(staged, options, destination))
    }

    private companion object {
        fun defaultName(): String {
            val today = GregorianCalendar()
            return String.format(
                Locale.ROOT, "Crate_%04d%02d%02d",
                today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1, today.get(Calendar.DAY_OF_MONTH)
            )
        }
    }
}
