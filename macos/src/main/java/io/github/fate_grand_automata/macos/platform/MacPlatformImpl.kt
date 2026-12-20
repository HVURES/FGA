package io.github.fate_grand_automata.macos.platform

import io.github.fate_grand_automata.macos.bridge.WindowGeometry
import io.github.fate_grand_automata.macos.imaging.DesktopCvPattern
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import io.github.lib_automata.HighlightColor
import io.github.lib_automata.Pattern
import io.github.lib_automata.PlatformImpl
import io.github.lib_automata.PlatformPrefs
import io.github.lib_automata.Region
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlin.time.Duration

/**
 * Platform implementation for a headless macOS host driving iPhone Mirroring.
 *
 * windowRegion is the Mirroring window's CONTENT box in screen pixels: the
 * iPhone renders at 19.5:9 inside the window chrome, and FGA's
 * FgoGameAreaManager treats areas wider than 18:9 as full-bleed, so the whole
 * content box is the game area. Script coordinates map onto it through
 * libautomata's Transformer.
 */
class MacPlatformImpl @Inject constructor(
    geometry: WindowGeometry,
    private val preferences: IPreferences,
) : PlatformImpl {
    private companion object {
        val log = Logger.getLogger("MacPlatformImpl")
    }

    override val windowRegion = Region(0, 0, geometry.contentWidthPx, geometry.contentHeightPx)

    override val canLongSwipe = true

    override val prefs: PlatformPrefs get() = preferences.platformPrefs

    override fun getResizableBlankPattern(): Pattern = DesktopCvPattern()

    /** Headless: no overlay UI to draw. Leaves a trace at FINE so debugMode still works. */
    override fun highlight(region: Region, duration: Duration, color: HighlightColor) {
        if (log.isLoggable(Level.FINE)) {
            log.fine("highlight skipped (headless): $region $color $duration")
        }
    }
}