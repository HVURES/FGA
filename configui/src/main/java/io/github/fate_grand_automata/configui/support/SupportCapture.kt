package io.github.fate_grand_automata.configui.support

import androidx.compose.runtime.MutableState
import io.github.fate_grand_automata.host.DaggerHostComponent
import io.github.fate_grand_automata.host.HostComponent
import io.github.fate_grand_automata.macos.bridge.MirrorWatchdog
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.scripts.entrypoints.SupportImageMaker
import io.github.lib_automata.ColorManager
import io.github.lib_automata.ScriptAbortException
import java.awt.EventQueue
import java.io.File

/** UI state of the Support Builder capture flow. */
sealed interface CaptureUiState {
    data object Idle : CaptureUiState
    data object Capturing : CaptureUiState
    data object Success : CaptureUiState
    data object NotFound : CaptureUiState
    data class Failed(val message: String) : CaptureUiState
}

/**
 * Runs one [SupportImageMaker] capture in-process and reports its outcome as a
 * [CaptureUiState].
 *
 * The host CLI blocks its main thread on a CountDownLatch while the script runs
 * (see host Main.kt). This config app is a resident Compose window, so the UI
 * thread must not block: [start] spawns the script thread via
 * [SupportImageMaker.run] (which returns immediately after spawning it) and the
 * exit listener drives the state. The listener fires on the script thread, so
 * each state update is marshalled onto the UI thread with [EventQueue.invokeLater].
 *
 * ONE component is built for the life of the window and reused across captures
 * (capture is stateless). That bounds the native resources (the FileImageLoader
 * Pattern cache and the MirrorScreenshotService) to a single set, released when
 * the window closes and the JVM exits. Do not rebuild the component per capture.
 */
open class SupportCapture(private val dataDir: File, private val state: MutableState<CaptureUiState>) {
    private var component: HostComponent? = null
    private var entryPoint: SupportImageMaker? = null

    /** Spawns the capture script thread; the exit listener updates [state]. */
    fun start() {
        state.value = CaptureUiState.Capturing
        val maker = entryPoint ?: resolveMaker() ?: return
        maker.scriptExitListener = { exception ->
            val result = mapExit(exception)
            EventQueue.invokeLater { state.value = result }
        }
        maker.run()
    }

    /**
     * Resolves the [SupportImageMaker], building the resident component once. Dagger resolves
     * the injection chain eagerly, so a missing iPhone Mirroring window throws
     * MirrorWindowException from HostModule.windowGeometry before any script thread starts.
     * Caught here so the failure surfaces as [CaptureUiState.Failed] - the Capture button
     * re-enables and the user can retry - instead of escaping [start] and leaving the state
     * stuck at Capturing, which would disable the button until the app restarts.
     */
    private fun resolveMaker(): SupportImageMaker? = runCatching { buildMaker() }.getOrElse { ex ->
        state.value = CaptureUiState.Failed(ex.message ?: "capture setup failed")
        null
    }

    /**
     * Builds the resident component once and returns its [SupportImageMaker]. Kept separate
     * from [resolveMaker], and open, so a test can simulate a build failure without a live
     * iPhone Mirroring window.
     */
    protected open fun buildMaker(): SupportImageMaker {
        ensureSessionOk()
        val built = component
            ?: DaggerHostComponent.builder()
                .config(MirrorConfig(dataDir = dataDir))
                .colorManager(ColorManager())
                .build()
                .also { component = it }
        return built.supportImageMaker().also { entryPoint = it }
    }

    /**
     * Verifies the mirroring session is usable before any capture, mirroring the host's
     * pre-run watchdog gate. A dropped or auth-prompted session raises MirrorSessionError,
     * which resolveMaker surfaces as a Failed state. Open so a test can simulate the failure.
     */
    protected open fun ensureSessionOk() {
        MirrorWatchdog.create(MirrorConfig(dataDir = dataDir)).ensureOk()
    }

    /** Requests a script exit so a non-daemon capture thread cannot outlive the window. */
    fun stop() {
        entryPoint?.stop()
    }

    private fun mapExit(exception: Throwable): CaptureUiState = when (exception) {
        is SupportImageMaker.ExitException ->
            when (exception.reason) {
                is SupportImageMaker.ExitReason.Success -> CaptureUiState.Success
                is SupportImageMaker.ExitReason.NotFound -> CaptureUiState.NotFound
            }

        is ScriptAbortException -> CaptureUiState.Failed("aborted")

        else -> CaptureUiState.Failed(exception.message ?: "capture failed")
    }
}
