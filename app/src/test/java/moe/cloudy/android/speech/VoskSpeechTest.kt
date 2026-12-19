package moe.cloudy.android.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoskSpeechTest {
    @Test
    fun wordTimesBecomeCaptionLine() {
        val lines = mutableListOf<CaptionLine>()
        val end = VoskSpeech.parseResult(
            """{"result":[{"word":"你","start":0.5,"end":0.7},{"word":"好","start":0.72,"end":0.9}],"text":"你 好"}""",
            lines,
            consumed = 32000,
            lastEnd = 0,
        )
        assertEquals(1, lines.size)
        assertEquals(500, lines[0].startMs)
        assertEquals(900, lines[0].endMs)
        assertEquals("你好", lines[0].text)
        assertEquals(900L, end)
    }

    @Test
    fun textOnlyResultUsesTheReadWindow() {
        val lines = mutableListOf<CaptionLine>()
        VoskSpeech.parseResult(
            """{"text":"本地音乐"}""",
            lines,
            consumed = 32000,
            lastEnd = 200,
        )
        assertEquals(1, lines.size)
        assertEquals(200, lines[0].startMs)
        assertEquals(1200, lines[0].endMs)
        assertEquals("本地音乐", lines[0].text)
    }

    @Test
    fun emptyResultDoesNothing() {
        val lines = mutableListOf<CaptionLine>()
        assertNull(VoskSpeech.parseResult("""{"text":""}""", lines, 32000, 0))
        assertEquals(0, lines.size)
    }
}
