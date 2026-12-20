package io.github.fate_grand_automata.macos.bridge

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Session watchdog logic with injected seams — runs anywhere, no macOS needed.
 * Mirrors the fork's MirrorSession semantics: probe verdicts, black-frame
 * streak, recovery, halt-loudly-on-auth.
 */
class MirrorSessionTest {
    private fun window(id: Int = 42) = MirroringWindow(
        windowId = id,
        pid = 1,
        owner = MIRROR_OWNER,
        bounds = WindowBounds(0.0, 0.0, 640.0, 360.0),
        onscreen = true,
        ghost = false,
    )

    private fun session(
        finder: () -> MirroringWindow?,
        capturer: (Int) -> CapturedFrameVerdict?,
        runner: (List<String>) -> Unit = { },
        sleeper: (Long) -> Unit = { },
        maxBlackFrames: Int = 5,
    ) = MirrorSession(
        finder = finder,
        capturer = capturer,
        runner = runner,
        sleeper = sleeper,
        maxBlackFrames = maxBlackFrames,
    )

    @Test
    fun probeOkWithFreshFrame() {
        var captured = 0
        val session = session(
            finder = { window() },
            capturer = { captured++; CapturedFrameVerdict(brightness = 120.0, identity = "frame-$captured") },
        )

        assertEquals(MirrorSessionVerdicts.OK, session.probe())
        assertEquals(1, captured)
    }

    @Test
    fun probeDroppedWithoutWindow() {
        val session = session(finder = { null }, capturer = { CapturedFrameVerdict(120.0, "x") })

        assertEquals(MirrorSessionVerdicts.DROPPED, session.probe())
    }

    @Test
    fun probeDroppedWhileBelowBlackStreakThreshold() {
        val session = session(
            finder = { window() },
            capturer = { CapturedFrameVerdict(brightness = 5.0, identity = "black") },
            maxBlackFrames = 3,
        )

        // Transient black frames: DROPPED until the streak reaches the threshold
        assertEquals(MirrorSessionVerdicts.DROPPED, session.probe())
        assertEquals(MirrorSessionVerdicts.DROPPED, session.probe())
    }

    @Test
    fun probeAuthRequiredWhenRecoveryLeavesSessionBlack() {
        // Streak of 2 black frames triggers recovery; the reopened session is
        // still black, so the verdict is AUTH_REQUIRED, never a blind tap.
        val session = session(
            finder = { window() },
            capturer = { CapturedFrameVerdict(brightness = 5.0, identity = "black") },
            maxBlackFrames = 2,
        )

        assertEquals(MirrorSessionVerdicts.DROPPED, session.probe())
        assertEquals(MirrorSessionVerdicts.AUTH_REQUIRED, session.probe())
    }

    @Test
    fun probeAuthRequiredWhenRecoveryFindsNoWindow() {
        var calls = 0
        val session = session(
            // First probe sees the window; recovery's finder does not
            finder = { if (calls++ == 0) window() else null },
            capturer = { CapturedFrameVerdict(brightness = 5.0, identity = "black") },
            maxBlackFrames = 1,
        )

        assertEquals(MirrorSessionVerdicts.AUTH_REQUIRED, session.probe())
    }

    @Test
    fun probeOkAfterRecoveryWithFreshFrame() {
        var captured = 0
        val session = session(
            finder = { window() },
            capturer = {
                captured++
                // Two black frames, then a fresh bright one after recovery
                if (captured <= 2) CapturedFrameVerdict(brightness = 5.0, identity = "black-$captured")
                else CapturedFrameVerdict(brightness = 120.0, identity = "fresh-$captured")
            },
            maxBlackFrames = 2,
        )

        assertEquals(MirrorSessionVerdicts.DROPPED, session.probe())
        assertEquals(MirrorSessionVerdicts.OK, session.probe())
    }

    @Test
    fun frozenSessionCountsAsBlack() {
        // Same identity twice = frozen session, even at healthy brightness
        val session = session(
            finder = { window() },
            capturer = { CapturedFrameVerdict(brightness = 120.0, identity = "frozen") },
            maxBlackFrames = 2,
        )

        assertEquals(MirrorSessionVerdicts.OK, session.probe())
        assertEquals(MirrorSessionVerdicts.DROPPED, session.probe())
    }

    @Test
    fun nullCaptureCountsAsBlack() {
        val session = session(
            finder = { window() },
            capturer = { null },
            maxBlackFrames = 1,
        )

        assertEquals(MirrorSessionVerdicts.AUTH_REQUIRED, session.probe())
    }

    @Test
    fun recoverRunsOwnerCommandAndPollsFinder() {
        val commands = mutableListOf<List<String>>()
        var polls = 0
        val session = session(
            finder = { if (++polls >= 3) window() else null },
            capturer = { CapturedFrameVerdict(120.0, "x") },
            runner = { commands.add(it) },
            sleeper = { },
        )

        assertTrue(session.recover())
        assertEquals(listOf(listOf("open", "-a", MIRROR_OWNER)), commands)
        assertEquals(3, polls)
    }

    @Test
    fun recoverFailsAfterTimeout() {
        val session = session(
            finder = { null },
            capturer = { CapturedFrameVerdict(120.0, "x") },
            sleeper = { },
        )

        assertFalse(session.recover())
    }

    @Test
    fun ensureOkReturnsOnHealthySession() {
        val session = session(
            finder = { window() },
            capturer = { CapturedFrameVerdict(brightness = 120.0, identity = "fresh") },
        )

        session.ensureOk()
    }

    @Test
    fun ensureOkHaltsLoudlyOnAuthPrompt() {
        val session = session(
            finder = { window() },
            capturer = { CapturedFrameVerdict(brightness = 5.0, identity = "black") },
            maxBlackFrames = 1,
        )

        assertFailsWith<MirrorSessionError> { session.ensureOk() }
    }
}