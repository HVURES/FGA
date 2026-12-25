package io.github.fate_grand_automata.configui.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.configui.ConfigRepository
import io.github.fate_grand_automata.configui.run.AppleRow
import io.github.fate_grand_automata.configui.run.RunController
import io.github.fate_grand_automata.configui.run.RunProgress
import io.github.fate_grand_automata.configui.run.RunSettingsDraft
import io.github.fate_grand_automata.configui.run.RunUiState
import io.github.fate_grand_automata.scripts.enums.RefillResourceEnum
import javax.swing.Timer
import kotlin.time.Duration

/**
 * The Run tab: configure loop counts and AP refreshing for the active battle config, then
 * start / pause / unpause / stop the run and watch live progress. Two columns mirror the
 * Settings page and the Android battle screen — settings on the left, run control and status
 * on the right.
 *
 * The editable [RunSettingsDraft] lives in the app shell's state, hoisted there so switching
 * tabs keeps unsaved edits; it is loaded once from the shared prefs store and persisted to
 * preferences.json when the run starts (RunController.start), so the fresh component picks
 * the settings up. Settings edits are disabled while a run is active because they configure
 * the next run.
 *
 * Live stats need an explicit ticker: [RunController.progress] reads [BattleState] and is not
 * snapshot state, so a ~1000 ms Swing timer polls it while the run is live and writes the
 * result into Compose state. The timer is stopped as soon as the state leaves Running/Paused.
 * The Swing timer fires on the EDT (Compose Desktop windows are AWT-based), so the state
 * write needs no extra marshalling.
 */
@Composable
fun RunScreen(
    repository: ConfigRepository,
    runController: RunController,
    runState: MutableState<RunUiState>,
    runDraft: MutableState<RunSettingsDraft>,
) {
    var draft by runDraft
    var progress by remember { mutableStateOf<RunProgress?>(null) }

    val state = runState.value
    val runActive = state == RunUiState.Running || state == RunUiState.Paused
    val activeId = repository.activeId()
    val activeConfigName = repository.listConfigs().firstOrNull { it.id == activeId }?.name

    fun updateApple(type: RefillResourceEnum, transform: (AppleRow) -> AppleRow) {
        draft = draft.copy(apples = draft.apples + (type to transform(draft.apples.getValue(type))))
    }

    // Poll live progress while the run is live; stop the timer outside Running/Paused.
    DisposableEffect(runController, runActive) {
        val timer = if (runActive) {
            progress = runController.progress()
            Timer(1000) { progress = runController.progress() }.also { it.start() }
        } else {
            null
        }
        onDispose { timer?.stop() }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Active config", style = MaterialTheme.typography.labelLarge)
            if (activeId.isBlank()) {
                Text(
                    "No battle config selected. Pick one in the Battle Config tab to start a run.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = activeConfigName?.ifBlank { "(unnamed)" } ?: activeId,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }

            Text("Loop counts", style = MaterialTheme.typography.labelLarge)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Switch(
                    checked = draft.limitRunsEnabled,
                    onCheckedChange = { draft = draft.copy(limitRunsEnabled = it) },
                    enabled = !runActive,
                )
                Text("Limit the number of runs")
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Run limit")
                CountTextField(
                    value = draft.limitRuns,
                    enabled = !runActive,
                    onValueChange = { draft = draft.copy(limitRuns = it) },
                )
            }

            Text("AP refresh", style = MaterialTheme.typography.labelLarge)
            RefillResourceEnum.entries.forEach { type ->
                key(type) {
                    AppleRefillRow(
                        type = type,
                        row = draft.apples.getValue(type),
                        enabled = !runActive,
                        onCheckedChange = { checked -> updateApple(type) { it.copy(checked = checked) } },
                        onCountChange = { count -> updateApple(type) { it.copy(count = count) } },
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Switch(
                    checked = draft.waitForAPRegen,
                    onCheckedChange = { draft = draft.copy(waitForAPRegen = it) },
                    enabled = !runActive,
                )
                Text("Wait for AP regeneration when out of AP")
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Run control", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { runController.start(draft) },
                    enabled = activeId.isNotBlank() && !runActive,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Start")
                        Text("Start")
                    }
                }
                Button(
                    onClick = {
                        if (state == RunUiState.Paused) runController.resume() else runController.pause()
                    },
                    enabled = state == RunUiState.Running || state == RunUiState.Paused,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state == RunUiState.Paused) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Unpause")
                            Text("Unpause")
                        } else {
                            Icon(RunIcons.Pause, contentDescription = "Pause")
                            Text("Pause")
                        }
                    }
                }
                Button(
                    onClick = { runController.stop() },
                    enabled = runActive,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(RunIcons.Stop, contentDescription = "Stop")
                        Text("Stop")
                    }
                }
            }

            Text("Status", style = MaterialTheme.typography.labelLarge)
            RunStatusPanel(state = state, progress = progress)
        }
    }
}

