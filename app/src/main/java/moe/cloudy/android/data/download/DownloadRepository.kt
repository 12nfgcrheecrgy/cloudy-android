package moe.cloudy.android.data.download

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.Track
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/** A song downloaded, where it is on disk and what it was. */
@kotlinx.serialization.Serializable
data class DownloadedSong(
    val track: Track,
    val path: String,
    val sizeBytes: Long = 0,
    val at: Long = 0,
)

/** How a download is going. */
data class DownloadStatus(
    val phase: Phase,
    val progress: Float = 0f,
    val error: String? = null,
    val track: Track? = null,
) {
    enum class Phase { WAITING, DOWNLOADING, DONE, FAILED }
}

/**
 * Downloads songs to the app's music folder, one at a time, with their
 * lyrics and cover beside them, as the desktop downloads a song with its
 * tags. A download that fails keeps its error to try again.
 */
class DownloadRepository(
    private val context: Context,
    private val netease: NeteaseClient,
    private val level: () -> String = { "exhigh" },
    private val downloadLevel: () -> String = level,
    private val folder: () -> String = { "Cloudy" },
    private val nameTemplate: () -> String = { "{artist} - {title}" },
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val http = OkHttpClient.Builder().build()

    private val _downloaded = MutableStateFlow(readSaved())
    val downloaded: StateFlow<List<DownloadedSong>> = _downloaded.asStateFlow()

    private val _active = MutableStateFlow<Map<Long, DownloadStatus>>(emptyMap())
    val active: StateFlow<Map<Long, DownloadStatus>> = _active.asStateFlow()

    private val queue = ArrayDeque<Track>()
    private var running = false
    private val saveMutex = kotlinx.coroutines.sync.Mutex()

    fun enqueue(track: Track) {
        // A file removed outside the app is not a download any more.
        _downloaded.update { list -> list.filter { File(it.path).exists() } }
        if (_downloaded.value.any { it.track.id == track.id }) return
        if (_active.value.containsKey(track.id)) return
        _active.update { it + (track.id to DownloadStatus(DownloadStatus.Phase.WAITING, track = track)) }
        queue.addLast(track)
        if (!running) scope.launch { drain() }
    }

    fun retry(track: Track) {
        _active.update { it - track.id }
        enqueue(track)
    }

    /** Deletes a downloaded song and its files, and forgets its task. */
    fun remove(song: DownloadedSong) {
        _active.update { it - song.track.id }
        scope.launch(Dispatchers.IO) {
            val file = File(song.path)
            file.delete()
            sidecar(file, "lrc").delete()
            sidecar(file, "jpg").delete()
            _downloaded.update { it.filterNot { d -> d.track.id == song.track.id } }
            save()
        }
    }

    private suspend fun drain() {
        running = true
        try {
            while (queue.isNotEmpty()) {
                val track = queue.removeFirst()
                withContext(Dispatchers.IO) { downloadOne(track) }
            }
        } finally {
            running = false
        }
    }

    private fun downloadOne(track: Track) {
        _active.update { it + (track.id to (it[track.id]?.copy(phase = DownloadStatus.Phase.DOWNLOADING) ?: DownloadStatus(DownloadStatus.Phase.DOWNLOADING, track = track))) }
        try {
            val quality = downloadLevel().ifBlank { level() }
            val stream = runBlockingCall { netease.songURL(track.id, quality) }
            val dir = downloadDir()
            if (!dir.exists() && !dir.mkdirs()) throw java.io.IOException("无法创建下载目录")
            val ext = when (stream.type) {
                "flac" -> "flac"
                "wav" -> "wav"
                else -> "mp3"
            }
            val template = nameTemplate().trim().ifEmpty { "{artist} - {title}" }
            val named = template
                .replace("{artist}", track.artistNames)
                .replace("{title}", track.name)
                .replace("{album}", track.album.name)
                .replace("{track}", track.no.toString())
                .replace(Regex("""\s+-\s+$"""), "")
                .trim()
                .ifBlank { "${track.artistNames} - ${track.name}" }
            val file = uniqueFile(dir, safeName(named) + ".$ext")
            downloadTo(stream.url, file, track.id)
            // Lyrics and cover live beside the song, as the desktop writes them.
            runCatching {
                val texts = runBlockingCall { netease.lyrics(track.id) }
                if (!moe.cloudy.android.lyrics.LyricsParser.isPlaceholder(texts.lrc)) {
                    sidecar(file, "lrc").writeText(texts.lrc)
                }
            }
            runCatching {
                val cover = nameCover(track)
                if (cover.isNotEmpty()) downloadTo(cover, sidecar(file, "jpg"))
            }
            _downloaded.update {
                it + DownloadedSong(track = track.copy(localPath = file.path), path = file.path, sizeBytes = file.length(), at = System.currentTimeMillis())
            }
            _active.update { it - track.id }
            save()
        } catch (e: Exception) {
            _active.update { it + (track.id to (it[track.id]?.copy(phase = DownloadStatus.Phase.FAILED, error = e.message ?: "下载失败") ?: DownloadStatus(DownloadStatus.Phase.FAILED, error = e.message ?: "下载失败", track = track))) }
        }
    }

    private fun downloadTo(url: String, target: File, trackId: Long? = null) {
        val req = Request.Builder().url(url).build()
        val part = File(target.parentFile, target.name + ".part")
        try {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw java.io.IOException("HTTP ${res.code}")
                val body = res.body ?: throw java.io.IOException("empty response")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var copied = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            copied += n
                            if (trackId != null && total > 0) {
                                val progress = (copied.toFloat() / total).coerceIn(0f, 1f)
                                _active.update { map ->
                                    val cur = map[trackId] ?: return@update map
                                    map + (trackId to cur.copy(progress = progress))
                                }
                            }
                        }
                    }
                }
            }
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
        } catch (e: Exception) {
            part.delete()
            throw e
        }
    }

    private fun nameCover(track: Track): String {
        val pic = track.album.picUrl
        if (pic.isEmpty()) return ""
        return moe.cloudy.android.data.netease.secureUrl(pic) + "?param=600y600"
    }

    private fun downloadDir(): File =
        File(
            context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: File(context.filesDir, "music"),
            safeName(folder().trim().ifEmpty { "Cloudy" }),
        )

    private fun sidecar(file: File, ext: String): File =
        File(file.parentFile, file.nameWithoutExtension + "." + ext)

    private fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        var n = 1
        while (f.exists()) {
            val base = name.substringBeforeLast('.')
            val ext = name.substringAfterLast(".", "")
            f = File(dir, "$base ($n).$ext")
            n++
        }
        return f
    }

    private fun safeName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|]"""), "_").take(120)

    private fun downloadsFile(): File = File(context.filesDir, "downloads.json")

    private fun readSaved(): List<DownloadedSong> = runCatching {
        val f = downloadsFile()
        if (!f.exists()) return emptyList()
        json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(DownloadedSong.serializer()),
            f.readText(),
        ).filter { File(it.path).exists() }
    }.getOrDefault(emptyList())

    private fun save() {
        scope.launch(Dispatchers.IO) {
            saveMutex.withLock {
                runCatching {
                    val f = downloadsFile()
                    val tmp = File(f.parentFile, f.name + ".tmp")
                    tmp.writeText(
                        json.encodeToString(
                            kotlinx.serialization.builtins.ListSerializer(DownloadedSong.serializer()),
                            _downloaded.value,
                        ),
                    )
                    if (!tmp.renameTo(f)) {
                        tmp.copyTo(f, overwrite = true)
                        tmp.delete()
                    }
                }
            }
        }
    }

    private fun <T> runBlockingCall(block: suspend () -> T): T =
        kotlinx.coroutines.runBlocking { block() }

    private companion object {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    }
}
