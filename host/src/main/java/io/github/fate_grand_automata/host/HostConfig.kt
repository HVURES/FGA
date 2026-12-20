package io.github.fate_grand_automata.host

import io.github.fate_grand_automata.macos.bridge.MIRROR_OWNER
import io.github.fate_grand_automata.macos.config.MirrorConfig
import kotlinx.serialization.Serializable
import java.io.File

/**
 * JSON shape of the host config file (see host/host.example.json). Paths are
 * strings here and become [java.io.File] relative to the working directory in
 * [toMirrorConfig], so the config stays plain data.
 */
@Serializable
data class HostConfigDto(
    /** Root of the data directory: templates/, materials/, support/, drops/, screens/, preferences.json. */
    val dataDir: String,
    /** Process owner name of the iPhone Mirroring window. Localized on non-English macOS. */
    val mirroringOwner: String = MIRROR_OWNER,
    /** Path to the tesseract binary. Relative names are looked up on PATH. */
    val tesseractBin: String = "tesseract",
    /** Directory with .traineddata files. Null keeps tesseract's own default location. */
    val tessdataDir: String? = null,
    /** How long each tap holds the button down, in ms. 0 is an instantaneous click. */
    val holdMs: Int = 0,
    /** Number of interpolated moves a swipe is spread over. */
    val dragSteps: Int = 10,
    /** Delay between interpolated drag moves, in ms. Mirroring needs paced moves to register drags. */
    val dragStepDelayMs: Long = 15,
) {
    fun toMirrorConfig(): MirrorConfig = MirrorConfig(
        dataDir = File(dataDir),
        mirroringOwner = mirroringOwner,
        tesseractBin = tesseractBin,
        tessdataDir = tessdataDir?.let(::File),
        holdMs = holdMs,
        dragSteps = dragSteps,
        dragStepDelayMs = dragStepDelayMs,
    )
}