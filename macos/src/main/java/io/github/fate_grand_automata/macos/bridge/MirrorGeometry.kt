package io.github.fate_grand_automata.macos.bridge

import java.io.File
import java.io.InputStream
import kotlin.math.roundToInt

/**
 * Window geometry for iPhone Mirroring, ported from the FGO-py ios-mirror
 * fork's hardware-verified helpers (fgoMirror.py: content_size, device_point,
 * to_screen).
 *
 * The Mirroring window carries macOS chrome: a title bar and side borders.
 * The iPhone content renders at 19.5:9 inside it. Constants below were
 * measured on hardware (2026-12-19 probe): 38 pt title bar, 7 pt side chrome.
 *
 * Coordinate model:
 *   content pixels (FGA screen space, == windowRegion)
 *     -> capture pixels (+ content box origin inside the window capture)
 *     -> screen points (/ backing scale, + window origin)
 */

/** Title bar band at the top of the Mirroring window, in points. */
const val TITLE_BAR_HEIGHT_PTS = 38.0

/** Chrome on each side of the content, in points. */
const val SIDE_CHROME_WIDTH_PTS = 7.0

/** Aspect the iPhone content renders at (wide phone, landscape). */
const val CONTENT_ASPECT = 19.5 / 9

/** Window bounds in screen points. */
data class WindowBounds(val x: Double, val y: Double, val width: Double, val height: Double) {
    val area: Double get() = width * height
}

/** The content box inside a window capture, in capture pixels (window-relative). */
data class ContentBox(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * Derives the content box from window bounds and backing scale.
 * Null when the window is too small to hold any content (degenerate geometry).
 */
fun deriveContentBox(windowWidthPts: Double, backingScale: Double): ContentBox? {
    val contentWidthPts = windowWidthPts - 2 * SIDE_CHROME_WIDTH_PTS
    if (contentWidthPts <= 0) return null

    val contentHeightPts = contentWidthPts / CONTENT_ASPECT
    if (contentHeightPts <= 0) return null

    return ContentBox(
        (SIDE_CHROME_WIDTH_PTS * backingScale).roundToInt(),
        (TITLE_BAR_HEIGHT_PTS * backingScale).roundToInt(),
        (contentWidthPts * backingScale).roundToInt(),
        (contentHeightPts * backingScale).roundToInt(),
    )
}

/**
 * Backing scale implied by a capture: window-ID captures return the window's
 * backing store at native resolution, so captureWidthPx / boundsWidthPts is
 * the display scale factor. The fork read NSScreen.backingScaleFactor instead;
 * pure JNA without ObjC bridging can't reach NSScreen, and the capture-derived
 * value is exact by construction.
 */
fun backingScaleFromCapture(captureWidthPx: Int, boundsWidthPts: Double): Double {
    if (boundsWidthPts <= 0) {
        throw MirrorGeometryException("window bounds width must be positive, got $boundsWidthPts")
    }

    val scale = captureWidthPx / boundsWidthPts
    if (scale <= 0.5 || scale > 4.0) {
        throw MirrorGeometryException(
            "implausible backing scale $scale (capture ${captureWidthPx}px / bounds ${boundsWidthPts}pt)",
        )
    }

    return scale
}

/** Reads the pixel dimensions from a PNG's IHDR chunk. Null when not a PNG or truncated. */
fun pngDimensions(file: File): Pair<Int, Int>? {
    file.inputStream().use { input ->
        val header = ByteArray(24)
        var total = 0
        while (total < header.size) {
            val read = input.read(header, total, header.size - total)
            if (read < 0) break
            total += read
        }
        if (total < 24) return null

        // PNG signature (0x89 0x50 0x4E 0x47 0x0D 0x0A 0x1A 0x0A), then IHDR
        // length, "IHDR", width, height (big-endian uint32). 0x89 as a signed
        // byte is -119.
        val signature = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
        if (!header.copyOfRange(0, 8).contentEquals(signature)) return null

        return readUInt32BE(header, 16) to readUInt32BE(header, 20)
    }
}

private fun readUInt32BE(bytes: ByteArray, offset: Int): Int =
    ((bytes[offset].toInt() and 0xFF) shl 24) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
        ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
        (bytes[offset + 3].toInt() and 0xFF)

/**
 * Everything needed to map FGA screen coordinates (content pixels) to real
 * screen points, and to crop captures. Window id, bounds and zoom change
 * between runs (and mid-run when the window is resized), so geometry is
 * always re-read fresh; only the backing scale is cached between captures.
 */
class WindowGeometry(
    val windowId: Int,
    val owner: String,
    val bounds: WindowBounds,
    val backingScale: Double,
) {
    val contentBox: ContentBox = deriveContentBox(bounds.width, backingScale)
        ?: throw MirrorGeometryException(
            "degenerate content box: window $windowId bounds ${bounds.width}x${bounds.height}pt at scale $backingScale",
        )

    /** Full window capture size, in capture pixels. */
    val windowWidthPx: Int = (bounds.width * backingScale).roundToInt()
    val windowHeightPx: Int = (bounds.height * backingScale).roundToInt()

    val contentWidthPx: Int get() = contentBox.width
    val contentHeightPx: Int get() = contentBox.height

    /** Maps a content-pixel position (FGA screen space) to screen points. */
    fun toScreen(contentX: Int, contentY: Int): DoubleArray {
        val captureX = contentBox.x + contentX
        val captureY = contentBox.y + contentY

        return doubleArrayOf(
            bounds.x + captureX / backingScale,
            bounds.y + captureY / backingScale,
        )
    }
}