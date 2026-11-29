package moe.cloudy.android.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.lyrics.Line
import moe.cloudy.android.lyrics.LyricsParser
import java.io.File
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/** What the player shows: the queue, where it is, and the lyrics of the track. */
data class PlayerState(
    val queue: List<Track> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val level: String = "exhigh",
    val lyrics: List<Line> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** 0 off, 1 all, 2 one. */
    val repeatMode: Int = 0,
    val shuffle: Boolean = false,
) {
    val track: Track? get() = queue.getOrNull(index)
}

/**
 * The queue and the controls, over a Media3 controller to [PlaybackService]:
 * the Android counterpart of the desktop player's queue. State changes on the
 * main thread only; resolving a stream happens off it. A generation counter
 * drops a reply that a newer play() made stale, as the desktop's does.
 */
class PlayerRepository(
    private val context: Context,
    private val netease: NeteaseClient,
    initialLevel: String = "exhigh",
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(restore(initialLevel))
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var connecting: Job? = null
    private var playGen = 0
    private var pollJob: Job? = null
    private var lyricsGen = 0
    private var fadeJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(playing = isPlaying) }
            if (!isPlaying) savePosition()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_BUFFERING) {
                _state.update { it.copy(loading = true) }
            } else if (playbackState == Player.STATE_READY) {
                _state.update { it.copy(loading = false) }
            } else if (playbackState == Player.STATE_ENDED) {
                advance(auto = true)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(loading = false, error = "播放失败：" + (error.message ?: "未知错误")) }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun connect() {
        if (controller != null || connecting?.isActive == true) return
        connecting = scope.launch {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            val c = future.await()
            controller = c
            c.addListener(listener)
            if (c.isPlaying) _state.update { it.copy(playing = true) }
            startPolling()
        }
    }

    /** Plays the track at index within queue, resolving its stream first. */
    fun play(queue: List<Track>, index: Int, startPositionMs: Long = 0) {
        if (index !in queue.indices) return
        val gen = ++playGen
        val track = queue[index]
        _state.update {
            it.copy(queue = queue, index = index, error = null, loading = true, positionMs = startPositionMs)
        }
        persist()
        loadLyrics(track.id)
        scope.launch {
            val c = awaitController() ?: return@launch
            val item: MediaItem = if (track.localPath.isNotEmpty()) {
                MediaItem.Builder()
                    .setMediaId("local:${track.id}")
                    .setUri(android.net.Uri.fromFile(java.io.File(track.localPath)))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.name)
                            .setArtist(track.artistNames)
                            .build(),
                    )
                    .build()
            } else {
                val stream = withContext(Dispatchers.IO) {
                    runCatching { netease.songURL(track.id, _state.value.level) }
                }
                if (gen != playGen) return@launch // a newer play() came
                val result = stream.getOrElse { e ->
                    _state.update { it.copy(loading = false, error = e.message ?: "播放失败") }
                    return@launch
                }
                if (gen != playGen) return@launch
                MediaItem.Builder()
                    .setMediaId(track.id.toString())
                    .setUri(result.url)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.name)
                            .setArtist(track.artistNames)
                            .setArtworkUri(track.album.picUrl.takeIf { it.isNotEmpty() }?.let { android.net.Uri.parse(it) })
                            .build(),
                    )
                    .build()
            }
            c.setMediaItem(item)
            c.prepare()
            if (startPositionMs > 0) c.seekTo(startPositionMs)
            c.play()
            fadeIn()
        }
    }

    fun pause() {
        fadeOutAnd { controller?.pause() }
    }

    fun toggle() {
        val c = controller ?: return
        when {
            c.isPlaying -> fadeOutAnd { c.pause() }
            c.playbackState == Player.STATE_IDLE -> resume()
            else -> {
                c.play()
                fadeIn()
            }
        }
    }

    /** Fades the sound in over a moment, the desktop's ease into a song. */
    private fun fadeIn() {
        val c = controller ?: return
        fadeJob?.cancel()
        fadeJob = scope.launch {
            for (i in 0..10) {
                c.volume = i / 10f
                delay(25)
            }
        }
    }

    private fun fadeOutAnd(then: () -> Unit) {
        val c = controller ?: return
        fadeJob?.cancel()
        fadeJob = scope.launch {
            for (i in 10 downTo 0) {
                c.volume = i / 10f
                delay(20)
            }
            then()
        }
    }

    fun resume() {
        val c = controller
        val s = _state.value
        if (c == null || c.playbackState == Player.STATE_IDLE) {
            if (s.track == null) return
            play(s.queue, s.index, startPositionMs = s.positionMs)
        } else {
            c.play()
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0)) }
    }

    fun next() = advance(auto = false)

    fun previous() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (s.positionMs > 5000) {
            seekTo(0)
            return
        }
        val prev = if (s.shuffle) randomOtherIndex(s) else (s.index - 1 + s.queue.size).mod(s.queue.size)
        play(s.queue, prev)
    }

    fun setRepeat(mode: Int) {
        _state.update { it.copy(repeatMode = mode.coerceIn(0, 2)) }
        persist()
    }

    fun setShuffle(on: Boolean) {
        _state.update { it.copy(shuffle = on) }
        persist()
    }

    private fun advance(auto: Boolean) {
        val s = _state.value
        if (s.queue.isEmpty()) return
        // Repeat one replays in place rather than asking for the stream again.
        if (s.repeatMode == 2) {
            controller?.seekTo(0)
            controller?.play()
            _state.update { it.copy(positionMs = 0) }
            return
        }
        val target = when {
            s.shuffle -> randomOtherIndex(s)
            s.index + 1 < s.queue.size -> s.index + 1
            s.repeatMode == 1 || !auto -> 0
            else -> return // the queue ended
        }
        play(s.queue, target)
    }

    private fun randomOtherIndex(s: PlayerState): Int {
        if (s.queue.size <= 1) return s.index
        var i: Int
        do {
            i = s.queue.indices.random()
        } while (i == s.index)
        return i
    }

    /** The level comes from the settings; a new one replays in place if playing. */
    fun setLevel(level: String) {
        if (level == _state.value.level) return
        _state.update { it.copy(level = level) }
        persist()
        val s = _state.value
        if (s.track != null && s.playing) play(s.queue, s.index, s.positionMs)
    }

    /** Saves the queue and its place for the next launch. */
    fun persist() {
        val s = _state.value
        scope.launch(Dispatchers.IO) {
            runCatching {
                val saved = SavedPlayback(s.queue, s.index, s.positionMs, s.level, s.repeatMode, s.shuffle)
                writeFileAtomic(playbackFile(context), json.encodeToString(SavedPlayback.serializer(), saved))
            }
        }
    }

    fun savePosition() {
        val c = controller ?: return
        _state.update { it.copy(positionMs = c.currentPosition.coerceAtLeast(0)) }
        persist()
    }

    private fun loadLyrics(trackId: Long) {
        val gen = ++lyricsGen
        _state.update { it.copy(lyrics = emptyList()) }
        scope.launch {
            val texts = withContext(Dispatchers.IO) { runCatching { netease.lyrics(trackId) } }
            if (gen != lyricsGen) return@launch
            val t = texts.getOrNull() ?: return@launch
            val lines = LyricsParser.build(t.lrc, t.translation, t.yrc)
            _state.update { it.copy(lyrics = lines) }
        }
    }

    private suspend fun awaitController(): MediaController? {
        connect()
        repeat(50) {
            controller?.let { return it }
            delay(100)
        }
        return controller
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            while (true) {
                controller?.let { c ->
                    val pos = c.currentPosition.coerceAtLeast(0)
                    val dur = c.duration.takeIf { it > 0 } ?: 0
                    if (pos != _state.value.positionMs || dur != _state.value.durationMs) {
                        _state.update { it.copy(positionMs = pos, durationMs = dur) }
                    }
                }
                delay(500)
            }
        }
    }

    private fun restore(level: String): PlayerState {
        return runCatching {
            val file = playbackFile(context)
            if (!file.exists()) return PlayerState(level = level)
            val saved = json.decodeFromString(SavedPlayback.serializer(), file.readText())
            PlayerState(
                queue = saved.queue,
                index = saved.index,
                positionMs = saved.positionMs,
                level = level,
                repeatMode = saved.repeatMode,
                shuffle = saved.shuffle,
            )
        }.getOrDefault(PlayerState(level = level))
    }

    private companion object {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

        fun playbackFile(context: Context): File = File(context.filesDir, "playback.json")

        fun writeFileAtomic(target: File, content: String) {
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(content)
            if (!tmp.renameTo(target)) {
                target.writeText(content)
                tmp.delete()
            }
        }
    }
}

@kotlinx.serialization.Serializable
private data class SavedPlayback(
    val queue: List<Track> = emptyList(),
    val index: Int = -1,
    val positionMs: Long = 0,
    val level: String = "exhigh",
    val repeatMode: Int = 0,
    val shuffle: Boolean = false,
)

/** Bridges a ListenableFuture into a coroutine. */
private suspend fun <T> ListenableFuture<T>.await(): T =
    suspendCancellableCoroutine { cont ->
        addListener(
            {
                runCatching { get() }
                    .onSuccess { cont.resume(it) }
                    .onFailure { cont.resumeWith(Result.failure(it)) }
            },
            DIRECT_EXECUTOR,
        )
        cont.invokeOnCancellation { cancel(false) }
    }

private val DIRECT_EXECUTOR = Executor { it.run() }
