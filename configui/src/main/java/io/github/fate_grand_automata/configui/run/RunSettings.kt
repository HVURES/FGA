package io.github.fate_grand_automata.configui.run

import io.github.fate_grand_automata.macos.prefs.JsonPrefs
import io.github.fate_grand_automata.scripts.enums.RefillResourceEnum
import io.github.fate_grand_automata.scripts.prefs.IPerServerConfigPrefs

/** One refill resource as the Run tab shows it: whether it is checked, and how many to spend. */
data class AppleRow(val checked: Boolean, val count: Int)

/** The Run tab's editable settings; persisted through [saveRunSettings] into the prefs store. */
data class RunSettingsDraft(
    val limitRunsEnabled: Boolean,
    val limitRuns: Int,
    val apples: Map<RefillResourceEnum, AppleRow>,
    val waitForAPRegen: Boolean,
)

fun defaultRunDraft(): RunSettingsDraft = RunSettingsDraft(
    limitRunsEnabled = false,
    limitRuns = 1,
    apples = RefillResourceEnum.entries.associateWith { AppleRow(false, 0) },
    waitForAPRegen = false,
)

fun loadRunSettings(prefs: JsonPrefs): RunSettingsDraft {
    val server = prefs.selectedServerConfigPref
    return RunSettingsDraft(
        limitRunsEnabled = server.shouldLimitRuns,
        limitRuns = server.limitRuns,
        apples = RefillResourceEnum.entries.associateWith { type ->
            val (readCount, _) = appleField(server, type)
            AppleRow(checked = server.resources.contains(type), count = readCount())
        },
        waitForAPRegen = server.waitForAPRegen,
    )
}

fun saveRunSettings(prefs: JsonPrefs, draft: RunSettingsDraft) {
    val server = prefs.selectedServerConfigPref
    server.shouldLimitRuns = draft.limitRunsEnabled
    server.limitRuns = draft.limitRuns.coerceAtLeast(1)
    server.waitForAPRegen = draft.waitForAPRegen

    for ((type, row) in draft.apples) {
        val (_, writeCount) = appleField(server, type)
        writeCount(row.count.coerceAtLeast(0))
    }
    server.updateResources(draft.apples.filterValues { it.checked }.keys)

    // Auto-point the refill cap at the first checked type (by ordinal) that actually has
    // apples, so currentAppleCount stays non-zero when the user has apples to spend.
    val selected = RefillResourceEnum.entries.firstOrNull { type ->
        val row = draft.apples[type]
        row != null && row.checked && row.count > 0
    }
    if (selected != null) {
        server.selectedApple = selected
    }
}

/** Maps a refill type to its getter/setter pair on the per-server prefs; save and load share it. */
private fun appleField(server: IPerServerConfigPrefs, type: RefillResourceEnum): Pair<() -> Int, (Int) -> Unit> =
    when (type) {
        RefillResourceEnum.Copper -> Pair({ server.copperApple }, { server.copperApple = it })
        RefillResourceEnum.Bronze -> Pair({ server.blueApple }, { server.blueApple = it })
        RefillResourceEnum.Silver -> Pair({ server.silverApple }, { server.silverApple = it })
        RefillResourceEnum.Gold -> Pair({ server.goldApple }, { server.goldApple = it })
        RefillResourceEnum.SQ -> Pair({ server.rainbowApple }, { server.rainbowApple = it })
    }