@Composable
private fun CountTextField(value: Int, enabled: Boolean, onValueChange: (Int) -> Unit) {
    OutlinedTextField(
        value = value.toString(),
        onValueChange = { input -> onValueChange(input.filter { it.isDigit() }.toIntOrNull() ?: 0) },
        modifier = Modifier.width(100.dp),
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun AppleRefillRow(
    type: RefillResourceEnum,
    row: AppleRow,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onCountChange: (Int) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked = row.checked, onCheckedChange = onCheckedChange, enabled = enabled)
        Text(type.name, modifier = Modifier.width(72.dp))
        CountTextField(value = row.count, enabled = enabled, onValueChange = onCountChange)
    }
}

@Composable
private fun RunStatusPanel(state: RunUiState, progress: RunProgress?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (state) {
            RunUiState.Idle -> Text("No run active. Press Start to run the active battle config.")

            RunUiState.Running -> {
                Text("Running", style = MaterialTheme.typography.bodyLarge)
                LiveStats(progress)
            }

            RunUiState.Paused -> {
                Text("Paused", style = MaterialTheme.typography.bodyLarge)
                LiveStats(progress)
            }

            is RunUiState.Finished -> {
                Text("Run finished: ${state.reasonText}", style = MaterialTheme.typography.bodyLarge)
                ExitSummary(state)
            }

            is RunUiState.Failed -> Text(
                "Run failed: ${state.message}",
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun LiveStats(progress: RunProgress?) {
    if (progress == null) {
        Text("Reading progress...")
    } else {
        Text("Runs completed: ${progress.runs}")
        Text("Elapsed: ${formatElapsed(progress.elapsed)}")
    }
}

@Composable
private fun ExitSummary(finished: RunUiState.Finished) {
    val exit = finished.state
    val materials = exit.materials
    val materialsText =
        if (materials.isEmpty()) "none" else materials.entries.joinToString { "${it.key} x${it.value}" }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Runs: ${exit.timesRan}")
        if (exit.runLimit != null) {
            Text("Run limit: ${exit.runLimit}")
        }
        Text("Apples refilled: ${exit.timesRefilled} / ${exit.refillLimit}")
        Text("Craft essences dropped: ${exit.ceDropCount}")
        Text("Materials: $materialsText")
        Text("Withdraws: ${exit.withdrawCount}")
        Text(
            "Turns per run: min ${exit.minTurnsPerRun}, avg ${"%.1f".format(exit.averageTurnsPerRun)}, " +
                "max ${exit.maxTurnsPerRun}",
        )
        Text("Total time: ${formatElapsed(exit.totalTime)}")
        Text("Average time per run: ${formatElapsed(exit.averageTimePerRun)}")
    }
}

private fun formatElapsed(duration: Duration): String {
    val totalSeconds = duration.inWholeSeconds
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
