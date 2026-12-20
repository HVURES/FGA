package io.github.fate_grand_automata.macos.bridge

import com.sun.jna.Pointer
import java.io.File
import java.util.logging.Logger
import kotlin.math.roundToInt

/** Bridge-level failure: a macOS window API could not do what it promised. */
class MirrorBridgeError(message: String) : RuntimeException(message)

/** Used on non-macOS platforms; mirrors the fork's MirrorPlatformError. */
class MirrorPlatformError(message: String) : RuntimeException(message)

/** Window or bounds unavailable. Input must never become a silent no-op. */
class MirrorWindowException(message: String) : RuntimeException(message)

/** A window capture failed or decoded to nothing. */
class MirrorCaptureException(message: String) : RuntimeException(message)

/** Event injection failed. */
class MirrorInjectionException(message: String) : RuntimeException(message)

/** Geometry could not be derived (degenerate window, implausible scale). */
class MirrorGeometryException(message: String) : RuntimeException(message)

/** The iPhone Mirroring window's process owner name. */
const val MIRROR_OWNER = "iPhone Mirroring"

/** One parsed CGWindowList entry. Ghost windows are marked, not dropped here. */
data class MirroringWindow(
    val windowId: Int,
    val pid: Int,
    val owner: String,
    val bounds: WindowBounds,
    val onscreen: Boolean,
    val ghost: Boolean,
)

/**
 * macOS window bridge for iPhone Mirroring: enumeration, capture, injection.
 * Ported from the FGO-py ios-mirror fork's fgoMirror.py (hardware-verified
 * 2026-12-19): PyObjC replaced with JNA, semantics kept exactly.
 *
 * Injection is session-tap only (no pid): CGEventPostToPid is a no-op for
 * Mirroring in every variant tested, while a session tap with the window
 * frontmost lands. Callers must activate the window first (see [activate]).
 */
object MirrorBridge {
    private val log = Logger.getLogger("MirrorBridge")

    @Volatile
    private var cachedScale: Double? = null

    val isMacOs: Boolean = System.getProperty("os.name").lowercase().contains("mac")

    private fun requireMacOs() {
        if (!isMacOs) {
            throw MirrorPlatformError(
                "iPhone Mirroring bridge requires macOS: CoreGraphics window APIs are unavailable on " +
                    System.getProperty("os.name"),
            )
        }
    }

    /** Cached backing scale from the most recent capture, or null before the first one. */
    fun cachedScale(): Double? = cachedScale

    /** Records the backing scale derived from a capture; returns it. */
    fun updateScaleFromCapture(captureWidthPx: Int, boundsWidthPts: Double): Double {
        val scale = backingScaleFromCapture(captureWidthPx, boundsWidthPts)
        cachedScale = scale
        return scale
    }

    // --- Enumeration ---------------------------------------------------------

    fun listWindows(): List<MirroringWindow> {
        requireMacOs()

        val cg = Quartz.coreGraphics
        val cf = Quartz.coreFoundation
        val raw = cg.CGWindowListCopyWindowInfo(
            QuartzConstants.KCG_WINDOW_LIST_OPTION_ALL,
            QuartzConstants.KCG_NULL_WINDOW_ID,
        ) ?: return emptyList()

        try {
            val count = cf.CFArrayGetCount(raw)
            val result = ArrayList<MirroringWindow>(count.toInt())

            for (index in 0 until count) {
                val dict = cf.CFArrayGetValueAtIndex(raw, index) ?: continue
                parseWindow(cf, dict)?.let(result::add)
            }

            return result
        } finally {
            cf.CFRelease(raw)
        }
    }

    /** Parses one raw window dictionary; null when malformed (fork: parse_window). */
    private fun parseWindow(cf: CoreFoundationLibrary, dict: Pointer?): MirroringWindow? {
        try {
            val idNumber = cf.CFDictionaryGetValue(dict, MirrorWindowKeys.windowNumber) ?: return null
            val pidNumber = cf.CFDictionaryGetValue(dict, MirrorWindowKeys.ownerPid) ?: return null
            val ownerValue = cf.CFDictionaryGetValue(dict, MirrorWindowKeys.ownerName) ?: return null
            val boundsDict = cf.CFDictionaryGetValue(dict, MirrorWindowKeys.bounds) ?: return null
            val onscreenValue = cf.CFDictionaryGetValue(dict, MirrorWindowKeys.isOnscreen)

            val windowId = cfNumber(cf, idNumber)?.toInt() ?: return null
            val pid = cfNumber(cf, pidNumber)?.toInt() ?: return null
            val owner = cfString(cf, ownerValue) ?: return null

            val x = cfNumber(cf, cf.CFDictionaryGetValue(boundsDict, MirrorWindowKeys.boundsX))?.roundToInt()
                ?: return null
            val y = cfNumber(cf, cf.CFDictionaryGetValue(boundsDict, MirrorWindowKeys.boundsY))?.roundToInt()
                ?: return null
            val width = cfNumber(cf, cf.CFDictionaryGetValue(boundsDict, MirrorWindowKeys.boundsWidth))?.roundToInt()
                ?: return null
            val height = cfNumber(cf, cf.CFDictionaryGetValue(boundsDict, MirrorWindowKeys.boundsHeight))?.roundToInt()
                ?: return null

            val onscreen = onscreenValue != null && cf.CFBooleanGetValue(onscreenValue)

            return MirroringWindow(
                windowId = windowId,
                pid = pid,
                owner = owner,
                bounds = WindowBounds(x.toDouble(), y.toDouble(), width.toDouble(), height.toDouble()),
                onscreen = onscreen,
                ghost = onscreenValue != null && !onscreen,
            )
        } catch (e: RuntimeException) {
            // Malformed entries are skipped, never fatal (fork: parse_window -> None)
            log.fine("skipping malformed window entry: ${e.message}")
            return null
        }
    }

