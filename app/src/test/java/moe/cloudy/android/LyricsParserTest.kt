package moe.cloudy.android

import moe.cloudy.android.lyrics.LyricsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The LRC/YRC parser, checked against the expectations of the desktop
 * `internal/lyrics` tests, which this is ported from.
 */
class LyricsParserTest {

    @Test
    fun parseLrcMergesTranslationsAndSeveralTimesPerLine() {
        val lines = LyricsParser.build(
            "[00:01.000] 作词 : 某人\n[00:30.54]故事的小黄花\n[00:34.165][01:10.1]从出生那年就飘着\n[00:40.00]\n",
            "[00:30.54]The little yellow flower\n",
            "",
        )
        assertEquals(4, lines.size)
        assertEquals(30540L, lines[1].atMs)
        assertEquals("The little yellow flower", lines[1].translation)
        assertEquals(70100L, lines[3].atMs)
        assertEquals("从出生那年就飘着", lines[3].text)
        assertEquals(1, LyricsParser.indexOf(lines, 33_000))
        assertEquals(-1, LyricsParser.indexOf(lines, 0))
    }

    @Test
    fun parseYrcKeepsWordTimesAndSpaces() {
        val yrc = "{\"t\":0,\"c\":[{\"tx\":\"作词: \"},{\"tx\":\"某人\"}]}\n" +
            "[13010,4780](13010,660,0)从(13670,670,0)不(14340,30,0) (14370,480,0)主\n" +
            "[17790,1770](17790,170,0)I(17960,450,0) (18410,290,0)love"
        val lines = LyricsParser.build("", "[00:13.00]Never\n[00:17.80]我爱", yrc)
        assertEquals(2, lines.size)
        assertTrue(lines[0].timed)
        val l = lines[0]
        assertEquals("从不 主", l.text)
        assertEquals(13010L, l.atMs)
        assertEquals(17790L, l.endMs)
        assertEquals(3, l.words.size)
        assertEquals("不 ", l.words[1].text)
        assertEquals(14370L, l.words[2].startMs)
        assertEquals("Never", l.translation)
        assertEquals("我爱", lines[1].translation)
    }

    @Test
    fun spreadWordsSharesTheLinesTime() {
        val words = LyricsParser.spreadWords("我爱 you all", 0, 10_000)
        assertEquals(4, words.size)
        assertEquals("我", words[0].text)
        assertEquals("爱", words[1].text)
        assertEquals("you ", words[2].text)
        assertEquals("all", words[3].text)
        assertEquals(0L, words[0].startMs)
        assertTrue(words[3].endMs <= 10_000)
        assertEquals(words[0].endMs, words[1].startMs)
    }

    @Test
    fun placeholderLyricsAreNotLyrics() {
        assertTrue(LyricsParser.isPlaceholder(""))
        assertTrue(LyricsParser.isPlaceholder("[00:00.00]暂无歌词"))
        assertTrue(LyricsParser.isPlaceholder("[00:00.00]暂无歌词\n[00:01.00]"))
        assertFalse(LyricsParser.isPlaceholder("[00:00.00]作词 : 某人\n[00:01.00]故事的小黄花"))
        assertFalse(LyricsParser.isPlaceholder("[00:00.00]我说：你好"))
    }

    @Test
    fun fromTextKeepsStanzaBreaks() {
        val timed = LyricsParser.fromText("[00:01.00]一\r\n[00:02.00]二")
        assertEquals(2, timed.size)
        assertFalse(LyricsParser.isPlain(timed))
        assertEquals("二", timed[1].text)

        val plain = LyricsParser.fromText("一\n\n\n二\n")
        assertTrue(LyricsParser.isPlain(plain))
        assertEquals(3, plain.size)
        assertEquals("", plain[1].text)
        assertEquals("二", plain[2].text)
        assertEquals(-1, LyricsParser.indexOf(plain, 180_000))
    }

    // #221: the word-timed lines started three seconds after the timed lines
    // their translations follow, so pairing by time alone dropped them.
    @Test
    fun translationsFollowTheWordsWhenTheTwoSourcesRunSecondsApart() {
        val lrc = "[00:10.00]故事的小黄花\n[00:20.00]从出生那年就飘着\n"
        val translation = "[00:10.50]The little yellow flower\n[00:20.50]Floating since the year I was born\n"
        val yrc = "[13000,3000](13000,500,0)故事的小黄花\n" +
            "[23000,3000](23000,500,0)从出生那年就飘着\n"
        val lines = LyricsParser.build(lrc, translation, yrc)
        assertEquals(2, lines.size)
        assertEquals("The little yellow flower", lines[0].translation)
        assertEquals("Floating since the year I was born", lines[1].translation)
    }
}
