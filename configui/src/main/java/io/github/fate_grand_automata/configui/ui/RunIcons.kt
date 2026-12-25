package io.github.fate_grand_automata.configui.ui

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Lean-path local copies of the glyphs used by the Run controls and the apple-refill rows.
 *
 * Pause and Stop live only in material-icons-extended, a very large dependency (~11,000 icon
 * classes) that Compose Desktop cannot strip with R8, so pulling it in would bloat build time and
 * the desktop distribution. To keep the Run controls from dragging in that dependency, these two
 * [ImageVector]s are copied verbatim from the Apache-2.0 licensed material-icons-extended 1.7.3
 * generated source — same geometry and rendering defaults as `Icons.Filled.Pause` /
 * `Icons.Filled.Stop` — built with the [materialIcon] / [materialPath] helpers that ship in
 * material-icons-core.
 *
 * FoodApple and Hexagram come from the Pictogrammers Material Design Icons set (also Apache 2.0);
 * their path data is vendored the same way, so neither icon set is a dependency.
 */
object RunIcons {
    val Pause: ImageVector by lazy {
        materialIcon(name = "Filled.Pause") {
            materialPath {
                moveTo(6.0f, 19.0f)
                horizontalLineToRelative(4.0f)
                lineTo(10.0f, 5.0f)
                lineTo(6.0f, 5.0f)
                verticalLineToRelative(14.0f)
                close()
                moveTo(14.0f, 5.0f)
                verticalLineToRelative(14.0f)
                horizontalLineToRelative(4.0f)
                lineTo(18.0f, 5.0f)
                horizontalLineToRelative(-4.0f)
                close()
            }
        }
    }

    val Stop: ImageVector by lazy {
        materialIcon(name = "Filled.Stop") {
            materialPath {
                moveTo(6.0f, 6.0f)
                horizontalLineToRelative(12.0f)
                verticalLineToRelative(12.0f)
                horizontalLineTo(6.0f)
                close()
            }
        }
    }

    /** food-apple glyph from the Pictogrammers Material Design Icons set (Apache 2.0). */
    val FoodApple: ImageVector by lazy {
        materialIcon(name = "FoodApple") {
            materialPath {
                moveTo(20.0f, 10.0f)
                curveTo(22.0f, 13.0f, 17.0f, 22.0f, 15.0f, 22.0f)
                curveTo(13.0f, 22.0f, 13.0f, 21.0f, 12.0f, 21.0f)
                curveTo(11.0f, 21.0f, 11.0f, 22.0f, 9.0f, 22.0f)
                curveTo(7.0f, 22.0f, 2.0f, 13.0f, 4.0f, 10.0f)
                curveTo(6.0f, 7.0f, 9.0f, 7.0f, 11.0f, 8.0f)
                verticalLineTo(5.0f)
                curveTo(5.38f, 8.07f, 4.11f, 3.78f, 4.11f, 3.78f)
                curveTo(4.11f, 3.78f, 6.77f, 0.19f, 11.0f, 5.0f)
                verticalLineTo(3.0f)
                horizontalLineTo(13.0f)
                verticalLineTo(8.0f)
                curveTo(15.0f, 7.0f, 18.0f, 7.0f, 20.0f, 10.0f)
                close()
            }
        }
    }

    /** hexagram glyph from the Pictogrammers Material Design Icons set (Apache 2.0). */
    val Hexagram: ImageVector by lazy {
        materialIcon(name = "Hexagram") {
            materialPath {
                moveTo(14.5f, 7.66f)
                lineTo(20.64f, 6.97f)
                lineTo(17.0f, 12.0f)
                lineTo(20.68f, 16.97f)
                lineTo(14.5f, 16.32f)
                lineTo(12.03f, 22.0f)
                lineTo(9.5f, 16.34f)
                lineTo(3.36f, 17.03f)
                lineTo(7.0f, 12.0f)
                lineTo(3.32f, 7.03f)
                lineTo(9.5f, 7.68f)
                lineTo(11.97f, 2.0f)
                lineTo(14.5f, 7.66f)
                close()
            }
        }
    }
}
