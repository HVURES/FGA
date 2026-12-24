package io.github.fate_grand_automata.configui.run

import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.prefs.JsonPrefs
import io.github.fate_grand_automata.scripts.enums.RefillResourceEnum
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RunSettingsTest {
    private fun prefs(dir: File) = JsonPrefs(MirrorConfig(dataDir = dir))
    private fun apples(vararg rows: Pair<RefillResourceEnum, AppleRow>) = defaultRunDraft().apples + rows.toMap()

    @Test
    fun loopCountsRoundTrip(@TempDir dir: File) {
        saveRunSettings(prefs(dir), defaultRunDraft().copy(limitRunsEnabled = true, limitRuns = 5))
        val reloaded = loadRunSettings(prefs(dir))
        assertTrue(reloaded.limitRunsEnabled)
        assertEquals(5, reloaded.limitRuns)
    }

    @Test
    fun waitForAPRegenRoundTrips(@TempDir dir: File) {
        saveRunSettings(prefs(dir), defaultRunDraft().copy(waitForAPRegen = true))
        val reloaded = loadRunSettings(prefs(dir))
        assertTrue(reloaded.waitForAPRegen)
    }

    @Test
    fun appleCountsRoundTrip(@TempDir dir: File) {
        saveRunSettings(
            prefs(dir),
            defaultRunDraft().copy(
                apples = apples(
                    RefillResourceEnum.Copper to AppleRow(true, 10),
                    RefillResourceEnum.Silver to AppleRow(false, 3),
                ),
            ),
        )
        val reloaded = loadRunSettings(prefs(dir))
        assertEquals(10, reloaded.apples.getValue(RefillResourceEnum.Copper).count)
        assertEquals(3, reloaded.apples.getValue(RefillResourceEnum.Silver).count)
    }

    @Test
    fun negativeAppleCountCoercesToZero(@TempDir dir: File) {
        saveRunSettings(
            prefs(dir),
            defaultRunDraft().copy(
                apples = apples(
                    RefillResourceEnum.Copper to AppleRow(false, -5),
                ),
            ),
        )
        val reloaded = loadRunSettings(prefs(dir))
        assertEquals(0, reloaded.apples.getValue(RefillResourceEnum.Copper).count)
    }

    @Test
    fun checkedTypesBecomeTheRefillResources(@TempDir dir: File) {
        saveRunSettings(
            prefs(dir),
            defaultRunDraft().copy(
                apples = apples(
                    RefillResourceEnum.Copper to AppleRow(true, 4),
                    RefillResourceEnum.Silver to AppleRow(true, 2),
                ),
            ),
        )
        assertEquals(
            setOf(RefillResourceEnum.Copper, RefillResourceEnum.Silver),
            prefs(dir).selectedServerConfigPref.resources.toSet(),
        )
    }

    @Test
    fun nothingCheckedLeavesResourcesEmpty(@TempDir dir: File) {
        saveRunSettings(prefs(dir), defaultRunDraft())
        assertTrue(prefs(dir).selectedServerConfigPref.resources.isEmpty())
    }

    @Test
    fun selectedApplePointsAtACheckedTypeWithCount(@TempDir dir: File) {
        prefs(dir).selectedServerConfigPref.selectedApple = RefillResourceEnum.Gold
        saveRunSettings(
            prefs(dir),
            defaultRunDraft().copy(
                apples = apples(
                    RefillResourceEnum.Silver to AppleRow(true, 3),
                ),
            ),
        )
        assertEquals(RefillResourceEnum.Silver, prefs(dir).selectedServerConfigPref.selectedApple)
    }

    @Test
    fun selectedApplePicksLowestOrdinalAmongQualifyingTypes(@TempDir dir: File) {
        saveRunSettings(
            prefs(dir),
            defaultRunDraft().copy(
                apples = apples(
                    RefillResourceEnum.Silver to AppleRow(true, 2),
                    RefillResourceEnum.Copper to AppleRow(true, 5),
                ),
            ),
        )
        assertEquals(RefillResourceEnum.Copper, prefs(dir).selectedServerConfigPref.selectedApple)
    }

    @Test
    fun selectedAppleUnchangedWhenNoCheckedTypeHasCount(@TempDir dir: File) {
        prefs(dir).selectedServerConfigPref.selectedApple = RefillResourceEnum.Gold
        saveRunSettings(
            prefs(dir),
            defaultRunDraft().copy(
                apples = apples(
                    RefillResourceEnum.Copper to AppleRow(true, 0),
                ),
            ),
        )
        assertEquals(RefillResourceEnum.Gold, prefs(dir).selectedServerConfigPref.selectedApple)
    }

    @Test
    fun limitRunsClampsToAtLeastOne(@TempDir dir: File) {
        saveRunSettings(prefs(dir), defaultRunDraft().copy(limitRunsEnabled = true, limitRuns = 0))
        assertEquals(1, prefs(dir).selectedServerConfigPref.limitRuns)
    }
}
