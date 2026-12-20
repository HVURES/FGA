package io.github.fate_grand_automata.macos.config

import io.github.fate_grand_automata.macos.bridge.MIRROR_OWNER

/**
 * Host configuration for the macOS backend, loaded from JSON by the host CLI
 * (see host/host.example.json) and injected into the DI container.
 *
 * Plain data only: nothing in here touches macOS APIs, so the module stays
 * unit-testable off macOS.
 */
data class MirrorConfig(
    /** Root of the data directory: templates/, materials/, support/, drops/, screens/, preferences.json. */
    val dataDir: java.io.File,
    /** Process owner name of the iPhone Mirroring window. Localized on non-English macOS. */
    val mirroringOwner: String = MIRROR_OWNER,
    /** Path to the tesseract binary. Relative names are looked up on PATH. */
    val tesseractBin: String = "tesseract",
    /** Directory with .traineddata files. Null keeps tesseract's own default location. */
    val tessdataDir: java.io.File? = null,
    /** How long each tap holds the button down, in ms. 0 is an instantaneous click. */
    val holdMs: Int = 0,
    /** Number of interpolated moves a swipe is spread over. */
    val dragSteps: Int = 10,
    /** Delay between interpolated drag moves, in ms. Mirroring needs paced moves to register drags. */
    val dragStepDelayMs: Long = 15,
) {
    val screensDir: java.io.File get() = java.io.File(dataDir, "screens")
    val templatesDir: java.io.File get() = java.io.File(dataDir, "templates")
    val materialsDir: java.io.File get() = java.io.File(dataDir, "materials")
    val supportDir: java.io.File get() = java.io.File(dataDir, "support")
    val dropsDir: java.io.File get() = java.io.File(dataDir, "drops")
    val preferencesFile: java.io.File get() = java.io.File(dataDir, "preferences.json")
}