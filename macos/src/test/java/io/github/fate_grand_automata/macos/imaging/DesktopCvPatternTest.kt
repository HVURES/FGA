package io.github.fate_grand_automata.macos.imaging

import io.github.fate_grand_automata.macos.bridge.MirrorCaptureException
import io.github.lib_automata.Region
import io.github.lib_automata.Size
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.bytedeco.opencv.global.opencv_core.CV_8UC1
import org.bytedeco.opencv.global.opencv_imgcodecs.imwrite
import org.bytedeco.opencv.global.opencv_imgproc.LINE_8
import org.bytedeco.opencv.global.opencv_imgproc.rectangle
import org.bytedeco.opencv.opencv_core.Mat
import org.bytedeco.opencv.opencv_core.Point
import org.bytedeco.opencv.opencv_core.Scalar

/**
 * Desktop pattern matching over bytedeco OpenCV, exercised on synthetic images
 * with known geometry. Runs on any OS the OpenCV natives jar ships for.
 */
class DesktopCvPatternTest {
    private fun filledMat(width: Int, height: Int, value: Double): Mat =
        Mat(height, width, CV_8UC1, Scalar(value))

    @Test
    fun decodesPngFromDisk() {
        val temp = File.createTempFile("pattern-", ".png")
        try {
            assertTrue(imwrite(temp.absolutePath, filledMat(120, 50, 255.0)))

            DesktopCvPattern.fromFile(temp, isColor = false, tag = "test").use { pattern ->
                assertEquals(120, pattern.width)
                assertEquals(50, pattern.height)
                assertEquals("test", pattern.tag)
            }
        } finally {
            temp.delete()
        }
    }

    @Test
    fun undecodableFileThrows() {
        val temp = File.createTempFile("pattern-", ".txt")
        try {
            temp.writeText("not a png")
            assertFailsWith<MirrorCaptureException> {
                DesktopCvPattern.fromFile(temp, isColor = false)
            }
        } finally {
            temp.delete()
        }
    }

    @Test
    fun findMatchesLocatesTemplateAtKnownPosition() {
        // 200x200 white scene with a black square at (70,70)-(90,90)
        val scene = filledMat(200, 200, 255.0)
        rectangle(scene, Point(70, 70), Point(90, 90), Scalar(0.0), -1, LINE_8, 0)

        // 60x60 template: white with the same black square 20px inside its origin
        val template = filledMat(60, 60, 255.0)
        rectangle(template, Point(20, 20), Point(40, 40), Scalar(0.0), -1, LINE_8, 0)

        DesktopCvPattern(scene, tag = "scene").use { screenshot ->
            DesktopCvPattern(template, tag = "template").use { templatePattern ->
                val matches = screenshot.findMatches(templatePattern, 0.99).toList()

                assertEquals(1, matches.size)
                val match = matches[0]
                // The square sits at (70,70), 20px inside the template -> origin (50,50)
                assertEquals(50, match.region.x)
                assertEquals(50, match.region.y)
                assertTrue(match.score > 0.99)
            }
        }
    }

    @Test
    fun findMatchesReturnsEveryDistinctOccurrence() {
        val scene = filledMat(200, 200, 255.0)
        rectangle(scene, Point(20, 20), Point(40, 40), Scalar(0.0), -1, LINE_8, 0)
        rectangle(scene, Point(140, 140), Point(160, 160), Scalar(0.0), -1, LINE_8, 0)

        val template = filledMat(60, 60, 255.0)
        rectangle(template, Point(20, 20), Point(40, 40), Scalar(0.0), -1, LINE_8, 0)

        DesktopCvPattern(scene, tag = "scene").use { screenshot ->
            DesktopCvPattern(template, tag = "template").use { templatePattern ->
                val regions = screenshot.findMatches(templatePattern, 0.99)
                    .map { it.region }
                    .toSet()

                // Flood-fill suppression keeps both far-apart occurrences
                assertEquals(setOf(Region(0, 0, 60, 60), Region(120, 120, 60, 60)), regions)
            }
        }
    }

