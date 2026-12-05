//
//  OperationConsole.kt
//  crate
//
//  Runs an engine stream and exposes its log and progress.
//

package com.inkcreative.crate.viewmodels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.inkcreative.crate.designsystem.Haptics
import com.inkcreative.crate.engine.CrateException
import com.inkcreative.crate.engine.EngineEvent
import com.inkcreative.crate.platform.PlatformPrimitives
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.utilities.localizedUppercase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

class ConsoleLine(val text: String) {
    enum class Tone { NORMAL, DETAIL, SIGNAL }

    val id: Long = PlatformPrimitives.nextSequenceId()

    val tone: Tone
        get() = when {
            text.startsWith("[OK]") || text.startsWith("[ERR]") || text.startsWith("[>>]") || text.startsWith("[--]") -> Tone.SIGNAL
            text.startsWith(" ") -> Tone.DETAIL
            else -> Tone.NORMAL
        }
}

class OperationConsole(private val scope: CoroutineScope) {
    enum class Phase { IDLE, RUNNING, COMPLETE, FAILED }

    var phase by mutableStateOf(Phase.IDLE)
        private set
    var progress by mutableStateOf(0.0)
        private set
    var lines by mutableStateOf(emptyList<ConsoleLine>())
        private set
    /// What the last successful run wrote: an extracted folder or a sealed archive.
    var output by mutableStateOf<EngineEvent.Output?>(null)
        private set
    private var task: Job? = null

    val isRunning: Boolean get() = phase == Phase.RUNNING

    fun run(title: String, stream: Flow<EngineEvent>) {
        task?.cancel()
        phase = Phase.RUNNING
        progress = 0.0
        output = null
        lines = listOf(ConsoleLine("[>>] $title"))
        Haptics.impact(Haptics.Impact.HEAVY)

        val mark = TimeSource.Monotonic.markNow()
        task = scope.launch {
            var written: EngineEvent.Output? = null
            try {
                stream.collect { event ->
                    when (event) {
                        is EngineEvent.Log -> {
                            lines = lines + ConsoleLine(event.text)
                            if (!event.text.startsWith(" ")) Haptics.impact(Haptics.Impact.LIGHT)
                        }
                        is EngineEvent.Progress -> progress = event.value
                        is EngineEvent.Output -> written = event
                    }
                }
                val seconds = mark.elapsedNow().inWholeNanoseconds / 1e9
                progress = 1.0
                val elapsedText = PlatformPrimitives.formatDecimal(seconds, 2)
                lines = lines + ConsoleLine("[OK] " + L("OPERATION COMPLETE · %ss", elapsedText))
                output = written
                phase = Phase.COMPLETE
                Haptics.notify(Haptics.Outcome.SUCCESS)
            } catch (error: CancellationException) {
                // `cancel()` already logged the abort.
                throw error
            } catch (error: Throwable) {
                lines = lines + ConsoleLine("[ERR] ${describe(error)}")
                phase = Phase.FAILED
                Haptics.notify(Haptics.Outcome.ERROR)
            }
        }
    }

    fun cancel() {
        task?.cancel()
        task = null
        if (phase == Phase.RUNNING) {
            lines = lines + ConsoleLine("[--] " + L("ABORTED BY OPERATOR"))
            phase = Phase.FAILED
            Haptics.notify(Haptics.Outcome.WARNING)
        }
    }

    /// A status line from outside the engine, e.g. when no app can open the result.
    fun note(text: String) {
        lines = lines + ConsoleLine("[--] $text")
    }

    /// Logs a direct operator confirmation without starting a stream job.
    fun logOk(text: String) {
        lines = lines + ConsoleLine("[OK] $text")
        if (phase == Phase.IDLE) {
            progress = 1.0
            phase = Phase.COMPLETE
        }
    }

    fun reset() {
        task?.cancel()
        task = null
        phase = Phase.IDLE
        progress = 0.0
        lines = emptyList()
        output = null
    }

    companion object {
        /// An error as the console and banners show it.
        fun describe(error: Throwable): String {
            val raw = error.message?.takeIf { it.isNotBlank() } ?: error::class.simpleName ?: "ERROR"
            return if (error is CrateException) raw.localizedUppercase() else raw.uppercase()
        }
    }
}
