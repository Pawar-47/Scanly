package com.pawar47.scanly.core.common.log

/**
 * Structured, privacy-safe logging.
 *
 * The app is offline-first and private by default, and a logcat line is the easiest way to leak what
 * that promise protects: a full path into app storage, a picked `content://` URI, or a document title
 * someone pasted a file path into. [sanitise] removes all three, and it is a plain function so the rule
 * is unit-tested rather than trusted.
 *
 * Logging is **off in release builds** ([enabled] is set from `BuildConfig.DEBUG` by the container):
 * a shipped APK has no reason to narrate what the scanner is doing. Debug builds log, so a failure on a
 * test device leaves evidence in logcat instead of being reproduced from a screenshot.
 */
object ScanlyLog {

    enum class Severity { Debug, Info, Warn, Error }

    /** Debug builds log; a release build stays silent unless it is enabled explicitly. */
    var enabled: Boolean = false

    fun debug(tag: String, message: String) = write(Severity.Debug, tag, message)

    fun info(tag: String, message: String) = write(Severity.Info, tag, message)

    fun warn(tag: String, message: String) = write(Severity.Warn, tag, message)

    fun error(tag: String, message: String, error: Throwable? = null): Unit =
        write(Severity.Error, tag, message, error)

    /**
     * Formats one line: severity initial, tag and the sanitised message.
     *
     * Separate from [write] so the format and the redaction are testable without Android's log.
     */
    fun format(severity: Severity, tag: String, message: String): String =
        "${severity.name.first()}/$tag: ${sanitise(message)}"

    /**
     * Removes from a message what must never reach a log: absolute paths, file and content URIs, and
     * line breaks, so one event is one line.
     */
    fun sanitise(message: String): String = message
        .replace(CONTENT_URI, "<uri>")
        .replace(FILE_URI, "<uri>")
        .replace(ABSOLUTE_PATH, "<path>")
        .replace(NEWLINE, " ")

    private fun write(severity: Severity, tag: String, message: String, error: Throwable? = null) {
        if (!enabled) return
        val line = format(severity, tag, message)
        when (severity) {
            Severity.Debug -> android.util.Log.d(tag, line)
            Severity.Info -> android.util.Log.i(tag, line)
            Severity.Warn -> android.util.Log.w(tag, line)
            Severity.Error -> android.util.Log.e(tag, line, error)
        }
    }

    /** `content://authority/path…`. */
    private val CONTENT_URI = Regex("content://\\S+")

    /** `file:///data/…`. */
    private val FILE_URI = Regex("file://\\S+")

    /** Three or more slash-prefixed segments: a filesystem path. */
    private val ABSOLUTE_PATH = Regex("(/[\\w.\\-]+){3,}/?")

    private val NEWLINE = Regex("[\\r\\n]+")
}
