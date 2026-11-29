package moe.cloudy.android

import moe.cloudy.android.ui.components.formatDuration
import moe.cloudy.android.ui.pages.formatBytes
import org.junit.Assert.assertEquals
import org.junit.Test

/** Song lengths show as m:ss, with no length at all as -:--. */
class FormattingTest {

    @Test
    fun formatsBytesInOneUnit() {
        assertEquals("0 MB", formatBytes(0))
        assertEquals("100 MB", formatBytes(100L * 1024 * 1024))
        assertEquals("1.5 GB", formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("-:--", formatDuration(0))
        assertEquals("0:30", formatDuration(30_540))
        assertEquals("1:10", formatDuration(70_100))
        assertEquals("59:59", formatDuration(3_599_000))
        // Long songs stay in minutes rather than growing an hour field.
        assertEquals("60:00", formatDuration(3_600_000))
    }
}
