package com.pawar47.scanly.domain.scanner

import com.pawar47.scanly.domain.model.PointF2
import com.pawar47.scanly.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The frame-quality veto in the capture gate.
 *
 * Separate from [CaptureGateTest] because it answers a different question: not "is the page still
 * enough", but "may a still page be taken at all". The rule that matters here is that a bad frame
 * must not *restart* the stability window — otherwise recovering the focus would cost the user
 * another half second of holding the page down.
 */
class CaptureGateQualityTest {

    private val page = Quad(
        topLeft = PointF2(0.1f, 0.1f),
        topRight = PointF2(0.9f, 0.1f),
        bottomRight = PointF2(0.9f, 0.9f),
        bottomLeft = PointF2(0.1f, 0.9f),
    )

    @Test
    fun `a still page is never captured while the frame is unusable`() {
        val gate = CaptureGate()

        val decisions = (0 until 8).map { index ->
            gate.onFrame(page, index * 250L, qualityOk = false)
        }

        assertTrue(decisions.none { it == CaptureGate.Decision.Capture })
        assertTrue(decisions.all { it == CaptureGate.Decision.WaitingForStability })
    }

    @Test
    fun `the shutter fires as soon as the frame becomes usable`() {
        val gate = CaptureGate()
        (0 until 6).forEach { index -> gate.onFrame(page, index * 250L, qualityOk = false) }

        // The stability window was never restarted, so the first good frame captures.
        assertEquals(CaptureGate.Decision.Capture, gate.onFrame(page, 1500L, qualityOk = true))
    }

    @Test
    fun `quality does not let a page that is out of view be captured`() {
        val gate = CaptureGate()

        val decisions = (0 until 6).map { index -> gate.onFrame(null, index * 250L, qualityOk = true) }

        assertTrue(decisions.all { it == CaptureGate.Decision.NoPage })
    }
}
