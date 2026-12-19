package moe.cloudy.android.lyrics

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

/**
 * 其他来源逐字歌词: when NetEase has only line-timed lyrics, the AMLL TTML
 * database (keyed by NetEase's song id) is read for word timing, as the
 * desktop's internal/wordlyrics does. It is a best-effort fallback: any
 * failure leaves the NetEase lines in place.
 */
object OtherWordLyrics {
    private val amllBases = listOf(
        "https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main/ncm-lyrics/",
        "https://gh-proxy.com/https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main/ncm-lyrics/",
        "https://ghfast.top/https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main/ncm-lyrics/",
    )
    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    /** Returns word-timed lines for the NetEase song [id], or null when none is found. */
    suspend fun find(id: Long): List<Line>? = withContext(Dispatchers.IO) {
        if (id <= 0) return@withContext null
        for (base in amllBases) {
            val req = Request.Builder()
                .url("$base$id.ttml")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .build()
            try {
                http.newCall(req).execute().use { res ->
                    if (res.code == 404) return@withContext null
                    if (!res.isSuccessful) return@use
                    val text = res.body?.string().orEmpty()
                    val lines = parse(text)
                    if (lines.any { it.timed && it.words.isNotEmpty() }) return@withContext lines
                }
            } catch (_: Exception) {
                // Try the next mirror.
            }
        }
        null
    }

    /** Reads the subset of TTML the AMLL database uses, like the desktop ParseTTML. */
    fun parse(xml: String): List<Line> {
        val out = mutableListOf<Line>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))
        var lineAt = 0L
        var lineEnd = 0L
        var words: MutableList<Word> = mutableListOf()
        var translation = StringBuilder()
        var roles = ArrayDeque<String>()
        var wordIndex = -1
        var currentWordText = StringBuilder()

        fun skipping(): Boolean = roles.any { it == "x-roman" || it == "x-bg" || it == "x-translation" }
        fun attr(name: String): String? {
            val n = parser.attributeCount
            for (i in 0 until n) {
                if (parser.getAttributeName(i).substringAfter(':') == name) return parser.getAttributeValue(i)
            }
            return null
        }
        fun flushWord() {
            if (wordIndex >= 0 && wordIndex < words.size && currentWordText.isNotEmpty()) {
                words[wordIndex] = words[wordIndex].copy(text = words[wordIndex].text + currentWordText.toString())
            }
            currentWordText = StringBuilder()
        }
        fun ttmlTime(s: String?): Long? {
            val t = s?.trim().orEmpty().removeSuffix("s")
            if (t.isEmpty()) return null
            val parts = t.split(":")
            var total = 0.0
            for (p in parts) {
                val v = p.toDoubleOrNull() ?: return null
                total = total * 60 + v
            }
            return (total * 1000).roundToLong()
        }

        var event = parser.eventType
        var line: Line? = null
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
                    "p" -> {
                        lineAt = ttmlTime(attr("begin")) ?: 0
                        lineEnd = ttmlTime(attr("end")) ?: 0
                        words = mutableListOf()
                        translation = StringBuilder()
                        roles = ArrayDeque()
                        wordIndex = -1
                        currentWordText = StringBuilder()
                    }
                    "span" -> {
                        val role = attr("role").orEmpty()
                        roles.addLast(role)
                        if (!skipping()) {
                            val s = ttmlTime(attr("begin"))
                            val e = ttmlTime(attr("end"))
                            if (s != null && e != null) {
                                flushWord()
                                words += Word("", s, e)
                                wordIndex = words.lastIndex
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text.orEmpty()
                    if (roles.isNotEmpty() && roles.last() == "x-translation") {
                        translation.append(text)
                    } else if (!skipping() && wordIndex >= 0) {
                        currentWordText.append(text)
                    } else if (!skipping() && wordIndex < 0 && words.isNotEmpty() && text.isNotBlank()) {
                        words[words.lastIndex] = words[words.lastIndex].copy(text = words[words.lastIndex].text + text)
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                    "span" -> {
                        flushWord()
                        if (roles.isNotEmpty()) roles.removeLast()
                        wordIndex = -1
                    }
                    "p" -> {
                        flushWord()
                        val kept = words.filter { it.text.isNotEmpty() }.toMutableList()
                        val text = kept.joinToString("") { it.text }.trim()
                        if (text.isNotEmpty()) {
                            val at = if (lineAt == 0L || (kept.isNotEmpty() && kept[0].startMs < lineAt)) {
                                kept.firstOrNull()?.startMs ?: lineAt
                            } else lineAt
                            val end = maxOf(lineEnd, kept.lastOrNull()?.endMs ?: 0L)
                            out += Line(
                                atMs = at,
                                endMs = end,
                                text = text,
                                translation = translation.toString().trim(),
                                words = kept,
                                timed = true,
                            )
                        }
                        roles = ArrayDeque()
                        wordIndex = -1
                        words = mutableListOf()
                        translation = StringBuilder()
                        currentWordText = StringBuilder()
                    }
                }
            }
            event = parser.next()
        }
        return out
    }
}
