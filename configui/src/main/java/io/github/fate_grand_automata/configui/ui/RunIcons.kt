package io.github.fate_grand_automata.configui.ui

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Lean-path local copies of the Material Icons "pause" and "stop" filled glyphs.
 *
 * Pause and Stop live only in material-icons-extended, a very large dependency (~11,000 icon
 * classes) that Compose Desktop cannot strip with R8, so pulling it in would bloat build time and
 * the desktop distribution. To keep the Run controls from dragging in that dependency, these two
 * [ImageVector]s are copied verbatim from the Apache-2.0 licensed material-icons-extended 1.7.3
 * generated source — same geometry and rendering defaults as `Icons.Filled.Pause` /
 * `Icons.Filled.Stop` — built with the [materialIcon] / [materialPath] helpers that ship in
 * material-icons-core.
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
}
