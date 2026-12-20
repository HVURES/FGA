package io.github.fate_grand_automata.macos.imaging

import io.github.fate_grand_automata.macos.bridge.MirrorCaptureException
import io.github.lib_automata.Match
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.lib_automata.Size
import org.bytedeco.opencv.global.opencv_core.bitwise_not
import org.bytedeco.opencv.global.opencv_core.minMaxLoc
import org.bytedeco.opencv.global.opencv_imgcodecs.IMREAD_COLOR
import org.bytedeco.opencv.global.opencv_imgcodecs.IMREAD_GRAYSCALE
import org.bytedeco.opencv.global.opencv_imgcodecs.imread
import org.bytedeco.opencv.global.opencv_imgcodecs.imwrite
import org.bytedeco.opencv.global.opencv_imgproc.CHAIN_APPROX_SIMPLE
import org.bytedeco.opencv.global.opencv_imgproc.FLOODFILL_FIXED_RANGE
import org.bytedeco.opencv.global.opencv_imgproc.FLOODFILL_MASK_ONLY
import org.bytedeco.opencv.global.opencv_imgproc.INTER_AREA
import org.bytedeco.opencv.global.opencv_imgproc.INTER_CUBIC
import org.bytedeco.opencv.global.opencv_imgproc.RETR_TREE
import org.bytedeco.opencv.global.opencv_imgproc.THRESH_BINARY
import org.bytedeco.opencv.global.opencv_imgproc.TM_CCOEFF_NORMED
import org.bytedeco.opencv.global.opencv_imgproc.findContours
import org.bytedeco.opencv.global.opencv_imgproc.floodFill
import org.bytedeco.opencv.global.opencv_imgproc.matchTemplate
import org.bytedeco.opencv.global.opencv_imgproc.resize
import org.bytedeco.opencv.global.opencv_imgproc.threshold
import org.bytedeco.opencv.opencv_core.Mat
import org.bytedeco.opencv.opencv_core.MatVector
import org.bytedeco.opencv.opencv_core.Point
import org.bytedeco.opencv.opencv_core.Rect
import org.bytedeco.opencv.opencv_core.Scalar
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.logging.Logger
import org.bytedeco.opencv.opencv_core.Size as CvSize

/**
 * Desktop [Pattern] over bytedeco OpenCV, ported 1:1 from the Android app's
 * DroidCvPattern: same interpolation rules (INTER_AREA shrinking, INTER_CUBIC
 * enlarging), TM_CCOEFF_NORMED matching with flood-fill suppression, the same
 * isWhite/isBlack cutoffs and hole-filling OCR prep. Android specifics are
 * replaced: PNG IO via imwrite/imread instead of Bitmap, file/stream decoding
 * instead of assets, and cols()/rows() instead of Android's width()/height().
 */
