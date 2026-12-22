package io.github.fate_grand_automata.configui.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.configui.settings.SETTINGS
import io.github.fate_grand_automata.configui.settings.SettingDescriptor
import io.github.fate_grand_automata.configui.settings.SettingsGroup
import io.github.fate_grand_automata.configui.settings.defaultSettingsDraft
import io.github.fate_grand_automata.configui.settings.loadSettings
import io.github.fate_grand_automata.configui.settings.parseSetting
import io.github.fate_grand_automata.configui.settings.saveSettings
import io.github.fate_grand_automata.macos.prefs.SettingsStore
import java.io.File

/**
 * Desktop port of Android's FineTune: 18 timing/pacing/detection knobs across three
 * tabs. The draft is one screen-level map initialized once from the saved settings, so
 * switching tabs never resets unsaved edits (Review Focus #6). Each row is a two-column
 * name/parameter pair; the entry box accepts only digits and the unit stays in the label
 * (Review Focus #5).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(dataDir: File, onBack: () -> Unit) {
    val store = remember { SettingsStore(File(dataDir, "preferences.json")) }
    var draft by remember { mutableStateOf(loadSettings(store).mapValues { it.value.toString() }) }
    var selectedTab by remember { mutableStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                SettingsGroup.entries.forEachIndexed { index, group ->
                    Tab(selected = selectedTab == index, onClick = { selectedTab = index }) {
                        Text(group.label, modifier = Modifier.padding(vertical = 12.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val group = SettingsGroup.entries[selectedTab]
                SETTINGS.filter { it.group == group }.forEach { descriptor ->
                    SettingRow(
                        descriptor = descriptor,
                        value = draft[descriptor.key].orEmpty(),
                        onValueChange = { newValue ->
                            draft = draft + (descriptor.key to newValue.filter { ch -> ch.isDigit() })
                        },
                        onReset = {
                            draft = draft + (descriptor.key to descriptor.default.toString())
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = {
                    val values = SETTINGS.associate { it.key to parseSetting(it, draft[it.key].orEmpty()) }
                    saveSettings(store, values)
                    draft = values.mapValues { it.value.toString() }
                }) {
                    Text("Save")
                }
                TextButton(onClick = { draft = defaultSettingsDraft() }) {
                    Text("Reset all defaults")
                }
                Text(
                    text = "Changes apply on the next host restart.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun SettingRow(
    descriptor: SettingDescriptor,
    value: String,
    onValueChange: (String) -> Unit,
    onReset: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = descriptor.label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.width(140.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            TextButton(onClick = onReset) {
                Text("Reset")
            }
        }
        Text(
            text = "Range ${descriptor.min}-${descriptor.max}, default ${descriptor.default}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