    private fun cfNumber(cf: CoreFoundationLibrary, number: Pointer?): Double? {
        if (number == null) return null

        val buffer = doubleArrayOf(0.0)
        if (cf.CFNumberGetValue(number, QuartzConstants.KCF_NUMBER_FLOAT64_TYPE, buffer)) return buffer[0]
        if (cf.CFNumberGetValue(number, QuartzConstants.KCF_NUMBER_SINT32_TYPE, buffer)) return buffer[0]
        return null
    }

    private fun cfString(cf: CoreFoundationLibrary, value: Pointer?): String? {
        if (value == null) return null

        val length = cf.CFStringGetLength(value)
        if (length <= 0) return ""

        val buffer = ShortArray(length.toInt())
        val range = CFRange.ByValue()
        range.location = 0
        range.length = length
        cf.CFStringGetCharacters(value, range, buffer)

        return buildString(length.toInt()) {
            for (unit in buffer) {
                append((unit.toInt() and 0xFFFF).toChar())
            }
        }
    }

    /** All Mirroring-owned windows, ghosts dropped; owner matched by substring. */
    fun findMirroringWindows(ownerSubstring: String = MIRROR_OWNER): List<MirroringWindow> =
        listWindows().filter { !it.ghost && it.owner.contains(ownerSubstring) }

    /**
     * The window to act on: onscreen first, then largest area, or null.
     *
     * Onscreen-first matters because area alone can pick a phantom: on hardware
     * (2026-12-19 probe) a Mirroring restart at a different zoom level shrank
     * the real window to 751x384 while a phantom window without the
     * kCGWindowIsOnscreen key stayed 640x662 and failed capture — largest-area
     * selection picked the phantom, and the watchdog read the failed capture as
     * a black frame (false AUTH_REQUIRED halt).
     */
    fun mainMirroringWindow(ownerSubstring: String = MIRROR_OWNER): MirroringWindow? =
        findMirroringWindows(ownerSubstring)
            .maxWithOrNull(compareBy<MirroringWindow>({ it.onscreen }, { it.bounds.area }))

    /** Fresh bounds for windowId; null when gone or a ghost. Never cached. */
    fun windowBounds(windowId: Int): WindowBounds? {
        requireMacOs()

        for (window in listWindows()) {
            if (window.windowId == windowId) {
                return if (window.ghost) null else window.bounds
            }
        }

        return null
    }

    /**
     * Fresh geometry for the main Mirroring window: window and bounds are
     * re-read per call, backing scale comes from the cache (established by a
     * read-only probe capture before the first real capture). Null when no
     * window exists.
     */
    fun freshGeometry(ownerSubstring: String = MIRROR_OWNER, probeDir: File? = null): WindowGeometry? {
        requireMacOs()

        val window = mainMirroringWindow(ownerSubstring) ?: return null
        val bounds = windowBounds(window.windowId) ?: return null

        val scale = cachedScale ?: run {
            val dir = probeDir ?: File(System.getProperty("java.io.tmpdir"))
            dir.mkdirs()

            val probe = File.createTempFile("mirror-probe-", ".png", dir)
            try {
                if (!captureWindowPng(window.windowId, probe)) return null

                val captureWidth = pngDimensions(probe)?.first ?: return null
                updateScaleFromCapture(captureWidth, bounds.width)
            } finally {
                probe.delete()
            }

            cachedScale ?: return null
        }

        return WindowGeometry(window.windowId, window.owner, bounds, scale)
    }

    // --- Capture -------------------------------------------------------------

