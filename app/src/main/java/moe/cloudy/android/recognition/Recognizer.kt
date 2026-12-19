package moe.cloudy.android.recognition

import android.content.Context
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.cloudy.android.data.netease.Album
import moe.cloudy.android.data.netease.Artist
import moe.cloudy.android.data.netease.Track
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

data class RecognitionMatch(val track: Track, val startMs: Long?)

class RecognitionException(message: String) : Exception(message)

/**
 * 听歌识曲: records the microphone, fingerprints it as the web client does,
 * and asks NetEase's audio-match API, as the desktop's internal/recognition
 * does with the system's loopback.
 */
class Recognizer(private val context: Context) {

    private val http = OkHttpClient.Builder().build()

    /**
     * Listens for up to [seconds] and recognizes what it hears. [onLevel]
     * gets the loudest of each read, 0 to 1, for the waveform.
     */
    suspend fun recognize(
        seconds: Int = 12,
        onLevel: (Float) -> Unit = {},
    ): List<RecognitionMatch> = withContext(Dispatchers.IO) {
        val (pcm, rate) = record(seconds, onLevel)
        recognizePcm(pcm, rate)
    }

    /** The fingerprint and match of sound already read as mono PCM. */
    suspend fun recognizePcm(pcm: FloatArray, rate: Int): List<RecognitionMatch> {
        val heardSeconds = pcm.size.toDouble() / rate
        if (heardSeconds < 1.0) throw RecognitionException("没有听到声音")
        val (rawdata, length) = Fingerprint.fingerprintAdaptive(pcm, rate, 0.0, heardSeconds)
        return match(rawdata, length.formDuration)
    }

    /**
     * 听系统声音: records what the phone itself is playing through a
     * MediaProjection's AudioPlaybackCapture, Android's counterpart of the
     * desktop's WASAPI loopback. The caller has the projection consent and a
     * foreground service of type mediaProjection (Android 14 requires it).
     */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    suspend fun recognizeCapture(
        config: AudioPlaybackCaptureConfiguration,
        seconds: Int = 15,
        onLevel: (Float) -> Unit = {},
    ): List<RecognitionMatch> = withContext(Dispatchers.IO) {
        val (pcm, rate) = recordCapture(config, seconds, onLevel)
        return@withContext recognizePcm(pcm, rate)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun recordCapture(
        config: AudioPlaybackCaptureConfiguration,
        seconds: Int,
        onLevel: (Float) -> Unit,
    ): Pair<FloatArray, Int> {
        for (rate in intArrayOf(48000, 44100)) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) continue
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()
            val recorder = try {
                AudioRecord.Builder()
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(maxOf(minBuf * 2, 16 * 1024))
                    .setAudioPlaybackCaptureConfig(config)
                    .build()
            } catch (e: SecurityException) {
                throw RecognitionException("没有录音权限")
            } catch (_: Exception) {
                continue
            }
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                continue
            }
            val total = seconds * rate
            val pcm = FloatArray(total)
            val buf = ShortArray(4096)
            var n = 0
            try {
                recorder.startRecording()
                var emptyReads = 0
                while (n < total) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read < 0) break
                    if (read == 0) {
                        if (++emptyReads > 200) break
                        continue
                    }
                    emptyReads = 0
                    var peak = 0f
                    for (i in 0 until read) {
                        val v = buf[i] / 32768f
                        if (kotlin.math.abs(v) > peak) peak = kotlin.math.abs(v)
                        if (n < total) pcm[n++] = v
                    }
                    onLevel(peak.coerceIn(0f, 1f))
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
            }
            return pcm.copyOf(n) to rate
        }
        throw RecognitionException("无法采集系统声音")
    }

    private fun record(seconds: Int, onLevel: (Float) -> Unit): Pair<FloatArray, Int> {
        for (rate in intArrayOf(44100, 48000)) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) continue
            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf * 2, 16 * 1024),
                )
            } catch (_: SecurityException) {
                throw RecognitionException("没有录音权限")
            } catch (_: Exception) {
                continue
            }
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                continue
            }
            val total = seconds * rate
            val pcm = FloatArray(total)
            val buf = ShortArray(4096)
            var n = 0
            try {
                recorder.startRecording()
                var emptyReads = 0
                while (n < total) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read < 0) break
                    if (read == 0) {
                        // Some devices answer nothing when muted: give up after
                        // a few seconds instead of blocking forever.
                        if (++emptyReads > 200) break
                        continue
                    }
                    emptyReads = 0
                    var peak = 0f
                    for (i in 0 until read) {
                        val v = buf[i] / 32768f
                        if (kotlin.math.abs(v) > peak) peak = kotlin.math.abs(v)
                        if (n < total) pcm[n++] = v
                    }
                    onLevel(peak.coerceIn(0f, 1f))
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
            }
            return pcm.copyOf(n) to rate
        }
        throw RecognitionException("无法打开麦克风")
    }

    private fun match(rawdata: String, duration: Int): List<RecognitionMatch> {
        val form = mapOf(
            "sessionId" to UUID.randomUUID().toString(),
            "algorithmCode" to "shazam_v2",
            "duration" to duration.toString(),
            "rawdata" to rawdata,
            "times" to "2",
            "decrypt" to "1",
        ).entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }
        val req = Request.Builder()
            .url("https://interface.music.163.com/api/music/audio/match")
            .header("accept", "*/*")
            .header("content-type", "application/x-www-form-urlencoded; charset=UTF-8")
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        val body = try {
            http.newCall(req).execute().use { res -> res.body?.string().orEmpty() }
        } catch (e: Exception) {
            throw RecognitionException("网络请求失败：" + (e.message ?: ""))
        }
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw RecognitionException("识曲服务返回异常")
        val code = root.optInt("code", 0)
        if (code != 200) throw RecognitionException("识曲失败（$code）")
        val data = root.optJSONObject("data") ?: return emptyList()
        val results = data.optJSONArray("result") ?: return emptyList()
        val matches = mutableListOf<RecognitionMatch>()
        val seen = mutableSetOf<Long>()
        for (i in 0 until results.length()) {
            val item = results.getJSONObject(i)
            val song = item.optJSONObject("song") ?: continue
            val id = song.optLong("id", 0)
            val name = song.optString("name", "")
            if (id <= 0 || name.isEmpty() || !seen.add(id)) continue
            val artists = mutableListOf<Artist>()
            val ar = song.optJSONArray("artists")
            if (ar != null) {
                for (j in 0 until ar.length()) {
                    val a = ar.getJSONObject(j)
                    artists += Artist(a.optLong("id", 0), a.optString("name", ""))
                }
            }
            val al = song.optJSONObject("album")
            val album = if (al == null) Album() else Album(
                al.optLong("id", 0),
                al.optString("name", ""),
                al.optString("picUrl", ""),
            )
            val track = Track(id = id, name = name, artists = artists, album = album, duration = song.optLong("duration", 0), fee = song.optInt("fee", 0))
            val start = if (item.has("startTime") && !item.isNull("startTime")) item.optLong("startTime") else null
            matches += RecognitionMatch(track, start)
            if (matches.size == 3) break
        }
        return matches
    }
}
