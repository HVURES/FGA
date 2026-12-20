package io.github.fate_grand_automata.macos.imaging

import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.lib_automata.OcrService
import io.github.lib_automata.Pattern
import java.io.File
import java.io.IOException
import javax.inject.Inject

/** tesseract could not be reached at the configured path. */
class OcrUnavailableException(message: String) : RuntimeException(message)

/** tesseract ran but failed or returned nothing usable. */
class OcrException(message: String) : RuntimeException(message)

/**
 * OCR through the tesseract CLI, replacing the Android TessBaseAPI binding.
 * The pattern is saved as a PNG and handed to `tesseract <image> stdout -l eng`.
 *
 * Only needed for text reading (servant details, skill levels); battles run
 * without it when tesseract is missing, but every path that calls detectText
 * fails loudly here instead of returning empty text.
 */
class TesseractOcrService @Inject constructor(private val config: MirrorConfig) : OcrService {
    private val lock = Any()
    private var availabilityChecked = false

    override fun detectText(pattern: Pattern): String = synchronized(lock) {
        checkAvailable()

        val tempFile = File.createTempFile("fga-ocr-", ".png")
        try {
            pattern.save(tempFile.outputStream())

            val command = buildList {
                add(config.tesseractBin)
                add(tempFile.absolutePath)
                add("stdout")
                config.tessdataDir?.let {
                    add("--tessdata-dir")
                    add(it.absolutePath)
                }
                add("-l")
                add("eng")
            }

            val process = ProcessBuilder(command).start()
            val text = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()

            if (exitCode != 0) {
                val error = process.errorStream.bufferedReader().use { it.readText() }
                throw OcrException("tesseract exited with $exitCode: ${error.trim()}")
            }

            return text.trim()
        } finally {
            tempFile.delete()
        }
    }

    override fun close() {
        // The CLI process is per-call; nothing native to release.
    }

    private fun checkAvailable() {
        if (availabilityChecked) return

        try {
            ProcessBuilder(config.tesseractBin, "--version").start().waitFor()
        } catch (e: IOException) {
            throw OcrUnavailableException(
                "tesseract binary not found at '${config.tesseractBin}' - install tesseract " +
                    "(e.g. brew install tesseract) or set tesseractBin in the host config",
            )
        }

        availabilityChecked = true
    }
}