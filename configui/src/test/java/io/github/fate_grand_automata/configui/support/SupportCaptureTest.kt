package io.github.fate_grand_automata.configui.support

import androidx.compose.runtime.mutableStateOf
import io.github.fate_grand_automata.macos.bridge.MirrorSessionError
import io.github.fate_grand_automata.macos.bridge.MirrorWindowException
import io.github.fate_grand_automata.scripts.entrypoints.SupportImageMaker
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SupportCapture's capture-setup failure handling. The Dagger graph is resolved eagerly, so a
 * missing iPhone Mirroring window throws MirrorWindowException from HostModule.windowGeometry;
 * start() must surface it as a Failed state (the Capture button re-enables) instead of leaving
 * the state stuck at Capturing, which would disable the button until the app restarts.
 */
class SupportCaptureTest {
    @Test
    fun makerResolutionFailureSurfacesFailedInsteadOfBrickingAtCapturing() {
        val state = mutableStateOf<CaptureUiState>(CaptureUiState.Idle)
        val capture = object : SupportCapture(File("."), state) {
            override fun buildMaker(): SupportImageMaker = throw MirrorWindowException("no mirroring window")
        }
        capture.start()
        val result = state.value
        assertTrue(result is CaptureUiState.Failed)
        assertEquals("no mirroring window", result.message)
    }

    @Test
    fun sessionErrorSurfacesFailedBeforeBuildingTheComponent() {
        val state = mutableStateOf<CaptureUiState>(CaptureUiState.Idle)
        val capture = object : SupportCapture(File("."), state) {
            override fun ensureSessionOk(): Unit =
                throw MirrorSessionError("mirroring session dropped and recovery failed")
        }
        capture.start()
        val result = state.value
        assertTrue(result is CaptureUiState.Failed)
        assertEquals("mirroring session dropped and recovery failed", result.message)
    }
}
