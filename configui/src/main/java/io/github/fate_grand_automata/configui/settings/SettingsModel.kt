package io.github.fate_grand_automata.configui.settings

import io.github.fate_grand_automata.macos.prefs.SettingsStore

enum class SettingsGroup(val label: String) {
    TAP_AND_SWIPE("Tap & swipe"),
    WAITS_AND_PACING("Waits & pacing"),
    DETECTION_AND_SUPPORT("Detection & support"),
}

data class SettingDescriptor(
    val key: String,
    val label: String,
    val group: SettingsGroup,
    val default: Int,
    val min: Int,
    val max: Int,
    val isPercent: Boolean,
)

private fun buildSettings(): List<SettingDescriptor> {
    val tap = SettingsGroup.TAP_AND_SWIPE
    val waits = SettingsGroup.WAITS_AND_PACING
    val detect = SettingsGroup.DETECTION_AND_SUPPORT
    return listOf(
        SettingDescriptor("holdMs", "Tap hold (ms)", tap, 0, 0, 500, false),
        SettingDescriptor("clickDelay", "Delay between taps (ms)", tap, 10, 0, 100, false),
        SettingDescriptor("dragSteps", "Swipe steps", tap, 10, 1, 100, false),
        SettingDescriptor("dragStepDelayMs", "Swipe step delay (ms)", tap, 15, 0, 100, false),
        SettingDescriptor("swipeMultiplier", "Swipe distance (%)", tap, 100, 50, 200, true),
        SettingDescriptor("skillDelay", "After skills (ms)", waits, 500, 0, 5000, false),
        SettingDescriptor("waitBeforeTurn", "Before turn (ms)", waits, 500, 0, 5000, false),
        SettingDescriptor("waitBeforeCards", "Before cards (ms)", waits, 2000, 0, 10000, false),
        SettingDescriptor("waitAfterOrderChange", "After order change (ms)", waits, 1000, 0, 5000, false),
        SettingDescriptor("servantDetailsWait", "Servant details (ms)", waits, 250, 0, 2000, false),
        SettingDescriptor("waitMultiplier", "Wait multiplier (%)", waits, 100, 50, 200, true),
        SettingDescriptor("minSimilarity", "Min match similarity (%)", detect, 80, 50, 99, true),
        SettingDescriptor("stageCounterSimilarity", "Stage-counter similarity (%)", detect, 85, 50, 99, true),
        SettingDescriptor("npCardDetectionSimilarity", "NP-card detection (%)", detect, 80, 50, 99, true),
        SettingDescriptor("npCardTypeSimilarity", "NP-card type (%)", detect, 50, 50, 99, true),
        SettingDescriptor("mlbSimilarity", "MLB similarity (%)", detect, 70, 50, 99, true),
        SettingDescriptor("supportSwipesPerUpdate", "Support swipes per update", detect, 10, 1, 50, false),
        SettingDescriptor("supportMaxUpdates", "Support max updates", detect, 20, 1, 100, false),
    )
}

val SETTINGS: List<SettingDescriptor> = buildSettings()

fun loadSettings(store: SettingsStore): Map<String, Int> =
    SETTINGS.associate { it.key to store.getInt(it.key, it.default).coerceIn(it.min, it.max) }

fun saveSettings(store: SettingsStore, values: Map<String, Int>) {
    SETTINGS.forEach { descriptor ->
        val value = values[descriptor.key] ?: descriptor.default
        store.setInt(descriptor.key, value.coerceIn(descriptor.min, descriptor.max))
    }
}

fun clamp(descriptor: SettingDescriptor, value: Int): Int = value.coerceIn(descriptor.min, descriptor.max)

fun parseSetting(descriptor: SettingDescriptor, text: String): Int {
    val digits = text.filter { ch -> ch.isDigit() }
    val parsed = digits.toIntOrNull() ?: return descriptor.default
    return clamp(descriptor, parsed)
}

/**
 * The draft map "reset all defaults" fills with: every setting at its default, expressed as the
 * display strings the text boxes hold. It feeds the draft; the user still commits with Save.
 */
fun defaultSettingsDraft(): Map<String, String> = SETTINGS.associate { it.key to it.default.toString() }
