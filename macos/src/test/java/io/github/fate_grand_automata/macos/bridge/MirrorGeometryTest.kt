package io.github.fate_grand_automata.macos.bridge

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.bytedeco.opencv.global.opencv_core.CV_8UC1
import org.bytedeco.opencv.global.opencv_imgcodecs.imwrite
import org.bytedeco.opencv.opencv_core.Mat
import org.bytedeco.opencv.opencv_core.Scalar

/** Geometry ported from the fork's hardware-verified helpers; pure math, runs anywhere. */
class MirrorGeometryTest {
    @Test
    fun deriveContentBoxSubtractsChrome() {
        // 640pt content width + 2*7pt side chrome = 654pt window width, scale 2.0
        val box = deriveContentBox(654.0, 2.0)

        assertNotNull(box)
        assertEquals(14, box.x)   // 7pt * 2
        assertEquals(76, box.y)   // 38pt * 2
        assertEquals(1280, box.width)
        // 640 / (19.5/9) = 295.38pt -> *2 = 590.77 -> 591
        assertEquals(591, box.height)
    }

    @Test
    fun deriveContentBoxDegenerateReturnsNull() {
        assertNull(deriveContentBox(10.0, 2.0))  // narrower than the chrome alone
        assertNull(deriveContentBox(14.0, 2.0))  // exactly the chrome width -> no content
    }

    @Test
    fun backingScaleFromCapture() {
        assertEquals(2.0, backingScaleFromCapture(1280, 640.0))

        assertFailsWith<MirrorGeometryException> { backingScaleFromCapture(100, 640.0) }  // 0.156 <= 0.5
        assertFailsWith<MirrorGeometryException> { backingScaleFromCapture(4000, 640.0) } // 6.25 > 4.0
        assertFailsWith<MirrorGeometryException> { backingScaleFromCapture(1280, 0.0) }   // non-positive bounds
    }

    @Test
    fun pngDimensionsReadsIhdr() {
        val temp = File.createTempFile("geom-", ".png")
        try {
            // rows=50, cols=120 -> a 120x50 PNG
            val mat = Mat(50, 120, CV_8UC1, Scalar(0.0))
            assertTrue(imwrite(temp.absolutePath, mat))

            assertEquals(120 to 50, pngDimensions(temp))
        } finally {
            temp.delete()
        }
    }

    @Test
    fun pngDimensionsRejectsNonPng() {
        val temp = File.createTempFile("geom-", ".txt")
        try {
            temp.writeText("not a png at all")
            assertNull(pngDimensions(temp))
        } finally {
            temp.delete()
        }
    }

    @Test
    fun pngDimensionsRejectsTruncated() {
        val temp = File.createTempFile("geom-", ".png")
        try {
            val mat = Mat(50, 120, CV_8UC1, Scalar(0.0))
            assertTrue(imwrite(temp.absolutePath, mat))

            temp.writeBytes(temp.readBytes().copyOf(10))
            assertNull(pngDimensions(temp))
        } finally {
            temp.delete()
        }
    }

    @Test
    fun windowGeometryMapsContentPixelsToScreenPoints() {
        val geometry = WindowGeometry(1, MIRROR_OWNER, WindowBounds(100.0, 50.0, 654.0, 376.0), 2.0)

        assertEquals(1308, geometry.windowWidthPx)   // round(654 * 2)
        assertEquals(752, geometry.windowHeightPx)   // round(376 * 2)
        assertEquals(1280, geometry.contentWidthPx)
        assertEquals(591, geometry.contentHeightPx)

        val origin = geometry.toScreen(0, 0)
        assertEquals(107.0, origin[0])  // 100 + 14/2
        assertEquals(88.0, origin[1])   // 50 + 76/2

        val far = geometry.toScreen(1280, 591)
        assertEquals(100.0 + (14 + 1280) / 2.0, far[0])  // 754.0
        assertEquals(50.0 + (76 + 591) / 2.0, far[1])    // 383.5
    }

    @Test
    fun windowGeometryRejectsDegenerateBounds() {
        assertFailsWith<MirrorGeometryException> {
            WindowGeometry(1, MIRROR_OWNER, WindowBounds(0.0, 0.0, 10.0, 10.0), 2.0)
        }
    }

    @Test
    fun contentBoxEquality() {
        assertContentEquals(
            intArrayOf(14, 76, 1280, 591),
            intArrayOf(
                requireNotNull(deriveContentBox(654.0, 2.0)).x,
                requireNotNull(deriveContentBox(654.0, 2.0)).y,
                requireNotNull(deriveContentBox(654.0, 2.0)).width,
                requireNotNull(deriveContentBox(654.0, 2.0)).height,
            ),
        )
    }
}