    @Test
    fun findBestMatchReturnsNullBelowSimilarity() {
        val scene = filledMat(200, 200, 255.0)  // no square at all
        val template = filledMat(60, 60, 255.0)
        rectangle(template, Point(20, 20), Point(40, 40), Scalar(0.0), -1, LINE_8, 0)

        DesktopCvPattern(scene).use { screenshot ->
            DesktopCvPattern(template).use { templatePattern ->
                assertEquals(null, screenshot.findBestMatch(templatePattern, 0.99))
            }
        }
    }

    @Test
    fun thresholdBinarizes() {
        DesktopCvPattern(filledMat(50, 50, 200.0)).use { gray ->
            gray.threshold(0.6).use { binary ->
                assertTrue(binary.isWhite())  // 200 >= 0.6*255 = 153
            }
        }

        DesktopCvPattern(filledMat(50, 50, 100.0)).use { gray ->
            gray.threshold(0.6).use { binary ->
                assertTrue(binary.isBlack())  // 100 < 153
            }
        }
    }

    @Test
    fun isWhiteAndIsBlack() {
        DesktopCvPattern(filledMat(10, 10, 255.0)).use { assertTrue(it.isWhite()) }
        DesktopCvPattern(filledMat(10, 10, 0.0)).use { assertTrue(it.isBlack()) }
        DesktopCvPattern(filledMat(10, 10, 128.0)).use { mixed ->
            assertTrue(!mixed.isWhite() && !mixed.isBlack())
        }
    }

    @Test
    fun resizeProducesRequestedDimensions() {
        DesktopCvPattern(filledMat(100, 100, 255.0)).use { original ->
            original.resize(Size(50, 25)).use { smaller ->
                assertEquals(50, smaller.width)
                assertEquals(25, smaller.height)
            }

            original.resize(Size(200, 100)).use { larger ->
                assertEquals(200, larger.width)
                assertEquals(100, larger.height)
            }
        }
    }

    @Test
    fun cropClipsToImageBounds() {
        DesktopCvPattern(filledMat(100, 100, 255.0)).use { original ->
            original.crop(Region(10, 10, 30, 30)).use { cropped ->
                assertEquals(30, cropped.width)
                assertEquals(30, cropped.height)
            }

            // A region past the edge is clipped, not padded
            original.crop(Region(80, 80, 50, 50)).use { clipped ->
                assertEquals(20, clipped.width)
                assertEquals(20, clipped.height)
            }
        }
    }

    @Test
    fun saveWritesPng() {
        DesktopCvPattern(filledMat(30, 30, 255.0)).use { pattern ->
            val bytes = ByteArrayOutputStream()
            pattern.save(bytes)

            val png = bytes.toByteArray()
            // PNG magic signature (0x89 ...; 0x89 as a signed byte is -119)
            assertContentEquals(
                byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10).toList(),
                png.take(8),
            )
        }
    }

    @Test
    fun fillTextFillsOutlinedText() {
        // A white rectangular ring on black — same topology as an outlined digit:
        // outer block [40,20]-[160,80] filled white, interior [60,40]-[140,60] punched black.
        val img = filledMat(200, 100, 0.0)
        rectangle(img, Point(40, 20), Point(160, 80), Scalar(255.0), -1, LINE_8, 0)
        rectangle(img, Point(60, 40), Point(140, 60), Scalar(0.0), -1, LINE_8, 0)

        DesktopCvPattern(img, tag = "outlined").use { outlined ->
            outlined.threshold(0.5).use { binary ->
                binary.fillText().use { filled ->
                    // Exterior and interior stay white; the stroke becomes black
                    filled.crop(Region(0, 0, 20, 10)).use { assertTrue(it.isWhite()) }    // exterior
                    filled.crop(Region(80, 45, 40, 10)).use { assertTrue(it.isWhite()) }  // interior
                    filled.crop(Region(90, 25, 20, 10)).use { assertTrue(it.isBlack()) }  // top stroke band
                    filled.crop(Region(45, 45, 10, 10)).use { assertTrue(it.isBlack()) }  // left stroke band
                }
            }
        }
    }

    @Test
    fun fillTextOnSolidImageStaysSolid() {
        DesktopCvPattern(filledMat(50, 50, 255.0)).use { solid ->
            solid.threshold(0.5).use { binary ->
                binary.fillText().use { filled ->
                    assertTrue(filled.isWhite())
                }
            }
        }
    }
}