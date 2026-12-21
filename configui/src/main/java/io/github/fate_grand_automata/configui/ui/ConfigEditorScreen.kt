package io.github.fate_grand_automata.configui.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.configui.ConfigRepository
import io.github.fate_grand_automata.configui.SkillCommandValidation
import io.github.fate_grand_automata.configui.SkillCommandValidator
import io.github.fate_grand_automata.scripts.enums.SupportSelectionModeEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand

/**
 * Editor screen mimicking the Android BattleConfigScreen cards: Name / Command /
 * Support / Party, plus Save. Save is blocked while the skill command is invalid
 * or the party is out of range (Review Focus #1 and #5).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigEditorScreen(repository: ConfigRepository, configId: String, onBack: () -> Unit) {
    val config = remember(configId) { repository.listConfigs().firstOrNull { it.id == configId } }

    if (config == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Config not found — it may have been deleted.", style = MaterialTheme.typography.titleMedium)
            Button(onClick = onBack) { Text("Back") }
        }
        return
    }

    var name by remember { mutableStateOf(config.name) }
    var skillCommand by remember { mutableStateOf(config.skillCommand) }
    var partyText by remember { mutableStateOf(config.party.toString()) }
    var selectionMode by remember { mutableStateOf(config.support.selectionMode) }
    var servantsText by remember { mutableStateOf(config.support.preferredServants.joinToString("\n")) }
    var cesText by remember { mutableStateOf(config.support.preferredCEs.joinToString("\n")) }

    var showSkillMaker by remember { mutableStateOf(false) }

    // The skill-maker builder replaces the editor body in place. The draft state
    // above is tied to this composition position, so unsaved edits survive the toggle.
    if (showSkillMaker) {
        SkillMakerScreen(
            initialCommand = skillCommand,
            onDone = { skillCommand = it; showSkillMaker = false },
            onCancel = { showSkillMaker = false },
        )
        return
    }

    val validation = remember(skillCommand) { SkillCommandValidator.validate(skillCommand) }
    val summary = remember(skillCommand, validation) {
        if (validation is SkillCommandValidation.Valid) {
            val parsed = AutoSkillCommand.parse(skillCommand)
            val turns = parsed.stages.sumOf { it.size }
            val actions = parsed.stages.sumOf { wave -> wave.sumOf { it.size } }
            "${parsed.stages.size} waves, $turns turns, $actions actions"
        } else {
            null
        }
    }

    // Party: -1 = use the in-game party; otherwise a 0-based slot
    // (the Android picker offers 0..14).
    val partyInt = partyText.trim().toIntOrNull()
    val partyValid = partyInt != null && (partyInt == -1 || partyInt in 0..14)
    val canSave = validation is SkillCommandValidation.Valid && partyValid

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(name.ifBlank { "Edit config" }) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Name", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Config name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Skill command", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = skillCommand,
                        onValueChange = { skillCommand = it },
                        label = { Text("Order of operations") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                    )
                    TextButton(onClick = { showSkillMaker = true }) { Text("Build visually") }
                    when (validation) {
                        is SkillCommandValidation.Valid -> {
                            Text("Valid", color = MaterialTheme.colorScheme.primary)
                            summary?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }

                        is SkillCommandValidation.Invalid -> {
                            Text(validation.message, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Support", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SupportSelectionModeEnum.entries.forEach { mode ->
                            FilterChip(
                                selected = selectionMode == mode,
                                onClick = { selectionMode = mode },
                                label = { Text(mode.name) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = servantsText,
                        onValueChange = { servantsText = it },
                        label = { Text("Preferred servants (one per line)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                    OutlinedTextField(
                        value = cesText,
                        onValueChange = { cesText = it },
                        label = { Text("Preferred craft essences (one per line)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Party", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = partyText,
                        onValueChange = { partyText = it },
                        label = { Text("-1 = use the in-game party; 0-14 = a saved party") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    if (!partyValid) {
                        Text("Party must be -1 or 0-14", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Button(
                onClick = {
                    repository.setName(configId, name)
                    repository.setSkillCommand(configId, skillCommand)
                    partyInt?.let { repository.setParty(configId, it) }
                    repository.setSupport(
                        configId,
                        selectionMode,
                        servantsText.lines().map { it.trim() }.filter { it.isNotEmpty() },
                        cesText.lines().map { it.trim() }.filter { it.isNotEmpty() },
                    )
                    onBack()
                },
                enabled = canSave,
            ) {
                Text("Save")
            }
        }
    }
}
