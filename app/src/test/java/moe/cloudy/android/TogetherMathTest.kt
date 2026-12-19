package moe.cloudy.android

import moe.cloudy.android.data.netease.moveIds
import moe.cloudy.android.data.netease.weekStartOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

/** The desk maths of playlist reordering and the weekly report, ported from Go. */
class TogetherMathTest {

    @Test
    fun moveIdsTakesSongsOutAndPutsThemBeforeAnother() {
        assertEquals(listOf(1L, 2L, 3L, 4L), moveIds(listOf(1, 2, 3, 4), emptyList(), 0))
        assertEquals(listOf(3L, 1L, 2L, 4L), moveIds(listOf(1, 2, 3, 4), listOf(3), 1))
        assertEquals(listOf(1L, 2L, 4L, 3L), moveIds(listOf(1, 2, 3, 4), listOf(3), 0))
        assertEquals(listOf(3L, 1L, 2L, 4L), moveIds(listOf(1, 2, 3, 4), listOf(3, 3), -1))
        assertEquals(listOf(2L, 4L, 1L, 3L), moveIds(listOf(1, 2, 3, 4), listOf(2, 4), 1))
        // A song the playlist no longer has is left out.
        assertEquals(listOf(1L, 2L, 3L), moveIds(listOf(1, 2, 3), listOf(2, 99), 3))
        assertNull(moveIds(listOf(1, 2, 3), listOf(2), 99))
    }

    @Test
    fun weekStartsOnSundayInBeijing() {
        // 2026-12-19 12:00 in Beijing is a Saturday; its week started Sunday the 13th.
        val zone = ZoneId.of("Asia/Shanghai")
        val saturday = java.time.ZonedDateTime.of(2026, 12, 19, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        val start = weekStartOf(saturday)
        val expected = java.time.ZonedDateTime.of(2026, 12, 13, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, start)
        // Sunday just after midnight belongs to that same week.
        val sunday = java.time.ZonedDateTime.of(2026, 12, 13, 0, 1, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, weekStartOf(sunday))
        // Saturday's last second is still the same week.
        val last = java.time.ZonedDateTime.of(2026, 12, 20, 0, 0, 0, 0, zone).toInstant().toEpochMilli() - 1
        assertEquals(expected, weekStartOf(last))
    }
}
