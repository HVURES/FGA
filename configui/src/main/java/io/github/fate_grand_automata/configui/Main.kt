package io.github.fate_grand_automata.configui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.github.fate_grand_automata.configui.run.RunController
import io.github.fate_grand_automata.configui.run.RunUiState
import io.github.fate_grand_automata.configui.run.loadRunSettings
import io.github.fate_grand_automata.configui.support.CaptureUiState
import io.github.fate_grand_automata.configui.support.SupportCapture
import io.github.fate_grand_automata.configui.ui.ConfigEditorScreen
import io.github.fate_grand_automata.configui.ui.ConfigListScreen
import io.github.fate_grand_automata.configui.ui.RunScreen
import io.github.fate_grand_automata.configui.ui.SettingsScreen
import io.github.fate_grand_automata.configui.ui.SupportBuilderScreen
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.prefs.JsonPrefs
import java.io.File

/** The Battle Config tab's internal navigation: the config list or one config's editor. */
private sealed interface BattleScreen {
    data object List : BattleScreen
    data class Editor(val configId: String) : BattleScreen
}

fun main(args: Array<String>) = application {
    // The data directory (where preferences.json lives) is supplied at launch —
    // never a hardcoded home path. Usage: FGAConfig <dataDir>
    val dataDir = args.getOrNull(0)?.let(::File)
    // Diagnostic capture for the 2-NP selection bug: route the script log (FINE) and the
    // gesture tap trace to <dataDir>/fga-diagnostic.log, since `open -a` captures no stderr.
    if (dataDir != null) {
        DiagnosticLogging.enable(dataDir)
    }
    Window(onCloseRequest = { exitApplication() }, title = "FGA Battle Config") {
        MaterialTheme {
            if (dataDir == null) {
                MissingDataDirNotice()
            } else {
                val prefs = remember(dataDir) { JsonPrefs(MirrorConfig(dataDir = dataDir)) }
                val repository = remember { ConfigRepository(prefs) }
                AppShell(repository, prefs, dataDir)
            }
        }
    }
}

/**
 * Top-level tab shell: Battle Config, Support Builder, and the Run tab.
 * Settings lives in the app chrome (top bar), not a tab, so it is reachable from
 * every tab. The Battle Config tab keeps its internal list-to-editor navigation,
 * hoisted here so switching tabs does not reset it. The Run tab's settings draft is
 * hoisted here too, so switching tabs does not discard unsaved edits.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppShell(repository: ConfigRepository, prefs: JsonPrefs, dataDir: File) {
    var activeTab by remember { mutableStateOf(0) }
    var settingsOpen by remember { mutableStateOf(false) }
    var battleScreen by remember { mutableStateOf<BattleScreen>(BattleScreen.List) }
    val captureState = remember { mutableStateOf<CaptureUiState>(CaptureUiState.Idle) }
    val capture = remember { SupportCapture(dataDir, captureState) }

    // Stop an in-flight capture when the window closes: the script thread is
    // non-daemon, so exitApplication() alone would leave the JVM alive until it
    // finishes. ONE component is reused for the window's life (see SupportCapture).
    DisposableEffect(capture) {
        onDispose { capture.stop() }
    }

    val runState = remember { mutableStateOf<RunUiState>(RunUiState.Idle) }
    val runController = remember { RunController(dataDir, runState) }
    // Hoisted so tab switches keep unsaved Run settings edits. Loaded once, so after a
    // limited run decrements limitRuns in preferences.json the tab keeps showing the
    // configured value; Start persists the draft back to preferences.json.
    val runDraft = remember { mutableStateOf(loadRunSettings(prefs)) }

    // Stop an in-flight run when the window closes: EntryPoint.run() spawns a
    // non-daemon thread, so exitApplication() alone would leave the JVM alive.
    DisposableEffect(runController) {
        onDispose { runController.stop() }
    }

    if (settingsOpen) {
        SettingsScreen(dataDir = dataDir, onBack = { settingsOpen = false })
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FGA Battle Config") },
                actions = {
                    TextButton(onClick = { settingsOpen = true }) { Text("Settings") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }) {
                    Text("Battle Config", modifier = Modifier.padding(vertical = 12.dp))
                }
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }) {
                    Text("Support Builder", modifier = Modifier.padding(vertical = 12.dp))
                }
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }) {
                    Text("Run", modifier = Modifier.padding(vertical = 12.dp))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when (activeTab) {
                    0 -> BattleConfigTab(repository, battleScreen, onNavigate = { battleScreen = it })

                    1 -> SupportBuilderScreen(
                        dataDir = dataDir,
                        capture = capture,
                        captureState = captureState,
                    )

                    2 -> RunScreen(
                        repository = repository,
                        runController = runController,
                        runState = runState,
                        runDraft = runDraft,
                    )
                }
            }
        }
    }
}

@Composable
private fun BattleConfigTab(repository: ConfigRepository, screen: BattleScreen, onNavigate: (BattleScreen) -> Unit) {
    when (val current = screen) {
        is BattleScreen.List -> ConfigListScreen(
            repository = repository,
            onEdit = { id -> onNavigate(BattleScreen.Editor(id)) },
        )

        is BattleScreen.Editor -> ConfigEditorScreen(
            repository = repository,
            configId = current.configId,
            onBack = { onNavigate(BattleScreen.List) },
        )
    }
}

@Composable
private fun MissingDataDirNotice() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("FGA Battle Config needs the host's data directory.", style = MaterialTheme.typography.titleMedium)
        Text("Launch as: FGAConfig <dataDir>  (the folder containing preferences.json)")
    }
}
