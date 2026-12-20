package io.github.fate_grand_automata.macos.prefs

import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.scripts.enums.GameServers
import io.github.fate_grand_automata.scripts.enums.ScriptModeEnum
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * JSON preferences store: defaults, persistence, hand-edited type coercion and
 * corrupt-file resilience. File-backed, so it runs anywhere.
 */
class JsonPrefsTest {
    @Test
    fun defaultsMatchAndroidCore(@TempDir dir: File) {
        val prefs = JsonPrefs(MirrorConfig(dataDir = dir))

        assertEquals(ScriptModeEnum.Battle, prefs.scriptMode)
        assertEquals(0.85, prefs.stageCounterSimilarity)
        assertEquals(0.8, prefs.platformPrefs.minSimilarity)
        assertEquals(0.8, prefs.npCardDetectionSimilarity)
        assertEquals(500, prefs.skillDelay.inWholeMilliseconds)
        assertEquals(1, prefs.limitFP)
        assertFalse(prefs.storySkip)
        assertFalse(prefs.isOnboardingRequired())
        assertEquals(listOf(GameServers.default), prefs.showGameServers)
    }

    @Test
    fun scriptModeRoundTrips(@TempDir dir: File) {
        val config = MirrorConfig(dataDir = dir)
        JsonPrefs(config).scriptMode = ScriptModeEnum.Lottery

        assertEquals(ScriptModeEnum.Lottery, JsonPrefs(config).scriptMode)
    }

    @Test
    fun handEditedTypesAreCoerced(@TempDir dir: File) {
        val config = MirrorConfig(dataDir = dir)
        config.preferencesFile.writeText(
            """
            {
              "scriptMode": "FP",
              "stageCounterSimilarity": "80",
              "storySkip": "true",
              "hidePlayButton": "true"
            }
            """.trimIndent(),
        )

        val prefs = JsonPrefs(config)
        assertEquals(ScriptModeEnum.FP, prefs.scriptMode)
        assertEquals(0.8, prefs.stageCounterSimilarity)
        assertTrue(prefs.storySkip)
        assertTrue(prefs.hidePlayButton)
    }

    @Test
    fun corruptFileStartsFresh(@TempDir dir: File) {
        val config = MirrorConfig(dataDir = dir)
        config.preferencesFile.writeText("{ this is not json")

        val prefs = JsonPrefs(config)
        assertEquals(ScriptModeEnum.Battle, prefs.scriptMode)
        assertEquals(0.85, prefs.stageCounterSimilarity)
    }

    @Test
    fun battleConfigLifecycle(@TempDir dir: File) {
        val config = MirrorConfig(dataDir = dir)
        val prefs = JsonPrefs(config)

        prefs.forBattleConfig("a").name = "Alpha"
        prefs.addBattleConfig("b").name = "Beta"

        assertEquals(listOf("Alpha", "Beta"), prefs.battleConfigs.map { it.name })

        prefs.selectedBattleConfig = prefs.forBattleConfig("a")

        val reloaded = JsonPrefs(config)
        assertEquals("a", reloaded.selectedBattleConfig.id)

        reloaded.removeBattleConfig("a")
        assertEquals(1, reloaded.battleConfigs.size)
        assertEquals("", reloaded.selectedBattleConfig.id)
    }

    @Test
    fun perServerPrefsRoundTrip(@TempDir dir: File) {
        val config = MirrorConfig(dataDir = dir)
        val server = GameServers.default

        val prefs = JsonPrefs(config)
        prefs.getPerServerConfigPref(server).limitRuns = 5
        prefs.getPerServerConfigPref(server).shouldLimitRuns = true

        val reloaded = JsonPrefs(config)
        val serverPrefs = reloaded.getPerServerConfigPref(server)
        assertEquals(5, serverPrefs.limitRuns)
        assertTrue(serverPrefs.shouldLimitRuns)
    }

    @Test
    fun battleConfigSupportNestingReadsFromDocument(@TempDir dir: File) {
        val config = MirrorConfig(dataDir = dir)
        config.preferencesFile.writeText(
            """{"battleConfigs": [{"id": "x", "support": {"mlb": true, "friendNames": ["Friend A"]}}]}""",
        )

        val support = JsonPrefs(config).forBattleConfig("x").support
        assertTrue(support.mlb)
        assertEquals(listOf("Friend A"), support.friendNames)
    }
}