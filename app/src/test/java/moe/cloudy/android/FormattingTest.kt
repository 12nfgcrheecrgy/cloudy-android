package moe.cloudy.android

import moe.cloudy.android.ui.components.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Test

/** Song lengths show as m:ss, with no length at all as -:--. */
class FormattingTest {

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
