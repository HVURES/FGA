package io.github.fate_grand_automata.configui.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File

/**
 * Support Builder placeholder. Tasks 4-5 replace this with the real capture
 * (SupportImageMaker driven by a single resident HostComponent) and the
 * 10-slot namer. The data dir arrives from the CLI argument, never hardcoded.
 */
@Composable
fun SupportBuilderScreen(dataDir: File) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Support Builder", style = MaterialTheme.typography.titleMedium)
        Text("Capture support servant, craft essence, and friend-name templates from the iPhone Mirroring window.")
        Text("The game must already be on the support-selection screen — capture does not navigate or tap.")
    }
}
