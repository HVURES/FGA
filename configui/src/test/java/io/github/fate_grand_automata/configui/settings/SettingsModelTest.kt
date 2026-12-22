package io.github.fate_grand_automata.configui.settings

import io.github.fate_grand_automata.macos.prefs.SettingsStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class SettingsModelTest {
    @Test
    fun modelHasAllEighteenSettingsInThreeGroups() {
        assertEquals(18, SETTINGS.size)
        assertEquals(5, SETTINGS.count { it.group == SettingsGroup.TAP_AND_SWIPE })
        assertEquals(6, SETTINGS.count { it.group == SettingsGroup.WAITS_AND_PACING })
        assertEquals(7, SETTINGS.count { it.group == SettingsGroup.DETECTION_AND_SUPPORT })
    }

    @Test
    fun keysMatchJsonPrefsNames() {
        val keys = SETTINGS.map { it.key }.toSet()
        val expected = listOf(
            "holdMs", "clickDelay", "dragSteps", "dragStepDelayMs", "swipeMultiplier",
            "skillDelay", "waitBeforeTurn", "waitBeforeCards", "waitAfterOrderChange",
            "servantDetailsWait", "waitMultiplier", "minSimilarity", "stageCounterSimilarity",
            "npCardDetectionSimilarity", "npCardTypeSimilarity", "mlbSimilarity",
            "supportSwipesPerUpdate", "supportMaxUpdates",
        )
        assertTrue(keys.containsAll(expected))
    }

    @Test
    fun similarityDefaultsAreIntPercentagesNotFractions() {
        val minSim = SETTINGS.first { it.key == "minSimilarity" }
        assertEquals(80, minSim.default)
        assertTrue(minSim.isPercent)
    }

    @Test
    fun loadFallsBackToDefaultsAndClamps(@TempDir dir: File) {
        val store = SettingsStore(File(dir, "preferences.json"))
        val loaded = loadSettings(store)
        assertEquals(80, loaded["minSimilarity"])
        assertEquals(0, loaded["holdMs"])
    }

    @Test
    fun saveWritesIntPercentagesAndClampsOutOfRange(@TempDir dir: File) {
        val file = File(dir, "preferences.json")
        val store = SettingsStore(file)
        saveSettings(store, mapOf("minSimilarity" to 80, "holdMs" to 9999))
        val reread = SettingsStore(file)
        assertEquals(80, reread.getInt("minSimilarity", 0))
        assertEquals(500, reread.getInt("holdMs", 0))
    }

    @Test
    fun parseSettingFiltersNonDigitsClampsAndFallsBackToDefault() {
        val holdMs = SETTINGS.first { it.key == "holdMs" }
        val minSim = SETTINGS.first { it.key == "minSimilarity" }
        assertEquals(50, parseSetting(holdMs, "50"))
        assertEquals(500, parseSetting(holdMs, "9999"))
        assertEquals(0, parseSetting(holdMs, ""))
        assertEquals(50, parseSetting(holdMs, "5a0"))
        assertEquals(80, parseSetting(minSim, "80"))
        assertEquals(99, parseSetting(minSim, "200"))
    }

    @Test
    fun defaultSettingsDraftHoldsEveryKeyAtItsDefaultString() {
        val draft = defaultSettingsDraft()
        assertEquals(18, draft.size)
        assertEquals("0", draft["holdMs"])
        assertEquals("100", draft["swipeMultiplier"])
        assertEquals("80", draft["minSimilarity"])
        assertEquals("20", draft["supportMaxUpdates"])
    }
}
