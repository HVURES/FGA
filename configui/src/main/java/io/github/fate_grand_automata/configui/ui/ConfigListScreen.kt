package io.github.fate_grand_automata.configui.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.configui.ConfigRepository
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig

/**
 * The foundation list screen: every battle config with an active marker and
 * per-config actions — Edit, Set as active, Delete. Deleting the active config
 * or the last remaining config asks for confirmation first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigListScreen(repository: ConfigRepository, onEdit: (String) -> Unit, onOpenSettings: () -> Unit) {
    var configs by remember { mutableStateOf(repository.listConfigs()) }
    var pendingDelete by remember { mutableStateOf<IBattleConfig?>(null) }
    val activeId = repository.activeId()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FGA Battle Config") },
                actions = {
                    TextButton(onClick = onOpenSettings) { Text("Settings") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
        ) {
            Button(onClick = {
                val created = repository.createConfig("New config")
                onEdit(created.id)
            }) {
                Text("New")
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(configs, key = { it.id }) { config ->
                    ConfigRow(
                        config = config,
                        isActive = config.id == activeId,
                        onEdit = { onEdit(config.id) },
                        onActivate = {
                            repository.activateConfig(config.id)
                            configs = repository.listConfigs()
                        },
                        onDelete = {
                            if (config.id == activeId || configs.size == 1) {
                                pendingDelete = config
                            } else {
                                repository.deleteConfig(config.id)
                                configs = repository.listConfigs()
                            }
                        },
                    )
                }
            }
        }
    }

    pendingDelete?.let { config ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete \"${config.name}\"?") },
            text = {
                Text(
                    if (config.id == activeId) {
                        "This config is active for the current game server."
                    } else {
                        "This is the last remaining config."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    repository.deleteConfig(config.id)
                    pendingDelete = null
                    configs = repository.listConfigs()
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ConfigRow(
    config: IBattleConfig,
    isActive: Boolean,
    onEdit: () -> Unit,
    onActivate: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = config.name.ifBlank { "(unnamed)" },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (isActive) {
                    Text(
                        text = "ACTIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onEdit) { Text("Edit") }
                OutlinedButton(onClick = onActivate, enabled = !isActive) { Text("Set as active") }
                OutlinedButton(onClick = onDelete) { Text("Delete") }
            }
        }
    }
}
