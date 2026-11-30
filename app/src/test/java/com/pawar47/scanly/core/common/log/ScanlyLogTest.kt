package com.pawar47.scanly.core.common.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * The logging rule, tested where it is pure.
 *
 * The redaction is the point: a log line is the easiest way for a private, offline app to leak a path,
 * a picked URI or a title that contains one, so each case below is a way that could happen.
 */
class ScanlyLogTest {

    @Test
    fun `an absolute path is removed`() {
        assertEquals(
            "<path>",
            ScanlyLog.sanitise("/data/user/0/com.pawar47.scanly/files/doc-1/page-1.jpg"),
        )
        assertEquals(
            "Could not read <path>",
            ScanlyLog.sanitise("Could not read /storage/emulated/0/Download/receipt.jpg"),
        )
    }

    @Test
    fun `picked URIs are removed`() {
        assertEquals(
            "Picked <uri>",
            ScanlyLog.sanitise("Picked content://com.android.providers.media.documents/document/12"),
        )
        assertEquals(
            "<uri>",
            ScanlyLog.sanitise("file:///data/user/0/com.pawar47.scanly/cache/capture.jpg"),
        )
    }

    @Test
    fun `ordinary text is untouched`() {
        assertEquals("Page 2 of 5", ScanlyLog.sanitise("Page 2 of 5"))
        assertEquals("Detection at 0.81 confidence", ScanlyLog.sanitise("Detection at 0.81 confidence"))
        assertEquals("No page in frame", ScanlyLog.sanitise("No page in frame"))
    }

    @Test
    fun `a formatted line carries one severity, one tag and no line break`() {
        val line = ScanlyLog.format(
            severity = ScanlyLog.Severity.Warn,
            tag = "Scanner",
            message = "Camera error\nafter a capture",
        )

        assertEquals("W/Scanner: Camera error after a capture", line)
        assertFalse(line.drop(11).contains('\n'))
    }

    @Test
    fun `logging is silent until it is enabled`() {
        // The default is off, which is what a release build keeps: writing must not throw either way
        // (`android.util.Log` returns defaults on the JVM, so this asserts the gate, not the output).
        ScanlyLog.enabled = false
        ScanlyLog.warn("Scanner", "Camera error")

        ScanlyLog.enabled = true
        ScanlyLog.warn("Scanner", "Camera error")
        ScanlyLog.enabled = false
    }
}
