package io.github.fate_grand_automata.macos.imaging

import io.github.fate_grand_automata.macos.bridge.MirrorBridge
import io.github.fate_grand_automata.macos.bridge.MirrorCaptureException
import io.github.fate_grand_automata.macos.bridge.MirrorWindowException
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.lib_automata.ColorManager
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.lib_automata.ScreenshotService
import java.io.File
import javax.inject.Inject

/**
 * ScreenshotService over iPhone Mirroring: captures the window's backing store
 * (window-ID mode, occlusion-proof), crops the iPhone content box out of the
 * window capture, and hands it to the scripts as a [DesktopCvPattern].
 *
 * Geometry is re-read per capture — window id, bounds and zoom change between
 * runs, and mid-run when the window is resized — never cached across captures.
 * The backing scale comes from MirrorBridge's cache, established by a read-only
 * probe capture before the first real capture.
 *
 * A missing window raises instead of becoming a silent no-op or a black frame:
 * input and matching must never run against nothing.
 */
class MirrorScreenshotService @Inject constructor(
    private val config: MirrorConfig,
    private val colorManager: ColorManager,
) : ScreenshotService {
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
                return full.crop(Region(contentBox.x, contentBox.y, contentBox.width, contentBox.height))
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