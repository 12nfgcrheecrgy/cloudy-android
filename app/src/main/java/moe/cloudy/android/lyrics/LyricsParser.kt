package moe.cloudy.android.lyrics

/**
 * A word of a line, or a character of Chinese or Japanese, with when it is
 * sung. Times in milliseconds.
 */
data class Word(val text: String, val startMs: Long, val endMs: Long)

/**
 * A line of timed lyrics, with its translation if any, and when each of its
 * words is sung. The counterpart of the desktop lyrics.Line.
 */
data class Line(
    val atMs: Long,
    val endMs: Long,
    val text: String,
    val translation: String = "",
    /** How the line reads in the Latin alphabet: NetEase's romanization. */
    val roman: String = "",
    val words: List<Word> = emptyList(),
    /** The words carry their own times (YRC); else they share the line's. */
    val timed: Boolean = false,
)

/**
 * Parses LRC and YRC lyrics as NetEase serves them, ported from the desktop
 * `internal/lyrics`.
 */
object LyricsParser {
    private val lrcTime = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?\]""")
    private val yrcLine = Regex("""^\[(\d+),(\d+)\]""")
    private val yrcWord = Regex("""\((\d+),(\d+),\d+\)([^(]*)""")

    /** When plain lyrics, without times, are sung: never, so none is ever lit. */
    const val UNTIMED = 1000L * 60 * 60

    /** Reads LRC: a line may carry several times; credits come as lines of their own. */
    fun parseLRC(lrc: String): List<Line> {
        val out = mutableListOf<Line>()
        for (raw in lrc.split("\n")) {
            val matches = lrcTime.findAll(raw).toList()
            if (matches.isEmpty()) continue
            val text = raw.substring(matches.last().range.last + 1).trim()
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0
                val sec = m.groupValues[2].toLongOrNull() ?: 0
                val f = m.groupValues[3]
                val frac = if (f.isEmpty()) {
                    0L
                } else {
                    (f.toLongOrNull() ?: 0) * 1000 / pow10(f.length.coerceAtMost(18))
                }
                val at = min * 60_000 + sec * 1000 + frac
                out.add(Line(atMs = at, endMs = at, text = text))
            }
        }
        return out.sortedBy { it.atMs }
    }

    /** Reads NetEase's word-timed lyrics: "[start,length](start,length,0)word…", in ms. */
    fun parseYRC(yrc: String): List<Line> {
        val out = mutableListOf<Line>()
        for (raw in yrc.split("\n")) {
            val m = yrcLine.find(raw) ?: continue
            val at = m.groupValues[1].toLongOrNull() ?: 0
            val length = m.groupValues[2].toLongOrNull() ?: 0
            val words = mutableListOf<Word>()
            for (w in yrcWord.findAll(raw.substring(m.range.last + 1))) {
                val start = w.groupValues[1].toLongOrNull() ?: 0
                val len = w.groupValues[2].toLongOrNull() ?: 0
                val text = w.groupValues[3]
                if (text.isBlank()) {
                    // A space between words: it belongs to the word before.
                    if (words.isNotEmpty()) {
                        words[words.size - 1] = words.last().copy(text = words.last().text + " ")
                    }
                    continue
                }
                words.add(Word(text, start, start + len))
            }
            val text = words.joinToString("") { it.text }.trim()
            if (text.isEmpty()) continue
            out.add(Line(atMs = at, endMs = at + length, text = text, words = words, timed = true))
        }
        return out.sortedBy { it.atMs }
    }

    /**
     * Makes the lines to show from what NetEase serves: the word-timed lyrics
     * where there are some, else the timed lines, with each line's translation.
     */
    fun build(lrc: String, translation: String, yrc: String): List<Line> {
        var lines: MutableList<Line> =
            if (yrc.isNotEmpty()) parseYRC(yrc).toMutableList() else mutableListOf()
        if (lines.isEmpty()) {
            lines = parseLRC(lrc).filter { it.text.isNotEmpty() }.toMutableList()
            for (i in lines.indices) {
                val end = minOf(
                    lines[i].atMs + 6000,
                    if (i + 1 < lines.size) lines[i + 1].atMs else Long.MAX_VALUE,
                )
                lines[i] = lines[i].copy(
                    endMs = end,
                    words = spreadWords(lines[i].text, lines[i].atMs, end),
                )
            }
        }
        // Translations go to the line nearest their time: word-timed lines
        // start a little off the timed lines the translation follows.
        for (t in parseLRC(translation)) {
            if (t.text.isEmpty()) continue
            val best = nearest(lines, t.atMs)
            if (best >= 0 && lines[best].translation.isEmpty()) {
                lines[best] = lines[best].copy(translation = t.text)
            }
        }
        return lines
    }

    /**
     * Splits text into words, each CJK character one of them, and shares the
     * time from start to end among them by their lengths.
     */
    fun spreadWords(text: String, startMs: Long, endMs: Long): List<Word> {
        val words = mutableListOf<String>()
        val cur = StringBuilder()
        fun flush() {
            if (cur.isNotEmpty()) {
                words.add(cur.toString())
                cur.clear()
            }
        }
        for (r in text) {
            when {
                r.isWhitespace() -> if (cur.isNotEmpty()) {
                    cur.append(' ')
                    flush()
                }
                isCjk(r) -> {
                    flush()
                    words.add(r.toString())
                }
                else -> cur.append(r)
            }
        }
        flush()
        if (words.isEmpty()) return emptyList()
        val total = words.sumOf { it.trim().length }.coerceAtLeast(1)
        // Singing takes most of the line, not the pause before the next.
        val span = (endMs - startMs) * 0.85
        var at = startMs.toDouble()
        return words.map { w ->
            val d = span * w.trim().length / total
            val word = Word(w, at.toLong(), (at + d).toLong())
            at += d
            word
        }
    }

    /** The line of lines nearest at, within a second and a half, or -1. */
    fun nearest(lines: List<Line>, atMs: Long): Int {
        var best = -1
        var bestGap = 1500L
        for (i in lines.indices) {
            val gap = kotlin.math.abs(lines[i].atMs - atMs)
            if (gap < bestGap) {
                best = i
                bestGap = gap
            }
        }
        return best
    }

    /** The index of the line sung at pos, or -1 before the first. */
    fun indexOf(lines: List<Line>, posMs: Long): Int {
        if (lines.isEmpty()) return -1
        var lo = 0
        var hi = lines.size
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (lines[mid].atMs > posMs) hi = mid else lo = mid + 1
        }
        return lo - 1
    }

    fun isPlain(lines: List<Line>): Boolean = lines.isNotEmpty() && lines[0].atMs >= UNTIMED

    /** Whether an LRC says only that there are no lyrics ("暂无歌词"), as the desktop checks. */
    fun isPlaceholder(lrc: String): Boolean {
        var text = ""
        for (raw in lrc.split("\n")) {
            var line = raw.trim()
            while (line.startsWith("[")) {
                val end = line.indexOf(']')
                if (end < 0) break
                line = line.substring(end + 1).trim()
            }
            if (line.isEmpty()) continue
            if (text.isNotEmpty()) return false
            text = line
        }
        return text.isEmpty() || text == "暂无歌词"
    }

    /** The lines of lyrics a file carries: timed when they have LRC times, else plain. */
    fun fromText(text: String): List<Line> {
        val trimmed = text.trim().replace("\r\n", "\n")
        if (trimmed.isEmpty()) return emptyList()
        if (lrcTime.containsMatchIn(trimmed)) return build(trimmed, "", "")
        val lines = mutableListOf<Line>()
        for (raw in trimmed.replace("\r", "\n").split("\n")) {
            val t = raw.trim()
            // A blank line starts a stanza: keep one, drop the rest.
            if (t.isEmpty() && (lines.isEmpty() || lines.last().text.isEmpty())) continue
            lines.add(Line(atMs = UNTIMED, endMs = UNTIMED, text = t))
        }
        while (lines.isNotEmpty() && lines.last().text.isEmpty()) lines.removeAt(lines.size - 1)
        return lines
    }

    private fun pow10(n: Int): Long {
        var d = 1L
        repeat(n) { d *= 10 }
        return d
    }

    private fun isCjk(r: Char): Boolean {
        val cp = r.code
        return cp in 0x4E00..0x9FFF || // Han
            cp in 0x3400..0x4DBF || // Han extension A
            cp in 0x3040..0x309F || // Hiragana
            cp in 0x30A0..0x30FF || // Katakana
            cp in 0xAC00..0xD7AF || // Hangul syllables
            cp in 0x1100..0x11FF // Hangul Jamo
    }
}
