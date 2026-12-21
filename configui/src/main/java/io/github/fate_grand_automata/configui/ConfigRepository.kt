package io.github.fate_grand_automata.configui

import io.github.fate_grand_automata.macos.prefs.JsonPrefs
import io.github.fate_grand_automata.scripts.enums.SupportSelectionModeEnum
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import java.util.UUID

/**
 * Battle-config CRUD, activation and field writes over the headless JSON store.
 * This is the only battle-config surface the desktop UI touches; every write goes
 * through [JsonPrefs] so it lands in preferences.json, which is what the headless
 * host reads at run time.
 */
class ConfigRepository(private val prefs: JsonPrefs) {
    fun listConfigs(): List<IBattleConfig> = prefs.battleConfigs

    fun createConfig(name: String): IBattleConfig {
        val config = prefs.addBattleConfig(UUID.randomUUID().toString())
        config.name = name
        return config
    }

    fun deleteConfig(id: String) = prefs.removeBattleConfig(id)

    /** Marks [id] as the active config for the current game server. */
    fun activateConfig(id: String) {
        prefs.selectedBattleConfig = prefs.forBattleConfig(id)
    }

    /** The active config's id for the current game server; "" when none is set. */
    fun activeId(): String = prefs.selectedServerConfigPref.selectedAutoSkillKey

    fun setName(id: String, name: String) {
        prefs.forBattleConfig(id).name = name
    }

    fun setSkillCommand(id: String, command: String) {
        prefs.forBattleConfig(id).skillCommand = command
    }

    fun setParty(id: String, party: Int) = prefs.setBattleConfigParty(id, party)

    fun setSupport(
        id: String,
        selectionMode: SupportSelectionModeEnum,
        preferredServants: List<String>,
        preferredCEs: List<String>,
    ) = prefs.setBattleConfigSupport(id, selectionMode, preferredServants, preferredCEs)
}
