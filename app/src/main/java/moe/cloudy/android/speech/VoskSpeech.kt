package moe.cloudy.android.speech

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class CaptionLine(
    val startMs: Long = 0,
    val endMs: Long = 0,
    val text: String = "",
)

/** Captions saved beside the model, one file per programme. */
object CaptionStore {
    private val json = Json { ignoreUnknownKeys = true }
    private fun file(context: Context, programId: Long): File =
        File(File(context.filesDir, "captions").apply { mkdirs() }, "$programId.json")

    fun load(context: Context, programId: Long): List<CaptionLine> = runCatching {
        val f = file(context, programId)
        if (!f.exists()) emptyList()
        else json.decodeFromString(ListSerializer(CaptionLine.serializer()), f.readText())
    }.getOrDefault(emptyList())

    fun save(context: Context, programId: Long, lines: List<CaptionLine>) {
        runCatching {
            val f = file(context, programId)
            val tmp = File(f.parentFile, "${f.name}.tmp")
            tmp.writeText(json.encodeToString(ListSerializer(CaptionLine.serializer()), lines))
            if (!tmp.renameTo(f)) {
                tmp.copyTo(f, overwrite = true)
                tmp.delete()
            }
        }
    }
}

/**
 * 播客字幕: Vosk's small Chinese model runs offline and gives word times;
 * FFmpeg turns the episode into 16 kHz mono PCM first. The model is about
 * 44 MB and downloads on first use, into the app's files.
 */
object VoskSpeech {
    private const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip"
    private const val MODEL_DIR = "vosk-model-small-cn-0.22"
    private const val MODEL_ZIP_SIZE = 43_898_754L
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    private fun modelDir(context: Context): File = File(File(context.filesDir, "vosk"), MODEL_DIR)

    fun modelInstalled(context: Context): Boolean =
        File(modelDir(context), "am/final.mdl").exists()

