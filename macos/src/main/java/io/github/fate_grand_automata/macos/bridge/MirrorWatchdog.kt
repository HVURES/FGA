package io.github.fate_grand_automata.macos.bridge

import io.github.fate_grand_automata.macos.config.MirrorConfig
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.imageio.ImageIO

/**
 * Builds the session watchdog ([MirrorSession]) wired to the real macOS bridge:
 * the window finder, a window capture feeding the brightness/frozen heuristic,
 * and the reopen command recovery uses.
 *
 * The host calls [MirrorSession.ensureOk] before a script run so an unattended
 * run never taps into a dropped or auth-prompted session. The heuristic matches
 * the fork's MirrorSession (fgoMirror.py, hardware-verified): mean brightness of
 * the FULL window capture with a 10.0 cutoff, and a hash of the frame pixels for
 * the frozen-session check. The fork captured the whole window (capture_to_array
 * -> cv2.imread, no content crop), so this does the same.
 */
object MirrorWatchdog {
    private const val HASH_PREFIX = "fga-watchdog-"

    /** A [MirrorSession] wired to MirrorBridge for one config's mirroring owner. */
    fun create(config: MirrorConfig): MirrorSession =
        MirrorSession(
            finder = { MirrorBridge.mainMirroringWindow(config.mirroringOwner) },
            capturer = { windowId -> frameVerdict(windowId, config) },
            runner = { argv -> run(argv) },
            owner = config.mirroringOwner,
        )

    /**
     * Capture windowId to a PNG and reduce it to the watchdog's frame verdict:
     * mean brightness (0-255) over the whole capture and a SHA-256 hash of the
     * pixel bytes for the frozen-session check. Null when the capture or decode
     * fails — upstream that counts as a black frame, never a silent OK.
     */
    private fun frameVerdict(windowId: Int, config: MirrorConfig): CapturedFrameVerdict? {
        config.screensDir.mkdirs()
        val file = File.createTempFile(HASH_PREFIX, ".png", config.screensDir)
        try {
            if (!MirrorBridge.captureWindowPng(windowId, file)) return null

            val image = ImageIO.read(file) ?: return null
            val width = image.width
            val height = image.height
            if (width <= 0 || height <= 0) return null

            val pixels = IntArray(width * height)
            image.getRGB(0, 0, width, height, pixels, 0, width)

            var sum = 0L
            for (px in pixels) {
                sum += ((px shr 16) and 0xFF) + ((px shr 8) and 0xFF) + (px and 0xFF)
            }
            val brightness = sum.toDouble() / (pixels.size * 3)

            return CapturedFrameVerdict(brightness = brightness, identity = hashPixels(pixels))
        } finally {
            file.delete()
        }
    }

    /** Stable identity for the frozen-session check: SHA-256 over the pixel ints. */
    private fun hashPixels(pixels: IntArray): String {
        val buffer = ByteBuffer.allocate(pixels.size * 4)
        for (px in pixels) buffer.putInt(px)
        val digest = MessageDigest.getInstance("SHA-256").digest(buffer.array())

        return buildString(digest.size * 2) {
            for (b in digest) {
                append(HEX[(b.toInt() shr 4) and 0xF])
                append(HEX[b.toInt() and 0xF])
            }
        }
    }

    private val HEX = "0123456789abcdef".toCharArray()

    /** Runs a command with no shell (the fork's subprocess.run); recovery uses 'open -a'. */
    private fun run(argv: List<String>) {
        ProcessBuilder(argv).start().waitFor()
    }
}