    /**
     * Captures one window to a PNG file; true ONLY if the capture succeeded AND
     * the file exists with size > 0 (fork: capture_window).
     *
     * Window-ID mode only: region/display-mode capture silently grabs the wrong
     * pixels when the window is occluded; window-ID mode captures the window's
     * own backing store regardless of occlusion.
     */
    fun captureWindowPng(windowId: Int, outFile: File): Boolean {
        requireMacOs()

        val cg = Quartz.coreGraphics
        val cf = Quartz.coreFoundation
        val io = Quartz.imageIO

        val image = cg.CGWindowListCreateImage(
            CGRect.ByValue(), // CGRectNull: all zeros
            QuartzConstants.KCG_WINDOW_LIST_OPTION_INCLOSING_WINDOW,
            windowId,
            QuartzConstants.KCG_WINDOW_IMAGE_BOUNDS_IGNORE_FRAMING,
        ) ?: return false

        try {
            outFile.parentFile?.mkdirs()

            val pathString = cf.CFStringCreateWithCString(
                null,
                outFile.absolutePath,
                QuartzConstants.KCF_STRING_ENCODING_UTF8,
            ) ?: return false

            val url = cf.CFURLCreateWithFileSystemPath(
                null,
                pathString,
                QuartzConstants.KCF_URL_POSIX_PATH_STYLE,
                false,
            )
            if (url == null) {
                cf.CFRelease(pathString)
                return false
            }

            val typeName = cf.CFStringCreateWithCString(null, "public.png", QuartzConstants.KCF_STRING_ENCODING_UTF8)
            if (typeName == null) {
                cf.CFRelease(url)
                return false
            }

            val destination = io.CGImageDestinationCreateWithURL(url, typeName, 1, null)
            if (destination == null) {
                cf.CFRelease(url)
                cf.CFRelease(typeName)
                return false
            }

            try {
                io.CGImageDestinationAddImage(destination, image, null)
                return io.CGImageDestinationFinalize(destination) && outFile.length() > 0
            } finally {
                cf.CFRelease(destination)
                cf.CFRelease(url)
                cf.CFRelease(typeName)
            }
        } finally {
            cg.CGImageRelease(image)
        }
    }

    // --- Injection (session tap only, single-threaded) -----------------------

    private val injectionLock = Any()

    @Volatile
    private var mouseHeld = false

    /**
     * Brings the Mirroring window to the front; prerequisite for taps.
     *
     * Session taps route to the FRONTMOST window and Mirroring ignores them
     * unless it is frontmost (hardware-verified 2026-12-19: frontmost session
     * tap landed with a 44% pixel change; every CGEventPostToPid variant was a
     * no-op).
     */
    fun activate(owner: String = MIRROR_OWNER) {
        requireMacOs()

        val process = ProcessBuilder("open", "-a", owner).start()
        val code = process.waitFor()
        if (code != 0) {
            throw MirrorInjectionException("'open -a $owner' exited with $code")
        }
    }

    /** Left mouse down+up at screen points (the fork's tap). holdMs > 0 keeps the button down. */
    fun tap(x: Double, y: Double, holdMs: Int = 0) = synchronized(injectionLock) {
        requireMacOs()

        postMouseEvent(QuartzConstants.KCG_EVENT_LEFT_MOUSE_DOWN, x, y)
        mouseHeld = true
        try {
            if (holdMs > 0) Thread.sleep(holdMs.toLong())
        } finally {
            try {
                postMouseEvent(QuartzConstants.KCG_EVENT_LEFT_MOUSE_UP, x, y)
            } finally {
                mouseHeld = false
            }
        }
    }

    /**
     * Paced drag from (x0, y0) to (x1, y1): move to begin, button down,
     * interpolated moves strictly between the endpoints, button up at end.
     *
     * Mirroring needs paced moves for drags to register (prior art: ~15 ms per
     * step). The button-up is ALWAYS emitted, even if something raises
     * mid-loop, so the physical button never stays held.
     */
    fun drag(x0: Double, y0: Double, x1: Double, y1: Double, steps: Int = 10, paceMs: Long = 15) =
        synchronized(injectionLock) {
            requireMacOs()

            postMove(x0, y0)
            postMouseEvent(QuartzConstants.KCG_EVENT_LEFT_MOUSE_DOWN, x0, y0)
            mouseHeld = true
            try {
                for (i in 1..steps) {
                    val fraction = i.toDouble() / (steps + 1)
                    postMouseEvent(
                        QuartzConstants.KCG_EVENT_LEFT_MOUSE_DRAGGED,
                        x0 + (x1 - x0) * fraction,
                        y0 + (y1 - y0) * fraction,
                    )
                    Thread.sleep(paceMs)
                }
            } finally {
                try {
                    postMouseEvent(QuartzConstants.KCG_EVENT_LEFT_MOUSE_UP, x1, y1)
                } finally {
                    mouseHeld = false
                }
            }
        }

    /** Emits a move event: drag while the button is held, plain move otherwise. */
    private fun postMove(x: Double, y: Double) {
        val eventType = if (mouseHeld) {
            QuartzConstants.KCG_EVENT_LEFT_MOUSE_DRAGGED
        } else {
            QuartzConstants.KCG_EVENT_MOUSE_MOVED
        }
        postMouseEvent(eventType, x, y)
    }

    private fun postMouseEvent(eventType: Int, x: Double, y: Double) {
        val cg = Quartz.coreGraphics

        val point = CGPoint.ByValue().apply {
            this.x = x
            this.y = y
        }
        val event = cg.CGEventCreateMouseEvent(null, eventType, point, QuartzConstants.KCG_MOUSE_BUTTON_LEFT)
            ?: throw MirrorInjectionException("CGEvent creation failed for event type $eventType")

        try {
            cg.CGEventPost(QuartzConstants.KCG_SESSION_EVENT_TAP, event)
        } finally {
            Quartz.coreFoundation.CFRelease(event)
        }
    }
}