package io.github.fate_grand_automata.macos.bridge

import kotlin.math.ceil
import kotlin.math.max

/** Probe/recover/ensure_ok verdicts. HALTED is reserved and never produced by [MirrorSession.probe]. */
object MirrorSessionVerdicts {
    const val OK = "OK"
    const val DROPPED = "DROPPED"
    const val AUTH_REQUIRED = "AUTH_REQUIRED"
    const val HALTED = "HALTED"
}

/** Raised when the mirroring session is unusable and cannot be trusted. */
class MirrorSessionError(message: String) : RuntimeException(message)

/**
 * What the session's capturer returns for one frame: mean brightness (0-255)
 * and an identity string for the frozen-session check (a hash of the captured
 * bytes). Null capture means "no frame".
 */
data class CapturedFrameVerdict(val brightness: Double, val identity: String)

/**
 * Watchdog for one iPhone Mirroring session: probe, recover, halt loudly.
 * Ported from the fork's MirrorSession (fgoMirror.py), with injectable seams
 * (finder/capturer/runner/sleeper) so tests run anywhere.
 *
 * probe() verdicts:
 *   OK             window present with a fresh, non-black frame
 *   DROPPED        no window, or a black/identical frame below the streak
 *                  threshold (transient, not conclusive)
 *   AUTH_REQUIRED  the black/identical streak reached max_black_frames and
 *                  recovery failed (or the re-probe is still black) — a
 *                  suspected auth prompt; the session halts, never taps
 *
 * Blackness is a HEURISTIC: capture null, mean brightness <= 10.0, or the
 * frame identical to the previously captured frame (frozen session). The fork
 * additionally compared raw frame bytes; this port hashes them into
 * [CapturedFrameVerdict.identity] instead, keeping the same check.
 *
 * Single-threaded: watchdog state is not lock-protected. The session NEVER
 * issues taps/drags/keys.
 */
class MirrorSession(
    private val finder: () -> MirroringWindow?,
    private val capturer: (windowId: Int) -> CapturedFrameVerdict?,
    private val runner: (argv: List<String>) -> Unit,
    private val owner: String = MIRROR_OWNER,
    private val pollIntervalMs: Long = 2000,
    private val maxBlackFrames: Int = 5,
    private val recoverTimeoutMs: Long = 30_000,
    private val sleeper: (millis: Long) -> Unit = { Thread.sleep(it) },
) {
    private companion object {
        /** Mean-brightness cutoff (0-255) for the black-frame heuristic. */
        const val BLACK_MEAN_THRESHOLD = 10.0
    }

    private var blackStreak = 0
    private var previousIdentity: String? = null

    /** One session verdict: OK, DROPPED, or AUTH_REQUIRED. Never taps. */
    fun probe(): String {
        val window = finder() ?: return MirrorSessionVerdicts.DROPPED

        if (captureIsFresh(window.windowId)) {
            blackStreak = 0
            return MirrorSessionVerdicts.OK
        }

        blackStreak += 1
        if (blackStreak < maxBlackFrames) {
            return MirrorSessionVerdicts.DROPPED
        }

        if (!recover()) {
            return MirrorSessionVerdicts.AUTH_REQUIRED
        }

        return reprobe()
    }

    /**
     * Reopen the Mirroring app and wait for its window; true on success.
     * Polls up to ceil(recoverTimeoutMs / pollIntervalMs) times.
     */
    fun recover(): Boolean {
        runner(listOf("open", "-a", owner))

        val attempts = max(1, ceil(recoverTimeoutMs.toDouble() / pollIntervalMs).toInt())
        for (i in 0 until attempts) {
            if (finder() != null) return true
            if (i < attempts - 1) sleeper(pollIntervalMs)
        }

        return false
    }

    /**
     * Block until the session is usable, or halt loudly; never taps.
     *
     * DROPPED recovers once; failure raises. AUTH_REQUIRED or HALTED raise
     * naming the state — a suspected auth prompt must never be tapped blindly.
     */
    fun ensureOk() {
        when (probe()) {
            MirrorSessionVerdicts.OK -> return
            MirrorSessionVerdicts.DROPPED -> if (!recover()) {
                throw MirrorSessionError("mirroring session dropped and recovery failed")
            }
            else -> throw MirrorSessionError(
                "mirroring session state ${probe()}: halting loudly without blind taps " +
                    "(a suspected auth prompt must never be tapped blindly)",
            )
        }
    }

    /** Capture windowId; true when the frame is neither black nor stale. Records the identity either way. */
    private fun captureIsFresh(windowId: Int): Boolean {
        val frame = capturer(windowId) ?: return false

        val black = frame.brightness <= BLACK_MEAN_THRESHOLD || frame.identity == previousIdentity
        previousIdentity = frame.identity

        return !black
    }

    /**
     * One post-recovery verdict: OK, or AUTH_REQUIRED. Reuses the full black
     * heuristic: a recovery that brings the window back but leaves the picture
     * frozen is still a wedged session, not OK.
     */
    private fun reprobe(): String {
        val window = finder() ?: return MirrorSessionVerdicts.AUTH_REQUIRED

        return if (captureIsFresh(window.windowId)) {
            blackStreak = 0
            MirrorSessionVerdicts.OK
        } else {
            MirrorSessionVerdicts.AUTH_REQUIRED
        }
    }
}