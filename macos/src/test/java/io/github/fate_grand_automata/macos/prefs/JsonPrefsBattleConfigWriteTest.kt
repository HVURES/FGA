package io.github.fate_grand_automata.macos.prefs

import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.scripts.enums.SupportSelectionModeEnum
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Write accessors for the battle-config fields the headless store could only read
 * before: party and the support selection. Proves they persist to preferences.json
 * and round-trip through a freshly constructed JsonPrefs.
 */
class JsonPrefsBattleConfigWriteTest {
    @Test
    fun partyRoundTrips(@TempDir dir: File) {
        val config = MirrorConfig(dataDir = dir)
        val prefs = JsonPrefs(config)

        prefs.addBattleConfig("c1")
        prefs.setBattleConfigParty("c1", 3)

        val reloaded = JsonPrefs(config)
        assertEquals(3, reloaded.forBattleConfig("c1").party)
    }

    @Test
    fun supportRoundTrips(@TempDir dir: File) {
        val config = MirrorConfig(dataDir = dir)
        val prefs = JsonPrefs(config)

        prefs.addBattleConfig("c1")
        prefs.setBattleConfigSupport(
            "c1",
            SupportSelectionModeEnum.Preferred,
            listOf("Scathach"),
            listOf("Investigation"),
        )

        val reloaded = JsonPrefs(config)
        val support = reloaded.forBattleConfig("c1").support
        assertEquals(SupportSelectionModeEnum.Preferred, support.selectionMode)
        assertEquals(listOf("Scathach"), support.preferredServants)
        assertEquals(listOf("Investigation"), support.preferredCEs)
    }
}
