package io.github.fate_grand_automata.macos.prefs

import io.github.fate_grand_automata.macos.config.MirrorConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class SettingsStoreTest {
    @Test
    fun settingsRoundTrip(@TempDir dir: File) {
        val store = SettingsStore(File(dir, "preferences.json"))
        store.setInt("holdMs", 50)
        assertEquals(50, store.getInt("holdMs", 0))
    }

    @Test
    fun missingFileFallsBackToDefaults(@TempDir dir: File) {
        val store = SettingsStore(File(dir, "preferences.json")) // file does not exist
        assertEquals(0, store.getInt("holdMs", 0))
        assertEquals(80, store.getInt("minSimilarity", 80))
    }

    @Test
    fun gestureParamsFallBackToHostConfigWhenAbsent(@TempDir dir: File) {
        val host = MirrorConfig(dataDir = dir, holdMs = 0, dragSteps = 10, dragStepDelayMs = 15)
        val store = SettingsStore(File(dir, "preferences.json")) // absent keys
        val cfg = host.withGesturePrefs(store)
        assertEquals(0, cfg.holdMs)
        assertEquals(10, cfg.dragSteps)
        assertEquals(15L, cfg.dragStepDelayMs)
    }

    @Test
    fun preferencesOverrideHostConfig(@TempDir dir: File) {
        val host = MirrorConfig(dataDir = dir, holdMs = 0, dragSteps = 10, dragStepDelayMs = 15)
        val store = SettingsStore(File(dir, "preferences.json"))
        store.setInt("holdMs", 50)
        store.setInt("dragSteps", 20)
        store.setInt("dragStepDelayMs", 25)
        val cfg = host.withGesturePrefs(store)
        assertEquals(50, cfg.holdMs)
        assertEquals(20, cfg.dragSteps)
        assertEquals(25L, cfg.dragStepDelayMs)
    }

    @Test
    fun savedSettingsSurviveABattleConfigWrite(@TempDir dir: File) {
        val file = File(dir, "preferences.json")
        val prefs = JsonPrefs(MirrorConfig(dataDir = dir))
        val store = SettingsStore(file)
        store.setInt("holdMs", 50)
        prefs.forBattleConfig("cfg1").name = "My Config"
        val reread = JsonDocument(file)
        assertEquals(50, reread.getInt("holdMs", 0))
        assertEquals("My Config", prefs.forBattleConfig("cfg1").name)
    }
}
