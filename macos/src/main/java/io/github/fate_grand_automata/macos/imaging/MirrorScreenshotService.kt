package io.github.fate_grand_automata.macos.imaging

import io.github.fate_grand_automata.macos.bridge.MirrorBridge
import io.github.fate_grand_automata.macos.bridge.MirrorCaptureException
import io.github.fate_grand_automata.macos.bridge.MirrorWindowException
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.lib_automata.ColorManager
import io.github.lib_automata.GameAreaManager
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.lib_automata.Scale
import io.github.lib_automata.ScreenshotService
import java.io.File
import javax.inject.Inject
import java.util.logging.Level
import java.util.logging.Logger

/**
 * ScreenshotService over iPhone Mirroring: captures the window's backing store
 * (window-ID mode, occlusion-proof), crops the iPhone content box out of the
 * window capture, normalizes it to the script canvas, and hands it to the
 * scripts as a [DesktopCvPattern].
 *
 * Geometry is re-read per capture — window id, bounds and zoom change between
 * runs, and mid-run when the window is resized — never cached across captures.
 * The backing scale comes from MirrorBridge's cache, established by a read-only
 * probe capture before the first real capture.
 *
 * The cropped content box is resized to `gameArea.size * screenToImage` — the
 * same canvas the Android app pre-scales to in ScreenshotServiceHolder — so the
 * later `gameArea * screenToImage` crop in ScreenshotManager is a no-op and
 * template matching is resolution-independent. Without this step the scripts
 * receive the raw content resolution (e.g. 1436x663) and every template,
 * authored against the 720p canvas, misses.
 *
 * A missing window raises instead of becoming a silent no-op or a black frame:
 * input and matching must never run against nothing.
 */
class MirrorScreenshotService @Inject constructor(
    private val config: MirrorConfig,
    private val colorManager: ColorManager,
    private val scale: Scale,
    private val gameAreaManager: GameAreaManager,
) : ScreenshotService {
    private companion object {
        val log = Logger.getLogger("MirrorScreenshotService")
    }

    override fun takeScreenshot(): Pattern {
        val geometry = MirrorBridge.freshGeometry(config.mirroringOwner, config.screensDir)
            ?: throw MirrorWindowException(
                "iPhone Mirroring window not found (owner '${config.mirroringOwner}'): cannot take a screenshot",
            )

        config.screensDir.mkdirs()
        val captureFile = File.createTempFile("fga-capture-", ".png", config.screensDir)
        try {
            if (!MirrorBridge.captureWindowPng(geometry.windowId, captureFile)) {
                throw MirrorCaptureException("window capture failed for window ${geometry.windowId}")
            }

            val full = DesktopCvPattern.fromFile(captureFile, isColor = colorManager.isColor, tag = "capture")
            try {
                val contentBox = geometry.contentBox
                val cropped = full.crop(
                    Region(contentBox.x, contentBox.y, contentBox.width, contentBox.height)
                )

                val screenToImage = scale.screenToImage
                if (screenToImage == null) {
                    // Content already matches the canvas (e.g. exactly 720p); no resize needed.
                    return cropped
                }

                val targetSize = gameAreaManager.gameArea.size * screenToImage
                if (log.isLoggable(Level.FINE)) {
                    log.fine(
                        "Normalizing ${cropped.width}x${cropped.height} content to canvas $targetSize " +
                            "(screenToImage=$screenToImage)"
                    )
                }
                val resized = cropped.resize(targetSize)
                cropped.close()
                return resized
            } finally {
                full.close()
            }
        } finally {
            captureFile.delete()
        }
    }

    // Recording is not supported on the headless host; the interface allows null.
    override fun startRecording(): AutoCloseable? = null

    override fun close() {
        // No native session resources held between runs.
    }
}