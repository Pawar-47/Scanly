package com.pawar47.scanly.domain.scanner

import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mandatory capture scenarios that are expressible as logic, in the order the audit lists them.
 *
 * These are not a substitute for pointing a camera at paper: they say the decision rule is right,
 * not that the detector is. They do cover the failures that were reported — duplicate captures, no
 * capture after the first page, and captures fired from stale state.
 */
class CaptureGateTest {

    private fun quad(left: Float = 0.1f, top: Float = 0.1f, size: Float = 0.8f): Quad = Quad(
        topLeft = PointF2(left, top),
        topRight = PointF2(left + size, top),
        bottomRight = PointF2(left + size, top + size),
        bottomLeft = PointF2(left, top + size),
    )

    private val page = quad()

    /**
     * Feeds frames at 250 ms intervals and honours the contract the ViewModel implements: a
     * Capture decision is followed immediately by `onCaptured`.
     */
    private fun CaptureGate.drive(from: Long, count: Int, frame: Quad?): List<CaptureGate.Decision> =
        (0 until count).map { index ->
            val now = from + index * 250L
            val decision = onFrame(frame, now)
            if (decision == CaptureGate.Decision.Capture) onCaptured(frame, now)
            decision
        }

    private fun List<CaptureGate.Decision>.captures(): Int =
        count { it == CaptureGate.Decision.Capture }

    @Test
    fun `a steady page is captured exactly once`() {
        val gate = CaptureGate()

        val decisions = gate.drive(from = 0L, count = 6, frame = page)

        assertEquals(1, decisions.captures())
        assertEquals(CaptureGate.Decision.Capture, decisions[3])
    }

    @Test
    fun `nothing is captured without a page`() {
        val gate = CaptureGate()

        val decisions = gate.drive(from = 0L, count = 12, frame = null)

        assertEquals(0, decisions.captures())
        assertTrue(decisions.all { it == CaptureGate.Decision.NoPage })
    }

    @Test
    fun `a page that never settles is not captured`() {
        val gate = CaptureGate()
        val decisions = (0 until 12).map { index ->
            // 0.06 per frame walks well past the 0.035 stability tolerance every time.
            gate.onFrame(quad(left = 0.1f + index * 0.06f), index * 250L)
        }

        assertEquals(0, decisions.captures())
        assertTrue(decisions.all { it == CaptureGate.Decision.WaitingForStability })
    }

    @Test
    fun `a page that has been captured is not captured again while it stays put`() {
        val gate = CaptureGate()
        gate.drive(from = 0L, count = 4, frame = page)
        gate.onCaptured(page, 750L)

        val decisions = gate.drive(from = 1000L, count = 8, frame = page)

        assertEquals(0, decisions.captures())
        assertTrue(decisions.all { it == CaptureGate.Decision.HeldInPlace })
    }

    @Test
    fun `the next page in the same place is captured once the last one leaves`() {
        val gate = CaptureGate()
        gate.drive(from = 0L, count = 4, frame = page)
        gate.onCaptured(page, 750L)

        // The sheet is lifted: no page for over a second, which re-arms the gate.
        gate.drive(from = 1000L, count = 6, frame = null)

        // A new sheet, in the very same place.
        val decisions = gate.drive(from = 2500L, count = 5, frame = page)

        assertEquals(1, decisions.captures())
    }

    @Test
    fun `a brief occlusion does not let the same sheet be captured twice`() {
        val gate = CaptureGate()
        gate.drive(from = 0L, count = 4, frame = page)
        gate.onCaptured(page, 750L)

        // A hand passes over the camera for 250 ms — shorter than the re-arm window.
        gate.onFrame(null, 1000L)

        val decisions = gate.drive(from = 1200L, count = 4, frame = page)

        assertEquals(0, decisions.captures())
        assertTrue(decisions.all { it == CaptureGate.Decision.HeldInPlace })
    }

    @Test
    fun `a different page right after a capture waits for the cooldown`() {
        val gate = CaptureGate()
        gate.drive(from = 0L, count = 4, frame = page)
        gate.onCaptured(page, 750L)

        // Silkily still, but 0.2 away from the captured sheet and inside the cooldown.
        val moved = quad(left = 0.3f, top = 0.3f, size = 0.5f)
        val decisions = gate.drive(from = 800L, count = 4, frame = moved)

        assertEquals(0, decisions.captures())
        assertTrue(decisions.all { it == CaptureGate.Decision.WaitingForStability })
    }

    @Test
    fun `a reset forgets the captured sheet`() {
        val gate = CaptureGate()
        gate.drive(from = 0L, count = 4, frame = page)
        gate.onCaptured(page, 750L)
        gate.reset()

        val decisions = gate.drive(from = 1000L, count = 5, frame = page)

        assertEquals(1, decisions.captures())
    }

    @Test
    fun `the same outline reports a zero corner delta`() {
        assertEquals(0f, CaptureGate.maxCornerDelta(page, page), 0.0001f)
        assertEquals(
            0.2f,
            CaptureGate.maxCornerDelta(page, quad(left = 0.3f, top = 0.3f, size = 0.6f)),
            0.0001f,
        )
    }
}
