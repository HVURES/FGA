package io.github.fate_grand_automata.macos.bridge

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure

/**
 * Stable public constant values from CGWindow.h, CGEvent.h and the CF*
 * headers, used by the iPhone Mirroring bridge. The FGO-py fork referenced
 * these through PyObjC's named constants; the numbers are the same
 * definitions.
 */
object QuartzConstants {
    // CGWindow.h
    const val KCG_NULL_WINDOW_ID = 0
    const val KCG_WINDOW_LIST_OPTION_ALL = 0

    // kCGWindowListOptionIncludingWindow (CGWindow.h, 1 << 3): "Use only the
    // window specified by windowID to construct the image." Passing any other
    // value makes CGWindowListCreateImage composite the display instead of the
    // window's backing store (observed: full-display-width capture on the M4
    // mini's 1080p screen).
    const val KCG_WINDOW_LIST_OPTION_INCLUDE_WINDOW = 1 shl 3

    // kCGWindowImageBoundsIgnoreFraming (CGWindow.h, 1 << 0): exclude frame
    // ornamentation such as shadow. (1 << 1 is kCGWindowImageShouldBeOpaque,
    // which forces an opaque white background — not what the fork uses.)
    const val KCG_WINDOW_IMAGE_BOUNDS_IGNORE_FRAMING = 1 shl 0

    // CGEvent.h
    const val KCG_EVENT_LEFT_MOUSE_DOWN = 1
    const val KCG_EVENT_LEFT_MOUSE_UP = 2
    const val KCG_EVENT_MOUSE_MOVED = 5
    const val KCG_EVENT_LEFT_MOUSE_DRAGGED = 6
    const val KCG_MOUSE_BUTTON_LEFT = 0
    const val KCG_SESSION_EVENT_TAP = 1

    // CFString.h / CFNumber.h / CFURL.h
    const val KCF_STRING_ENCODING_UTF8 = 0x08000000
    const val KCF_NUMBER_FLOAT64_TYPE = 6
    const val KCF_NUMBER_SINT32_TYPE = 3
    const val KCF_URL_POSIX_PATH_STYLE = 0
}

@Structure.FieldOrder("x", "y")
open class CGPoint : Structure() {
    @JvmField var x: Double = 0.0
    @JvmField var y: Double = 0.0

    // No @FieldOrder here: JNA collects it from the whole hierarchy, and a
    // second copy on the subclass doubles the field-order names. The parent's
    // annotation (and the declaration order) already fix the layout.
    class ByValue : CGPoint(), Structure.ByValue
}

@Structure.FieldOrder("width", "height")
open class CGSize : Structure() {
    @JvmField var width: Double = 0.0
    @JvmField var height: Double = 0.0

    class ByValue : CGSize(), Structure.ByValue
}

@Structure.FieldOrder("origin", "size")
open class CGRect : Structure() {
    @JvmField var origin: CGPoint = CGPoint()
    @JvmField var size: CGSize = CGSize()

    class ByValue : CGRect(), Structure.ByValue
}

@Structure.FieldOrder("location", "length")
open class CFRange : Structure() {
    @JvmField var location: Long = 0
    @JvmField var length: Long = 0

    class ByValue : CFRange(), Structure.ByValue
}

interface CoreGraphicsLibrary : Library {
    fun CGWindowListCopyWindowInfo(option: Int, windowID: Int): Pointer?

    fun CGWindowListCreateImage(rect: CGRect.ByValue, option: Int, windowID: Int, imageOption: Int): Pointer?

    fun CGImageRelease(image: Pointer?)

    fun CGEventCreateMouseEvent(source: Pointer?, eventType: Int, mousePos: CGPoint.ByValue, mouseButton: Int): Pointer?

    fun CGEventPost(tap: Int, event: Pointer?)
}

/**
 * PNG encoding lives in ImageIO, not CoreGraphics — CGImageDestination* are
 * exported by ImageIO.framework (verified by dlsym on the M4 mini). Keeping
 * them on a separate library avoids a dlsym miss against CoreGraphics.
 */
interface ImageIOLibrary : Library {
    fun CGImageDestinationCreateWithURL(url: Pointer?, typeName: Pointer?, count: Long, options: Pointer?): Pointer?

    fun CGImageDestinationAddImage(dest: Pointer?, image: Pointer?, properties: Pointer?): Boolean

    fun CGImageDestinationFinalize(dest: Pointer?): Boolean
}

interface CoreFoundationLibrary : Library {
    fun CFArrayGetCount(array: Pointer?): Long

    fun CFArrayGetValueAtIndex(array: Pointer?, index: Long): Pointer?

    fun CFDictionaryGetValue(dict: Pointer?, key: Pointer?): Pointer?

    fun CFStringCreateWithCString(alloc: Pointer?, cStr: String, encoding: Int): Pointer?

    fun CFStringGetLength(str: Pointer?): Long

    fun CFStringGetCharacters(str: Pointer?, range: CFRange.ByValue, buffer: ShortArray?)

    fun CFNumberGetValue(number: Pointer?, type: Int, valuePtr: DoubleArray): Boolean

    fun CFBooleanGetValue(boolean: Pointer?): Boolean

    fun CFURLCreateWithFileSystemPath(alloc: Pointer?, path: Pointer?, pathStyle: Int, isDirectory: Boolean): Pointer?

    fun CFRelease(cf: Pointer?)
}

/**
 * Loads the CoreGraphics/CoreFoundation frameworks. Tries the framework name
 * first (JNA resolves macOS framework names through its search path), then
 * the absolute framework binary.
 */
object Quartz {
    val coreGraphics: CoreGraphicsLibrary by lazy {
        load(
            "CoreGraphics",
            "/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics",
            CoreGraphicsLibrary::class.java,
        )
    }

    val coreFoundation: CoreFoundationLibrary by lazy {
        load(
            "CoreFoundation",
            "/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation",
            CoreFoundationLibrary::class.java,
        )
    }

    val imageIO: ImageIOLibrary by lazy {
        load(
            "ImageIO",
            "/System/Library/Frameworks/ImageIO.framework/ImageIO",
            ImageIOLibrary::class.java,
        )
    }

    private fun <T : Library> load(name: String, frameworkPath: String, type: Class<T>): T =
        try {
            Native.load(name, type)
        } catch (e: UnsatisfiedLinkError) {
            Native.load(frameworkPath, type)
        }
}

/**
 * The CFString keys of the window-info dictionaries CGWindowList returns.
 * Values are the literal key strings (hardware-verified through the fork's
 * PyObjC bridge, which reads the same dictionaries).
 */
object MirrorWindowKeys {
    val windowNumber: Pointer by lazy { key("kCGWindowNumber") }
    val ownerPid: Pointer by lazy { key("kCGWindowOwnerPID") }
    val ownerName: Pointer by lazy { key("kCGWindowOwnerName") }
    val bounds: Pointer by lazy { key("kCGWindowBounds") }
    val isOnscreen: Pointer by lazy { key("kCGWindowIsOnscreen") }

    // Keys inside the bounds dictionary
    val boundsX: Pointer by lazy { key("X") }
    val boundsY: Pointer by lazy { key("Y") }
    val boundsWidth: Pointer by lazy { key("Width") }
    val boundsHeight: Pointer by lazy { key("Height") }

    private fun key(value: String): Pointer =
        Quartz.coreFoundation.CFStringCreateWithCString(null, value, QuartzConstants.KCF_STRING_ENCODING_UTF8)
            ?: throw MirrorBridgeError("could not create CFString for window key '$value'")
}