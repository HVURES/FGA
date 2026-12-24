package io.github.fate_grand_automata.configui.run

import androidx.compose.runtime.MutableState
import io.github.fate_grand_automata.configui.DiagnosticLogging
import io.github.fate_grand_automata.host.DaggerHostComponent
import io.github.fate_grand_automata.host.HostComponent
import io.github.fate_grand_automata.macos.bridge.MirrorWatchdog
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.prefs.JsonPrefs
import io.github.fate_grand_automata.macos.prefs.SettingsStore
import io.github.fate_grand_automata.macos.prefs.withGesturePrefs
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.models.battle.BattleState
import io.github.lib_automata.ColorManager
import io.github.lib_automata.ExitManager
import java.awt.EventQueue
import java.io.File
import kotlin.concurrent.thread
import kotlin.time.Duration

/** UI state of the Run tab's in-process battle lifecycle. */
sealed interface RunUiState {
    data object Idle : RunUiState
    data object Running : RunUiState
    data object Paused : RunUiState
    data class Finished(val reasonText: String, val state: AutoBattle.ExitState) : RunUiState
    data class Failed(val message: String) : RunUiState
}

/** Live progress of a run, read from [BattleState] for the status panel. */
data class RunProgress(val runs: Int, val elapsed: Duration)

/**
 * Runs the active battle config in-process with pause/stop control and reports its outcome as a
 * [RunUiState].
 *
 * Follows the Support Builder's resident-run pattern (SupportCapture): [start] builds a fresh
 * Dagger component and [AutoBattle.run] spawns the script thread and returns immediately, so the
 * UI thread never blocks. The exit listener fires on the script thread, so every state update is
 * marshalled onto the EDT with [EventQueue.invokeLater]. A fresh component is built per Start:
 * the active config, window geometry and a clean [BattleState] are then all fresh, so a reused
 * component cannot miss a settings change or carry stale run counters.
 *
 * [pause], [resume] and [stop] route through the component's [ExitManager] and are dispatched off
 * the EDT: pause/resume are runBlocking mutex operations. resume() is only valid while paused -
 * Mutex.unlock() on an unlocked mutex throws IllegalStateException. Stop-while-paused is safe: the
 * scope cancel unblocks the pending pause lock.
 */
open class RunController(private val dataDir: File, private val state: MutableState<RunUiState>) {
    private var exitManager: ExitManager? = null
    private var battleState: BattleState? = null

    /**
     * Starts the active battle config. Without a selected battle config it fails immediately,
     * with no native calls: the run resolves its config through selectedAutoSkillKey. Starting
     * while a run is live is ignored: a second start must not spawn a competing script thread.
     */
    fun start(draft: RunSettingsDraft) {
        if (state.value == RunUiState.Running || state.value == RunUiState.Paused) return
        val prefs = JsonPrefs(MirrorConfig(dataDir = dataDir))
        if (prefs.selectedServerConfigPref.selectedAutoSkillKey.isBlank()) {
            state.value = RunUiState.Failed("Select a battle config in the Battle Config tab first.")
            return
        }

        state.value = RunUiState.Running

        val battle = resolveRun(prefs, draft) ?: return
        DiagnosticLogging.reportScriptMessagesLevel()
        battle.run()
    }

    /** Suspends the run between actions; the script's next checkpoint blocks until resumed. */
    fun pause() {
        if (state.value != RunUiState.Running) return
        val manager = exitManager ?: return
        thread(start = true) { manager.pause() }
        state.value = RunUiState.Paused
    }

    /** Resumes a paused run; a no-op unless the run is currently paused. */
    fun resume() {
        if (state.value != RunUiState.Paused) {
            return
        }
        val manager = exitManager ?: return
        thread(start = true) { manager.resume() }
        state.value = RunUiState.Running
    }

    /** Requests exit; the exit listener drives the Finished state. Safe while paused. */
    fun stop() {
        val manager = exitManager ?: return
        thread(start = true) { manager.exit() }
    }

    /** Live runs/elapsed for the status panel; null when there is no run. */
    fun progress(): RunProgress? {
        val battle = battleState ?: return null
        return RunProgress(runs = battle.runs, elapsed = battle.totalBattleTime)
    }

