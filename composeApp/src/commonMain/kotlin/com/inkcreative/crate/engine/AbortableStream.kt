//
//  AbortableStream.kt
//  crate
//
//  Plumbing shared by the engines, whose blocking calls need an abort switch,
//  throttled progress, the numbered console tape, and the flow runner.
//

package com.inkcreative.crate.engine

import com.inkcreative.crate.platform.PlatformFile
import com.inkcreative.crate.platform.PlatformLock
import com.inkcreative.crate.platform.withPlatformLock
import com.inkcreative.crate.utilities.Fmt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/// Lets flow cancellation (ABORT, a dismissed screen) stop a blocking library call.
class AbortSwitch {
    private val lock = PlatformLock()
    private var action: (() -> Unit)? = null
    private var tripped = false

    val isTripped: Boolean get() = withPlatformLock(lock) { tripped }

    /// Throws if the operation was aborted; the blocking loops call this between chunks.
    fun check() {
        if (isTripped) throw CancellationException("ABORTED")
    }

    /// Registers how to abort the current call; fires at once if already tripped.
    fun arm(action: () -> Unit) {
        val fireNow = withPlatformLock(lock) {
            if (tripped) {
                true
            } else {
                this.action = action
                false
            }
        }
        if (fireNow) action()
    }

    fun disarm() {
        withPlatformLock(lock) { action = null }
    }

    fun trip() {
        val pending = withPlatformLock(lock) {
            tripped = true
            action.also { action = null }
        }
        pending?.invoke()
    }
}

/// Receives library progress callbacks (on any thread) and forwards them throttled.
class ThrottledProgress(
    private val scale: Double = 1.0,
    private val offset: Double = 0.0,
    private val emit: (EngineEvent) -> Unit,
) : NativeProgress {
    private val lock = PlatformLock()
    private var last = -1.0

    override fun report(value: Double) {
        val scaled = offset + value.coerceIn(0.0, 1.0) * scale
        val shouldEmit = withPlatformLock(lock) {
            if (scaled - last >= 0.005) {
                last = scaled
                true
            } else {
                false
            }
        }
        if (shouldEmit) emit(EngineEvent.Progress(scaled))
    }
}

/// Numbered console output for engine operations.
class ConsoleTape(val emit: (EngineEvent) -> Unit) {
    private var counter = 0
    private var lastProgress = -1.0

    fun step(text: String) {
        counter += 1
        emit(EngineEvent.Log("[${Fmt.index(counter)}] $text"))
    }

    fun detail(text: String) {
        emit(EngineEvent.Log("     ↳ $text"))
    }

    /// Hands the console what the run produced, so it can offer to show or share it.
    fun output(folder: PlatformFile, file: PlatformFile? = null) {
        emit(EngineEvent.Output(folder, file))
    }

    /// Throttled so a multi-gigabyte stream doesn't flood the main thread.
    fun progress(value: Double) {
        val clamped = value.coerceIn(0.0, 1.0)
        if (clamped - lastProgress < 0.005 && clamped != 1.0) return
        lastProgress = clamped
        emit(EngineEvent.Progress(clamped))
    }
}

object AbortableStream {
    /// Runs blocking work on the IO dispatcher; cancelling the flow trips the abort switch.
    fun run(work: (ConsoleTape, AbortSwitch) -> Unit): Flow<EngineEvent> = callbackFlow {
        val abort = AbortSwitch()
        launch(Dispatchers.IO) {
            val tape = ConsoleTape { trySend(it) }
            try {
                work(tape, abort)
                close()
            } catch (error: Throwable) {
                close(error)
            }
        }
        awaitClose { abort.trip() }
    }.buffer(Channel.UNLIMITED)

    /// A flow that fails at once, for requests an engine refuses up front.
    fun failing(error: Throwable): Flow<EngineEvent> = flow { throw error }
}
