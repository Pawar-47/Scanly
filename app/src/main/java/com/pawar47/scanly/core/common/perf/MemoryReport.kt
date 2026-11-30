package com.pawar47.scanly.core.common.perf

/**
 * Used heap, as one number, for the debug log line beside the stage timings.
 *
 * Deliberately the plain runtime figure rather than a profiler: it needs no permission, no library and no
 * Android API, and it answers the one question a capture raises — how much does a page cost in memory. Peak
 * heap and per-allocation accounting are a different measurement and are not claimed here.
 */
object MemoryReport {

    /** Used heap in MiB, or 0 when the runtime reports nothing usable. */
    fun usedMegabytes(): Long {
        val runtime = Runtime.getRuntime()
        val used = runtime.totalMemory() - runtime.freeMemory()
        return if (used <= 0L) 0L else used / BYTES_PER_MEGABYTE
    }

    private const val BYTES_PER_MEGABYTE = 1024L * 1024L
}
