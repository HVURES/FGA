package io.github.fate_grand_automata.configui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.github.fate_grand_automata.configui.ui.ConfigEditorScreen
import io.github.fate_grand_automata.configui.ui.ConfigListScreen
import io.github.fate_grand_automata.configui.ui.SettingsScreen
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.prefs.JsonPrefs
import java.io.File

/** Which screen is showing. */
private sealed interface Screen {
    data object List : Screen
    data class Editor(val configId: String) : Screen
    data object Settings : Screen
}

fun main(args: Array<String>) = application {
    // The data directory (where preferences.json lives) is supplied at launch —
    // never a hardcoded home path. Usage: FGAConfig <dataDir>
    val dataDir = args.getOrNull(0)?.let(::File)
    Window(onCloseRequest = { exitApplication() }, title = "FGA Battle Config") {
        MaterialTheme {
            if (dataDir == null) {
                MissingDataDirNotice()
            } else {
                val repository = remember { ConfigRepository(JsonPrefs(MirrorConfig(dataDir = dataDir))) }
                AppShell(repository, dataDir)
            }
        }
    }
}

@Composable
private fun AppShell(repository: ConfigRepository, dataDir: File) {
    var screen by remember { mutableStateOf<Screen>(Screen.List) }
    when (val current = screen) {
        is Screen.List -> ConfigListScreen(
            repository = repository,
            onEdit = { id -> screen = Screen.Editor(id) },
            onOpenSettings = { screen = Screen.Settings },
        )

        is Screen.Editor -> ConfigEditorScreen(
            repository = repository,
            configId = current.configId,
            onBack = { screen = Screen.List },
        )

        is Screen.Settings -> SettingsScreen(
            dataDir = dataDir,
            onBack = { screen = Screen.List },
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
