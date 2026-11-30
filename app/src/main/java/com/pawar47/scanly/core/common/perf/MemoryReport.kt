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

    /**
     * The process's proportional set size in MiB: the figure a device's own memory panel shows.
     *
     * Deliberately PSS rather than "peak heap": peak needs a sampling profiler running across the capture, which
     * is a different tool and a different claim. PSS is available on every supported release
     * (`Debug.getMemoryInfo` since API 23) and needs no permission, so a debug log line can carry it.
     */
    fun totalPssMegabytes(): Long = runCatching {
        val info = android.os.Debug.MemoryInfo()
        android.os.Debug.getMemoryInfo(info)
        val kilobytes = info.totalPss
        if (kilobytes <= 0) 0L else kilobytes / 1024L
    }.getOrDefault(0L)

    private const val BYTES_PER_MEGABYTE = 1024L * 1024L
}
