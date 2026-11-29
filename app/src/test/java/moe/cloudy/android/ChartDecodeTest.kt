package moe.cloudy.android

import kotlinx.serialization.json.Json
import moe.cloudy.android.data.netease.decodeChart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A chart's "tracks" are preview lines, so the playlist decode leaves them out. */
class ChartDecodeTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Test
    fun chartTracksArePreviewLines() {
        val element = json.parseToJsonElement(
            """{"id":19723756,"name":"飙升榜","trackCount":100,"subscribed":null,""" +
                """"tracks":[{"first":"A","second":"B"},{"first":"C","second":"D"}]}""",
        )
        val chart = decodeChart(json, element)
        assertEquals(19723756L, chart.playlist.id)
        assertEquals("飙升榜", chart.playlist.name)
        assertTrue(chart.playlist.tracks.isEmpty())
        assertEquals(2, chart.lines.size)
        assertEquals("A", chart.lines[0].first)
        assertEquals("D", chart.lines[1].second)
    }
}
