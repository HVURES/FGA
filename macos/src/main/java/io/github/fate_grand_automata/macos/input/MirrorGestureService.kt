package io.github.fate_grand_automata.macos.input

import io.github.fate_grand_automata.macos.bridge.MirrorBridge
import io.github.fate_grand_automata.macos.bridge.MirrorWindowException
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import io.github.lib_automata.GestureService
import io.github.lib_automata.Location
import java.util.logging.Logger
import javax.inject.Inject

/**
 * GestureService over iPhone Mirroring: maps FGA screen coordinates (the
 * content box in screen pixels) to real screen points using fresh window
 * geometry per command, activates the window, then injects via the session tap.
 *
 * Geometry is re-read per command — window id, bounds and zoom change between
 * runs, and mid-run when the window is resized — never cached across commands.
 * The backing scale comes from the capture cache, established by a read-only
 * probe capture before the first real capture.
 *
 * A missing window raises instead of becoming a silent no-op: input must never
 * land nowhere.
 */
class MirrorGestureService @Inject constructor(
    private val config: MirrorConfig,
    private val preferences: IPreferences,
) : GestureService {
    private companion object {
        val log = Logger.getLogger("MirrorGestures")
    }

    private val lock = Any()

    override fun click(location: Location, times: Int) = synchronized(lock) {
        val geometry = freshGeometry()
        MirrorBridge.activate(geometry.owner)

        for (tap in 0 until times) {
            if (tap > 0) Thread.sleep(preferences.gestures.clickDelay.inWholeMilliseconds)

            val point = geometry.toScreen(location.x, location.y)
            log.info("tap src=${location.x},${location.y} screen=${point[0]},${point[1]} holdMs=${config.holdMs}")
            MirrorBridge.tap(point[0], point[1], config.holdMs)
        }
    }

    override fun swipe(start: Location, end: Location) = synchronized(lock) {
        val geometry = freshGeometry()
        MirrorBridge.activate(geometry.owner)

        val from = geometry.toScreen(start.x, start.y)
        val to = geometry.toScreen(end.x, end.y)
        MirrorBridge.drag(from[0], from[1], to[0], to[1], config.dragSteps, config.dragStepDelayMs)
    }

    private fun freshGeometry() = MirrorBridge.freshGeometry(config.mirroringOwner, config.screensDir)
        ?: throw MirrorWindowException(
            "iPhone Mirroring window not found (owner '${config.mirroringOwner}'): " +
                "refusing to send gestures into nowhere",
        )

    override fun close() {
        // No native session resources held between runs.
    }
}