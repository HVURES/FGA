package io.github.fate_grand_automata.configui

import io.github.fate_grand_automata.configui.skillmaker.SkillCommandModel
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.prefs.JsonPrefs
import io.github.fate_grand_automata.scripts.enums.SupportSelectionModeEnum
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Battle-config CRUD, activation and field writes over the headless JSON store.
 * Every mutation is proven to survive a reload from preferences.json, which is
 * what the headless host actually reads at run time.
 */
class ConfigRepositoryTest {
    private fun repo(dir: File) = ConfigRepository(JsonPrefs(MirrorConfig(dataDir = dir)))

    @Test
    fun emptyDirHasNoConfigs(@TempDir dir: File) {
        assertTrue(repo(dir).listConfigs().isEmpty())
    }

    @Test
    fun createConfigsGetDistinctIdsAndNames(@TempDir dir: File) {
        val repo = repo(dir)
        val a = repo.createConfig("Alpha")
        val b = repo.createConfig("Beta")

        assertNotEquals(a.id, b.id)
        assertEquals(setOf("Alpha", "Beta"), repo.listConfigs().map { it.name }.toSet())
    }

    @Test
    fun deleteRemovesTheConfig(@TempDir dir: File) {
        val repo = repo(dir)
        val a = repo.createConfig("Alpha")
        repo.createConfig("Beta")

        repo.deleteConfig(a.id)

        assertEquals(listOf("Beta"), repo.listConfigs().map { it.name })
    }

    @Test
    fun deletingTheActiveConfigClearsTheActiveId(@TempDir dir: File) {
        val repo = repo(dir)
        val a = repo.createConfig("Alpha")
        repo.activateConfig(a.id)
        assertEquals(a.id, repo.activeId())

        repo.deleteConfig(a.id)

        assertEquals("", repo.activeId())
    }

    @Test
    fun activationSurvivesAReload(@TempDir dir: File) {
        val repo = repo(dir)
        val a = repo.createConfig("Alpha")
        repo.activateConfig(a.id)

        // A fresh store over the same file reports the same active config.
        assertEquals(a.id, repo(dir).activeId())
    }

    @Test
    fun partyAndSupportRoundTrip(@TempDir dir: File) {
        val repo = repo(dir)
        val a = repo.createConfig("Alpha")
        repo.setParty(a.id, 3)
        repo.setSupport(a.id, SupportSelectionModeEnum.Preferred, listOf("Servant A"), listOf("CE B"))

        val config = repo(dir).listConfigs().single { it.id == a.id }
        assertEquals(3, config.party)
        assertEquals(SupportSelectionModeEnum.Preferred, config.support.selectionMode)
        assertEquals(listOf("Servant A"), config.support.preferredServants)
        assertEquals(listOf("CE B"), config.support.preferredCEs)
    }

    @Test
    fun skillCommandRoundTrip(@TempDir dir: File) {
        val repo = repo(dir)
        val a = repo.createConfig("Alpha")
        repo.setSkillCommand(a.id, "0")

        val config = repo(dir).listConfigs().single { it.id == a.id }
        assertEquals("0", config.skillCommand)
    }

    @Test
    fun builtSkillCommandPersists(@TempDir dir: File) {
        val repo = repo(dir)
        val a = repo.createConfig("Alpha")
        val built = SkillCommandModel.from("a1").serialize()

        repo.setSkillCommand(a.id, built)

        val config = repo(dir).listConfigs().single { it.id == a.id }
        assertEquals(built, config.skillCommand)
    }
}
