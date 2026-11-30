package com.pawar47.scanly.core.common.perf

/**
 * Local, telemetry-free stage timing for one capture.
 *
 * The brief asks for debug instrumentation and forbids sending anything anywhere: this records
 * durations in memory for one capture, formats them once, and lets the caller put them in a debug log
 * through `ScanlyLog`. Nothing is stored, nothing is uploaded, and release builds do not log it at all.
 *
 * The clock is injectable so the formatting and the arithmetic are unit-tested with a fake clock
 * instead of a stopwatch: a timing helper whose own tests depend on real elapsed time is a flaky test
 * that says nothing.
 */
class CaptureProfiler private constructor(private val clock: () -> Long) {

    data class Stage(val name: String, val millis: Long)

    private val recorded = mutableListOf<Stage>()

    val stages: List<Stage> get() = recorded.toList()

    val totalMillis: Long get() = recorded.sumOf { it.millis }

    /** A starting point for [end]; nanoseconds, from the profiler's own clock. */
    fun mark(): Long = clock()

    /** Records the stage that began at [start]. Unknown names never reach here by construction. */
    fun end(name: String, start: Long) {
        recorded += Stage(name, ((clock() - start) / NANOS_PER_MILLI).coerceAtLeast(0L))
    }

    fun millisOf(name: String): Long = recorded.lastOrNull { it.name == name }?.millis ?: 0L

    /**
     * One line, in the order the stages ran, ending with the total.
     *
     * The stages are not summed from wall clock start to finish: a stage that overlaps another would be
     * counted twice, so the total is the sum of the stages and says as much.
     */
    fun report(): String = recorded.joinToString(separator = ", ") { stage ->
        "${stage.name} ${stage.millis} ms"
    } + ", total $totalMillis ms"

    companion object {
        private const val NANOS_PER_MILLI = 1_000_000L

        /** Production entry point; [clock] exists for tests only. */
        fun start(clock: () -> Long = System::nanoTime): CaptureProfiler = CaptureProfiler(clock)
    }
}
