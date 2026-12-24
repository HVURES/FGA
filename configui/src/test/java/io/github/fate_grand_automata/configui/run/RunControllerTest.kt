package io.github.fate_grand_automata.configui.run

import androidx.compose.runtime.mutableStateOf
import io.github.fate_grand_automata.configui.ConfigRepository
import io.github.fate_grand_automata.host.HostComponent
import io.github.fate_grand_automata.macos.bridge.MirrorSessionError
import io.github.fate_grand_automata.macos.bridge.MirrorWindowException
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.prefs.JsonPrefs
import io.github.fate_grand_automata.macos.prefs.SettingsStore
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration

class RunControllerTest {
    private fun withActiveConfig(dir: File): File {
        val repo = ConfigRepository(JsonPrefs(MirrorConfig(dataDir = dir)))
        repo.activateConfig(repo.createConfig("Quest").id)
        return dir
    }

    private fun dummyExitState() = AutoBattle.ExitState(
        timesRan = 0, runLimit = null, timesRefilled = 0, refillLimit = 0, ceDropCount = 0,
        materials = emptyMap(), withdrawCount = 0, totalTime = Duration.ZERO,
        averageTimePerRun = Duration.ZERO, minTurnsPerRun = 0, maxTurnsPerRun = 0,
        averageTurnsPerRun = 0.0,
    )

    @Test
    fun startWithoutAnActiveConfigFails(@TempDir dir: File) {
        val state = mutableStateOf<RunUiState>(RunUiState.Idle)
        val controller = object : RunController(dir, state) {
            override fun ensureSessionOk() {}
        }
        controller.start(defaultRunDraft())
        assertTrue(state.value is RunUiState.Failed)
    }

    @Test
    fun sessionErrorSurfacesFailed(@TempDir dir: File) {
        withActiveConfig(dir)
        val state = mutableStateOf<RunUiState>(RunUiState.Idle)
        val controller = object : RunController(dir, state) {
            override fun ensureSessionOk() = throw MirrorSessionError("session dropped")
        }
        controller.start(defaultRunDraft())
        val result = state.value
        assertTrue(result is RunUiState.Failed)
        assertEquals("session dropped", result.message)
    }

    @Test
    fun componentBuildFailureSurfacesFailed(@TempDir dir: File) {
        withActiveConfig(dir)
        val state = mutableStateOf<RunUiState>(RunUiState.Idle)
        val controller = object : RunController(dir, state) {
            override fun ensureSessionOk() {}
            override fun buildComponent(): HostComponent = throw MirrorWindowException("no mirroring window")
        }
        controller.start(defaultRunDraft())
        val result = state.value
        assertTrue(result is RunUiState.Failed)
        assertEquals("no mirroring window", result.message)
    }

    @Test
    fun gestureConfigAppliesStoredHoldMs(@TempDir dir: File) {
        SettingsStore(File(dir, "preferences.json")).setInt("holdMs", 20)
        val controller = RunController(dir, mutableStateOf<RunUiState>(RunUiState.Idle))
        assertEquals(20, controller.gestureConfig().holdMs)
    }

    @Test
    fun gestureConfigFallsBackToDefaultWhenPrefsAbsent(@TempDir dir: File) {
        val controller = RunController(dir, mutableStateOf<RunUiState>(RunUiState.Idle))
        assertEquals(0, controller.gestureConfig().holdMs)
    }

    @Test
    fun battleExitReasonsMapToReadableText() {
        assertEquals("stopped", battleExitReasonText(AutoBattle.ExitReason.Abort))
        assertTrue(battleExitReasonText(AutoBattle.ExitReason.APRanOut).isNotBlank())
        assertTrue(battleExitReasonText(AutoBattle.ExitReason.LimitRuns(3)).contains("3"))
    }

    @Test
    fun battleExitReasonTextSurfacesTheCrashCause() {
        val unexpectedText = battleExitReasonText(AutoBattle.ExitReason.Unexpected(Exception("boom")))
        val parseErrorText =
            battleExitReasonText(AutoBattle.ExitReason.SkillCommandParseError(Exception("parse boom")))
        assertTrue(unexpectedText.contains("boom"))
        assertTrue(parseErrorText.contains("parse boom"))
    }

    @Test
    fun mapExitWrapsABattleExitAsFinished() {
        val result = mapExit(AutoBattle.ExitException(AutoBattle.ExitReason.Abort, dummyExitState()))
        assertTrue(result is RunUiState.Finished)
        assertEquals("stopped", result.reasonText)
    }
}