    /** Gesture config with the settings-page values (holdMs, dragSteps, dragStepDelayMs) applied. */
    internal fun gestureConfig(): MirrorConfig {
        val base = MirrorConfig(dataDir = dataDir)
        return base.withGesturePrefs(SettingsStore(base.preferencesFile))
    }

    private fun resolveRun(prefs: JsonPrefs, draft: RunSettingsDraft): AutoBattle? =
        runCatching { buildRun(prefs, draft) }.getOrElse { error ->
            state.value = RunUiState.Failed(error.message ?: "run failed")
            null
        }

    /**
     * Gates on the mirroring session, persists the run settings, builds a fresh component and
     * wires the exit listener, then returns the [AutoBattle] entry point. Dagger resolves the
     * injection chain eagerly, so a missing Mirroring window throws MirrorWindowException here,
     * before any script thread starts; resolveRun surfaces it as a Failed state instead of
     * leaving the UI stuck at Running.
     */
    private fun buildRun(prefs: JsonPrefs, draft: RunSettingsDraft): AutoBattle {
        ensureSessionOk()
        saveRunSettings(prefs, draft)

        val component = buildComponent()
        exitManager = component.exitManager()
        battleState = component.battleState()

        val battle = component.autoBattle()
        battle.scriptExitListener = { exception ->
            val result = mapExit(exception)
            EventQueue.invokeLater { state.value = result }
        }
        return battle
    }

    /**
     * Builds the component for this run. Open so a test can simulate a build failure without a
     * live iPhone Mirroring window.
     */
    protected open fun buildComponent(): HostComponent = DaggerHostComponent.builder()
        .config(gestureConfig())
        .colorManager(ColorManager())
        .build()

    /**
     * Verifies the mirroring session is usable before any native run setup, mirroring the host's
     * pre-run watchdog gate. Open so a test can simulate the failure.
     */
    protected open fun ensureSessionOk() {
        MirrorWatchdog.create(MirrorConfig(dataDir = dataDir)).ensureOk()
    }
}

/**
 * Maps an [AutoBattle.ExitReason] to readable UI text for the exit summary. Exhaustive over all
 * 17 sealed members - a new reason fails the build here instead of crashing the summary.
 */
fun battleExitReasonText(reason: AutoBattle.ExitReason): String = when (reason) {
    AutoBattle.ExitReason.Abort -> "stopped"
    is AutoBattle.ExitReason.Unexpected -> withCauseMessage("unexpected error", reason)
    AutoBattle.ExitReason.CEGet -> "stopped after a craft essence drop"
    is AutoBattle.ExitReason.LimitCEs -> "reached the craft essence limit of ${reason.count}"
    AutoBattle.ExitReason.FirstClearRewards -> "stopped after first-clear rewards"
    is AutoBattle.ExitReason.LimitMaterials -> "reached the material limit of ${reason.count}"
    AutoBattle.ExitReason.WithdrawDisabled -> "withdraw is disabled"
    AutoBattle.ExitReason.APRanOut -> "ran out of AP"
    AutoBattle.ExitReason.InventoryFull -> "inventory is full"
    is AutoBattle.ExitReason.LimitRuns -> "finished the limit of ${reason.count} runs"
    AutoBattle.ExitReason.SupportSelectionManual -> "support selection is set to manual"
    AutoBattle.ExitReason.SupportSelectionPreferredNotSet -> "preferred support is not set"
    is AutoBattle.ExitReason.SkillCommandParseError -> withCauseMessage("skill command parse error", reason)
    is AutoBattle.ExitReason.CardPriorityParseError -> "card priority parse error: ${reason.msg}"
    AutoBattle.ExitReason.Paused -> "stopped while paused"
    AutoBattle.ExitReason.StopAfterThisRun -> "stopped after this run"
    AutoBattle.ExitReason.OutOfCommandSpells -> "out of command spells"
}

/** Appends the crash cause's message to [base] when one is available, e.g. "unexpected error: boom". */
private fun withCauseMessage(base: String, reason: AutoBattle.ExitReason): String {
    val message = reason.cause?.message
    return if (message.isNullOrBlank()) base else "$base: $message"
}

/** Maps a script-thread exception to the terminal [RunUiState]: a battle exit is Finished. */
fun mapExit(exception: Throwable): RunUiState = when (exception) {
    is AutoBattle.ExitException ->
        RunUiState.Finished(battleExitReasonText(exception.reason), exception.state)

    else -> RunUiState.Failed(exception.message ?: "run failed")
}