    /** Downloads and unpacks the small Chinese model, resuming a partly downloaded zip. */
    suspend fun ensureModel(context: Context, onProgress: (Float) -> Unit = {}) = withContext(Dispatchers.IO) {
        if (modelInstalled(context)) {
            onProgress(1f)
            return@withContext
        }
        val dir = File(context.filesDir, "vosk").apply { mkdirs() }
        val zip = File(dir, "model.zip")
        if (!zip.exists() || zip.length() != MODEL_ZIP_SIZE) {
            zip.delete()
            val part = File(zip.absolutePath + ".part")
            val req = Request.Builder().url(MODEL_URL).header("User-Agent", "Cloudy-Android").build()
            try {
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw java.io.IOException("语音模型下载失败（${res.code}）")
                    val body = res.body ?: throw java.io.IOException("语音模型下载失败")
                    val total = body.contentLength().takeIf { it > 0 } ?: MODEL_ZIP_SIZE
                    body.byteStream().use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var sent = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                sent += n
                                onProgress((sent.toFloat() / total).coerceIn(0f, 1f) * 0.6f)
                            }
                        }
                    }
                }
                if (!part.renameTo(zip)) {
                    part.copyTo(zip, overwrite = true)
                    part.delete()
                }
            } catch (e: Exception) {
                part.delete()
                throw e
            }
        }
        val target = modelDir(context)
        if (target.exists()) target.deleteRecursively()
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            var entry = zin.nextEntry
            var count = 0
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                val out = File(dir, name)
                val canonical = out.canonicalFile
                if (canonical.path.startsWith(dir.canonicalFile.path)) {
                    if (entry.isDirectory) canonical.mkdirs()
                    else {
                        canonical.parentFile?.mkdirs()
                        canonical.outputStream().use { outStream -> zin.copyTo(outStream) }
                    }
                }
                entry = zin.nextEntry
                if (++count % 16 == 0) onProgress(0.6f + 0.4f * 0.5f)
            }
        }
        onProgress(0.8f)
        if (!modelInstalled(context)) throw java.io.IOException("语音模型解压失败")
        zip.delete()
        onProgress(1f)
    }

    /**
     * Transcribes the audio at [audioUrl] into timed caption lines. The
     * listener sees progress from 0 to 1; the model download is part of it.
     */
    suspend fun transcribe(
        context: Context,
        audioUrl: String,
        programId: Long,
        onProgress: (Float) -> Unit = {},
    ): List<CaptionLine> = withContext(Dispatchers.IO) {
        ensureModel(context) { p -> onProgress(p * 0.35f) }
        val dir = File(context.cacheDir, "captions").apply { mkdirs() }
        val source = File(dir, "audio-$programId")
        val pcmFile = File(dir, "audio-$programId.pcm")
        try {
            val req = Request.Builder().url(audioUrl).header("User-Agent", "Cloudy-Android").build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw java.io.IOException("音频下载失败（${res.code}）")
                res.body?.byteStream()?.use { input ->
                    source.outputStream().use { out -> input.copyTo(out) }
                } ?: throw java.io.IOException("音频内容为空")
            }
            onProgress(0.45f)
            val session = FFmpegKit.executeWithArguments(
                arrayOf(
                    "-y", "-i", source.absolutePath,
                    "-ar", "16000", "-ac", "1", "-c:a", "pcm_s16le",
                    "-f", "s16le", pcmFile.absolutePath,
                ),
            )
            if (!ReturnCode.isSuccess(session.returnCode) || !pcmFile.exists()) {
                throw java.io.IOException("音频无法转换为可识别的 PCM")
            }
            onProgress(0.55f)
            val model = Model(modelDir(context).absolutePath)
            val recognizer = Recognizer(model, 16000.0f)
            val lines = mutableListOf<CaptionLine>()
            try {
                recognizer.setWords(true)
                val total = pcmFile.length().coerceAtLeast(1)
                val buf = ByteArray(8192)
                var consumed = 0L
                var lastEnd = 0L
                pcmFile.inputStream().use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        consumed += n
                        if (recognizer.acceptWaveForm(buf, n)) {
                            parseResult(recognizer.result, lines, consumed, lastEnd)?.let { lastEnd = it }
                        }
                        onProgress(0.55f + 0.4f * (consumed.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
                parseResult(recognizer.finalResult, lines, consumed, lastEnd)
            } finally {
                runCatching { recognizer.close() }
                runCatching { model.close() }
            }
            lines.sortedBy { it.startMs }
        } finally {
            source.delete()
            pcmFile.delete()
        }
    }

    internal fun parseResult(
        raw: String,
        lines: MutableList<CaptionLine>,
        consumed: Long,
        lastEnd: Long,
    ): Long? {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val words = runCatching { (root["result"] as? JsonArray) }.getOrNull()
        if (words != null && words.isNotEmpty()) {
            val parts = mutableListOf<String>()
            var start = Long.MAX_VALUE
            var end = 0L
            for (element in words) {
                val w = element as? JsonObject ?: continue
                val text = (w["word"] as? JsonPrimitive)?.content.orEmpty()
                if (text.isNotBlank()) parts += text
                val s = (((w["start"] as? JsonPrimitive)?.doubleOrNull ?: -1.0) * 1000).toLong()
                val e = (((w["end"] as? JsonPrimitive)?.doubleOrNull ?: -1.0) * 1000).toLong()
                if (s >= 0) start = minOf(start, s)
                if (e >= 0) end = maxOf(end, e)
            }
            if (parts.isNotEmpty()) {
                if (start == Long.MAX_VALUE) start = lastEnd
                val text = parts.joinToString("")
                lines += CaptionLine(startMs = start, endMs = end.coerceAtLeast(start), text = text)
                return end.coerceAtLeast(start)
            }
        }
        val text = (root["text"] as? JsonPrimitive)?.content.orEmpty().trim()
        if (text.isNotEmpty()) {
            val end = lastEnd + (consumed / 2 * 1000 / 16000).coerceAtLeast(500)
            lines += CaptionLine(startMs = lastEnd, endMs = end, text = text)
            return end
        }
        return null
    }
}
