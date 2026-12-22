package io.github.fate_grand_automata.configui.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.configui.support.CaptureUiState
import io.github.fate_grand_automata.configui.support.SupportCapture

/**
 * The Support Builder tab: capture support templates from the iPhone Mirroring
 * window, then name and save them. Capture runs off the UI thread via a single
 * resident HostComponent; the script-thread exit is marshalled back to update
 * captureState. The data dir arrives from the CLI argument, never hardcoded.
 */
@Composable
fun SupportBuilderScreen(capture: SupportCapture, captureState: MutableState<CaptureUiState>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Support Builder", style = MaterialTheme.typography.titleMedium)
        Text("Capture support servant, craft essence, and friend-name templates from the iPhone Mirroring window.")
        Text("The game must already be on the support-selection screen — capture does not navigate or tap.")
        Button(
            onClick = { capture.start() },
            enabled = captureState.value != CaptureUiState.Capturing,
        ) {
            Text(if (captureState.value == CaptureUiState.Capturing) "Capturing..." else "Capture")
        }
        when (val state = captureState.value) {
            CaptureUiState.Idle -> {}
            CaptureUiState.Capturing -> Text("Capturing support images...")
            CaptureUiState.Success -> Text("Support images extracted - name and save them next.")
            CaptureUiState.NotFound -> Text("No support entries found on screen.")
            is CaptureUiState.Failed -> Text("Capture failed: ${state.message}")
        }
    }
}