class DesktopCvPattern(
    private var mat: Mat = Mat(),
    private val ownsMat: Boolean = true,
    override var tag: String = "",
) : Pattern {
    companion object {
        private val log = Logger.getLogger("DesktopCvPattern")

        /** Decodes a PNG from disk; grayscale when [isColor] is false. Throws when undecodable. */
        fun fromFile(file: File, isColor: Boolean, tag: String = ""): DesktopCvPattern {
            val flags = if (isColor) IMREAD_COLOR else IMREAD_GRAYSCALE
            val loaded = imread(file.absolutePath, flags)

            if (loaded.empty()) {
                loaded.release()
                throw MirrorCaptureException("could not decode image: ${file.absolutePath}")
            }

            return DesktopCvPattern(loaded, tag = tag)
        }

        /** Decodes a PNG from a stream via a temp file; grayscale when [isColor] is false. */
        fun fromStream(stream: InputStream, isColor: Boolean, tag: String = ""): DesktopCvPattern {
            val temp = File.createTempFile("fga-pattern-", ".png")
            try {
                temp.outputStream().use(stream::copyTo)
                return fromFile(temp, isColor, tag)
            } finally {
                temp.delete()
            }
        }
    }

    override fun toString() = tag.ifBlank { super.toString() }

    override fun close() {
        if (ownsMat) {
            mat.release()
        }
    }

    /**
     * Shrinks with INTER_AREA, which the templates' similarity thresholds are tuned for. Enlarges
     * with INTER_CUBIC, since INTER_AREA enlarges blockily and that breaks OCR of upscaled text.
     */
    private fun resizeInto(target: Mat, source: Mat, size: Size) {
        val isEnlarging = size.width > source.cols()
        val interpolation = if (isEnlarging) INTER_CUBIC else INTER_AREA

        resize(
            source,
            target,
            CvSize(size.width, size.height),
            0.0,
            0.0,
            interpolation,
        )
    }

    override fun resize(size: Size): Pattern {
        val resizedMat = Mat().apply { resizeInto(this, mat, size) }

        return DesktopCvPattern(resizedMat, tag = tag)
    }

    override fun resize(target: Pattern, size: Size) {
        if (target is DesktopCvPattern) {
            resizeInto(target.mat, mat, size)
        }

        target.tag = tag
    }

    private fun match(template: Pattern): Mat? {
        if (template is DesktopCvPattern) {
            if (template.width <= width && template.height <= height) {
                val result = Mat()
                matchTemplate(mat, template.mat, result, TM_CCOEFF_NORMED)
                return result
            } else {
                log.fine("Skipped matching $template: region out of bounds")
            }
        }

        return null
    }

    override val width get() = mat.cols()
    override val height get() = mat.rows()

    /** Best score and location from a matchTemplate result map, via OpenCV's minMaxLoc out-params. */
    private fun bestOf(result: Mat): Pair<Double, Point> {
        val minVal = DoubleArray(1)
        val maxVal = DoubleArray(1)
        val minLoc = Point()
        val maxLoc = Point()

        minMaxLoc(result, minVal, maxVal, minLoc, maxLoc, null)

        return maxVal[0] to maxLoc
    }

    override fun findMatches(template: Pattern, similarity: Double) = sequence {
        val result = match(template)

        result?.use {
            while (true) {
                val (score, loc) = bestOf(it)

                if (score >= similarity) {
                    val region = Region(loc.x(), loc.y(), template.width, template.height)
                    val match = Match(region, score)

                    log.fine("Matched $template with a score of ${match.score}")
                    yield(match)

                    // Flood fill eliminates the problem of nearby points to a high similarity
                    // point also having high similarity
                    fillAt(it, loc, 0.3, 0.0)
                } else {
                    log.fine("Stopped matching $template at score ($score) < similarity ($similarity)")
                    break
                }
            }
        }
    }

    // Reads only the best score, so the result Mat is released before returning
    // instead of staying open in a suspended findMatches sequence
    override fun findBestMatch(template: Pattern, similarity: Double): Match? = match(template)?.use {
        val (score, loc) = bestOf(it)

        if (score >= similarity) {
            Match(
                Region(loc.x(), loc.y(), template.width, template.height),
                score,
            ).also { found -> log.fine("Matched $template with a score of ${found.score}") }
        } else {
            null
        }
    }

    override fun crop(region: Region): Pattern {
        val clippedRegion = Region(0, 0, width, height).clip(region)

        val rect = Rect(clippedRegion.x, clippedRegion.y, clippedRegion.width, clippedRegion.height)

        return DesktopCvPattern(Mat(mat, rect), tag = tag)
    }

    override fun save(stream: OutputStream) {
        val temp = File.createTempFile("fga-save-", ".png")
        try {
            if (!imwrite(temp.absolutePath, mat)) {
                throw MirrorCaptureException("PNG encoding failed for '$tag'")
            }

            temp.inputStream().use { it.copyTo(stream) }
        } finally {
            temp.delete()
        }
    }

    override fun copy() = DesktopCvPattern(mat.clone(), tag = tag)

    override fun threshold(value: Double): Pattern {
        val result = Mat()
        threshold(mat, result, value * 255, 255.0, THRESH_BINARY)

        return DesktopCvPattern(result, tag = "$tag[threshold=$value]")
    }

    override fun isWhite(): Boolean {
        val minVal = DoubleArray(1)
        val maxVal = DoubleArray(1)
        minMaxLoc(mat, minVal, maxVal, Point(), Point(), null)

        // 0 = black, 255 = white
        return minVal[0] >= 200
    }

    override fun isBlack(): Boolean {
        val minVal = DoubleArray(1)
        val maxVal = DoubleArray(1)
        minMaxLoc(mat, minVal, maxVal, Point(), Point(), null)

        // 0 = black, 255 = white
        return maxVal[0] <= 55
    }

    override fun floodFill(x: Double, y: Double, maxDiff: Double, newValue: Double): Pattern {
        fillAt(mat, Point(x.toInt(), y.toInt()), maxDiff, newValue)

        return this
    }

    /**
     * Fills in outlined text. Only use this on binary images produced by [threshold].
     */
    override fun fillText(): Pattern {
        val mask = Mat.zeros(CvSize(width + 2, height + 2), mat.type()).asMat()

        for (point in getPointInHoles(mat)) {
            fillMaskAt(mat, point, 255.0, mask)
        }

        bitwise_not(mask, mask)
        return DesktopCvPattern(mask)
    }

    /** Paints a blob of [newValue] around [startingPoint] (result-map suppression, image fill). */
    private fun fillAt(image: Mat, startingPoint: Point, maxDiff: Double, newValue: Double) {
        Mat().use { mask ->
            floodFill(
                image,
                mask,
                startingPoint,
                Scalar(newValue),
                Rect(),
                Scalar(maxDiff),
                Scalar(maxDiff),
                FLOODFILL_FIXED_RANGE,
            )
        }
    }

    /** Flood fills the mask instead of the image (hole interior marking). */
    private fun fillMaskAt(image: Mat, startingPoint: Point, newValue: Double, mask: Mat) {
        floodFill(
            image,
            mask,
            startingPoint,
            Scalar(newValue),
            Rect(),
            Scalar(0.0),
            Scalar(0.0),
            4 + (newValue.toInt() shl 8) + FLOODFILL_MASK_ONLY,
        )
    }

    /** Identifies the point in the hole with the lowest y value. */
    private fun findTopHolePoint(contour: Mat): Point {
        val points = contour.getIntBuffer()
        val pointCount = points.limit() / 2

        var topX = 0
        var topY = Int.MAX_VALUE
        for (index in 0 until pointCount) {
            val x = points[2 * index]
            val y = points[2 * index + 1]

            if (y < topY) {
                topX = x
                topY = y
            }
        }

        return Point(topX, topY + 1)
    }

    /**
     * Finds holes in outlined text and returns starting points for [fillMaskAt]. Hierarchy layout
     * per contour is [next, previous, firstChild, parent]; a top-level hole has a parent but no
     * grandparent.
     */
    private fun getPointInHoles(img: Mat): List<Point> {
        val contours = MatVector()
        val hierarchy = Mat()

        try {
            Mat().use { work ->
                bitwise_not(img, work)
                findContours(work, contours, hierarchy, RETR_TREE, CHAIN_APPROX_SIMPLE)
            }

            val holePoints = mutableListOf<Point>()
            for (index in 0 until contours.size().toInt()) {
                val contour = contours.get(index.toLong())
                try {
                    val parent = hierarchy.getIntBuffer()[index * 4 + 3]
                    // top level holes have a parent but no grandparent...
                    if (parent >= 0 && hierarchy.getIntBuffer()[parent * 4 + 3] < 0) {
                        holePoints.add(findTopHolePoint(contour))
                    }
                } finally {
                    contour.release()
                }
            }

            return holePoints
        } finally {
            hierarchy.release()
            contours.close()
        }
    }
}