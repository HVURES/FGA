package io.github.fate_grand_automata.macos.prefs

import io.github.fate_grand_automata.macos.config.MirrorConfig
import java.io.File

/**
 * Read/write access to the gesture-tuning keys in preferences.json.
 *
 * JsonPrefs exposes the settings keys only as read-only getters (it implements the
 * frozen :scripts preference interfaces), so the settings UI needs this small
 * write-side accessor. Every setInt persists immediately.
 */
class SettingsStore(private val file: File) {
    private val doc = JsonDocument.shared(file)

    fun getInt(key: String, default: Int): Int = doc.getInt(key, default)

    fun setInt(key: String, value: Int) = doc.setInt(key, value)
}

/**
 * Overlay the gesture-tuning keys from preferences.json onto a MirrorConfig,
 * falling back to the host.json values for any key that is absent.
 */
fun MirrorConfig.withGesturePrefs(store: SettingsStore): MirrorConfig = copy(
    holdMs = store.getInt("holdMs", holdMs),
    dragSteps = store.getInt("dragSteps", dragSteps),
    dragStepDelayMs = store.getInt("dragStepDelayMs", dragStepDelayMs.toInt()).toLong(),
)
