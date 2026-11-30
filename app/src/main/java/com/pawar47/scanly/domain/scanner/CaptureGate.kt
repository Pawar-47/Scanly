package com.pawar47.scanly.domain.scanner

import com.pawar47.scanly.domain.model.Quad
import kotlin.math.abs

/**
 * Decides when a page that is already visible should be captured without the shutter.
 *
 * This rule set used to live inside `ScannerViewModel`, where the only way to observe it was to
 * point a phone at paper. That is how the faults it now guards went unseen: a sheet captured twice,
 * the *next* sheet never captured because it was laid down in the same spot, and a capture fired off
 * a stability window left over from the previous page.
 *
 * The gate is driven by the caller with one decision per analysed frame and a clock value, so every
 * rule is exercised by `CaptureGateTest` on the JVM. It deliberately knows nothing about pixels: the
 * caller passes a quad only for a detection it already considers confident, and `null` for
 * everything else — no page, a weak guess, or a frame that failed to decode.
 *
 * What it cannot tell you is whether the detector found the right four corners in a real photo.
 * That needs a device and a labelled set of captures, and no unit test here is offered as a
 * substitute.
 */
class CaptureGate(
    private val stableWindowMs: Long = STABLE_WINDOW_MS,
    private val cooldownMs: Long = COOLDOWN_MS,
    private val stabilityTolerance: Float = STABILITY_TOLERANCE,
    private val sameDocumentTolerance: Float = SAME_DOCUMENT_TOLERANCE,
    private val minStableSamples: Int = MIN_STABLE_SAMPLES,
    private val rearmAfterMs: Long = REARM_AFTER_MS,
) {

    enum class Decision {
        /** No confident page in this frame. */
        NoPage,

        /** A page is there but has not been still long enough, or the cooldown is running. */
        WaitingForStability,

        /** The sheet that was just captured is still in place — do not capture it again. */
        HeldInPlace,

        /** Capture now. */
        Capture,
    }

    private var anchor: Quad? = null
    private var stableSince = 0L
    private var stableSamples = 0
    private var lastSeenAt: Long? = null
    private var lastCaptureAt: Long? = null
    private var heldQuad: Quad? = null

    /**
     * One analysed frame.
     *
     * [qualityOk] is the caller's verdict on the frame itself — focus, exposure, glare — from
     * `FrameQuality`. It is a default-true veto rather than a detector concern: this class decides
     * *when* a visible page may be taken, and a page can be perfectly still and still be a bad
     * capture. A frame that could not be measured passes `true`, so an unmeasurable frame leaves
     * the decision to the detector rather than silently disabling the shutter.
     */
    fun onFrame(quad: Quad?, now: Long, qualityOk: Boolean = true): Decision {
        if (quad == null) {
            anchor = null
            stableSince = 0L
            stableSamples = 0
            // A page out of view long enough has gone. The next one may be laid down exactly where
            // the last one was, so the "already captured" memory must expire — without it, a
            // multi-page scan stops dead after the first page.
            val seenAt = lastSeenAt
            if (seenAt == null || now - seenAt >= rearmAfterMs) heldQuad = null
            return Decision.NoPage
        }
        lastSeenAt = now

        val justCaptured = heldQuad
        if (justCaptured != null && maxCornerDelta(justCaptured, quad) < sameDocumentTolerance) {
            // Same sheet, still in place. Stability is not restarted here: when the sheet is lifted
            // the new one starts from its own anchor, not from this one.
            anchor = null
            stableSince = 0L
            stableSamples = 0
            return Decision.HeldInPlace
        }

        val capturedAt = lastCaptureAt
        if (capturedAt != null && now - capturedAt < cooldownMs) {
            return Decision.WaitingForStability
        }

        val previous = anchor
        if (previous == null || maxCornerDelta(previous, quad) >= stabilityTolerance) {
            anchor = quad
            stableSince = now
            stableSamples = 0
            return Decision.WaitingForStability
        }

        stableSamples++
        if (stableSamples < minStableSamples || now - stableSince < stableWindowMs) {
            return Decision.WaitingForStability
        }
        // The stability window is deliberately *not* restarted here. Focus and light come back on
        // their own, and making the user hold the page down for another half second after they do
        // would feel like the shutter had stopped working.
        if (!qualityOk) return Decision.WaitingForStability
        return Decision.Capture
    }

    /** Records a capture that has been taken, so the same sheet is not taken again. */
    fun onCaptured(quad: Quad?, now: Long) {
        heldQuad = quad
        lastCaptureAt = now
        if (quad != null) lastSeenAt = now
        anchor = null
        stableSince = 0L
        stableSamples = 0
    }

    /** A new session, a retake, or the user turning auto capture on: forget everything. */
    fun reset() {
        anchor = null
        stableSince = 0L
        stableSamples = 0
        lastSeenAt = null
        lastCaptureAt = null
        heldQuad = null
    }

    companion object {
        /** How long the page must stay still before the shutter fires on its own. */
        const val STABLE_WINDOW_MS = 500L

        /** Shortest gap between two automatic captures. */
        const val COOLDOWN_MS = 1500L

        /**
         * How far the corners may drift, as a fraction of the frame, and still count as still.
         *
         * It was 0.035, which a hand-held phone on a page it has aligned does not hold: the corners
         * of a 380 px analysis plane jitter by more than that between two frames simply because the
         * phone is not a tripod, so the window restarted before it could ever complete.
         */
        const val STABILITY_TOLERANCE = 0.05f

        /** How close two quads must be to count as the same sheet of paper. */
        const val SAME_DOCUMENT_TOLERANCE = 0.10f

        /**
         * Consecutive still frames required. Analysis runs at roughly four frames per second, so
         * this is a little over half a second of real stillness — long enough that a hand passing
         * through the frame does not trip it.
         */
        const val MIN_STABLE_SAMPLES = 3

        /** How long the page must be out of view before the same position may be captured again. */
        const val REARM_AFTER_MS = 900L

        /** Largest corner movement between two quads, as a fraction of the frame. */
        fun maxCornerDelta(first: Quad, second: Quad): Float {
            val a = first.points
            val b = second.points
            var delta = 0f
            for (index in 0 until 4) {
                delta = maxOf(
                    delta,
                    abs(a[index].x - b[index].x),
                    abs(a[index].y - b[index].y),
                )
            }
            return delta
        }
    }
}
