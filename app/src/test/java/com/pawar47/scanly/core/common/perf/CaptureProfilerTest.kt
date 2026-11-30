package com.pawar47.scanly.core.common.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The capture profiler, with a fake clock.
 *
 * Real elapsed time is never used, so these cannot flake: the arithmetic and the line format are what
 * they check, which is exactly the part that could be wrong.
 */
class CaptureProfilerTest {

    private class Clock(private var value: Long = 0L) {
        fun now(): Long = value
        fun advance(millis: Long) {
            value += millis * 1_000_000L
        }
    }

    @Test
    fun `each stage is timed from its own mark`() {
        val clock = Clock()
        val profiler = CaptureProfiler.start(clock::now)

        val detect = profiler.mark()
        clock.advance(42)
        profiler.end("detect", detect)

        val enhance = profiler.mark()
        clock.advance(318)
        profiler.end("enhance", enhance)

        assertEquals(42L, profiler.millisOf("detect"))
        assertEquals(318L, profiler.millisOf("enhance"))
        assertEquals(360L, profiler.totalMillis)
    }

    @Test
    fun `the report lists the stages in the order they ran and ends with the total`() {
        val clock = Clock()
        val profiler = CaptureProfiler.start(clock::now)

        val detect = profiler.mark()
        clock.advance(5)
        profiler.end("detect", detect)
        val warp = profiler.mark()
        clock.advance(20)
        profiler.end("warp", warp)

        assertEquals("detect 5 ms, warp 20 ms, total 25 ms", profiler.report())
        assertEquals(listOf("detect", "warp"), profiler.stages.map { it.name })
    }

    @Test
    fun `an empty profiler still reports a total`() {
        val profiler = CaptureProfiler.start { 0L }

        assertEquals(0L, profiler.totalMillis)
        assertEquals(", total 0 ms", profiler.report())
        assertEquals(0L, profiler.millisOf("detect"))
    }

    @Test
    fun `a clock that stands still never produces a negative duration`() {
        val profiler = CaptureProfiler.start { 0L }
        val start = profiler.mark()

        profiler.end("detect", 1_000_000L)

        assertTrue(profiler.millisOf("detect") >= 0L)
        assertTrue(start == 0L)
    }

    @Test
    fun `stages is a copy so a later stage cannot change a list already read`() {
        val clock = Clock()
        val profiler = CaptureProfiler.start(clock::now)
        val before = profiler.stages

        val detect = profiler.mark()
        clock.advance(3)
        profiler.end("detect", detect)

        assertTrue(before.isEmpty())
        assertEquals(1, profiler.stages.size)
    }
}
