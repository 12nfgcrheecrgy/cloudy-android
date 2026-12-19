package moe.cloudy.android.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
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
import moe.cloudy.android.data.netease.chorusOf
import moe.cloudy.android.data.netease.songTags
import moe.cloudy.android.data.netease.secureUrl
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.netease.Stream
import moe.cloudy.android.data.listen.ListenLogRepository
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.audio.AudioEngine
import moe.cloudy.android.lyrics.Line
import moe.cloudy.android.lyrics.LyricsParser
import moe.cloudy.android.lyrics.OtherWordLyrics
import java.io.File
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.math.min
import kotlin.math.pow
import java.util.concurrent.ConcurrentHashMap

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
    /** The playlist the queue was played from, for going on where it was left. */
    val source: Long? = null,
    /** Where NetEase marks the chorus, or -1 when it does not. */
    val chorusStartMs: Long = -1,
    val chorusEndMs: Long = -1,
) {
    val track: Track? get() = queue.getOrNull(index)
    val playMode: PlayMode get() = modeOf(repeatMode, shuffle)
}

/**
 * The queue and the controls, over a Media3 controller to [PlaybackService]:
 * the Android counterpart of the desktop player's queue. State changes on the
 * main thread only; resolving a stream happens off it. A generation counter
 * drops a reply that a newer play() made stale, as the desktop's does.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlayerRepository(
    private val context: Context,
    private val netease: NeteaseClient,
    initialLevel: String = "exhigh",
    private val listenLog: ListenLogRepository? = null,
    private val accountId: () -> Long = { 0L },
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
    private var userSettings: Settings = Settings()
    private var masterFade = 1f
    private var normalizeGain = 1f
    private var trackGainDb = 0.0
    private var chorusGen = 0
    private var autoGen = 0
    private var prefetchJob: Job? = null
    @Volatile
    private var prefetchWriter: CacheWriter? = null
    private val resolvedStreams = ConcurrentHashMap<String, ResolvedStream>()
    private val prefetching = ConcurrentHashMap.newKeySet<String>()
    private data class ResolvedStream(val stream: Stream, val at: Long)
    /** Where a downloaded copy of a track may be; set by the app container. */
    @Volatile
    var localLookup: ((Track) -> String?)? = null
    private var listenEventId: Long? = null
    private var listenAccountId = 0L
    private var listenBasePos = 0L
    private var lastReportAt = 0L
    @Volatile
    private var togetherActive = false

    /** 一起听 rooms do not crossfade; the room sets this while one is open. */
    fun setTogetherActive(active: Boolean) {
        togetherActive = active
        if (active) {
            fadeJob?.cancel()
            masterFade = 1f
            updateVolume()
        }
    }

    private val disconnectListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            if (this@PlayerRepository.controller === controller) {
                this@PlayerRepository.controller = null
                _state.update { it.copy(playing = false, loading = false) }
            }
        }
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(playing = isPlaying) }
            if (isPlaying) fadeIn() else savePosition()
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
            val c = runCatching {
                MediaController.Builder(context, token)
                    .setListener(disconnectListener)
                    .buildAsync()
                    .await()
            }.getOrElse { e ->
                _state.update { it.copy(loading = false, error = "无法连接播放服务：" + (e.message ?: "未知错误")) }
                return@launch
            }
            controller = c
            c.addListener(listener)
            if (c.isPlaying) _state.update { it.copy(playing = true) }
            startPolling()
        }
    }

    /** Plays the track at index within queue, resolving its stream first. */
    fun play(queue: List<Track>, index: Int, startPositionMs: Long = 0, source: Long? = null) {
        startPlay(queue, index, startPositionMs, source)
    }

    /** The listener's choices that shape playback: fade, transition and normalization. */
    fun applySettings(settings: Settings) {
        val wasOff = userSettings.transition == "off"
        userSettings = settings
        if (settings.transition == "off" || settings.highFidelity) {
            fadeJob?.cancel()
            masterFade = 1f
        }
        recomputeGain()
        if (settings.transition == "off" && !wasOff) masterFade = 1f
        updateVolume()
    }

    private fun recomputeGain() {
        normalizeGain = if (userSettings.normalize && !userSettings.highFidelity && trackGainDb != 0.0) {
            // NetEase gives a gain in dB with the stream; keep it sane so a
            // bad answer never silences or distorts a song.
            10.0.pow(trackGainDb / 20.0).toFloat().coerceIn(0.2f, 1f)
        } else {
            1f
        }
    }

    private fun updateVolume() {
        controller?.volume = (masterFade * normalizeGain).coerceIn(0f, 1f)
    }

    /** Plays queue[index], noting the playlist it came from, or none. */
    private fun startPlay(queue: List<Track>, index: Int, startPositionMs: Long, source: Long?) {
        if (index !in queue.indices) return
        prefetchJob?.cancel()
        runCatching { prefetchWriter?.cancel() }
        prefetchWriter = null
        updateListenHeard()
        listenEventId = null
        val gen = ++playGen
        val track = queue[index]
        _state.update {
            it.copy(
                queue = queue,
                index = index,
                source = source,
                error = null,
                loading = true,
                positionMs = startPositionMs,
                chorusStartMs = -1,
                chorusEndMs = -1,
            )
        }
        persist()
        loadLyrics(track)
        loadChorus(track)
        loadAutoEffects(track)
        val acct = accountId()
        if (acct >= 0) {
            scope.launch {
                val id = runCatching { listenLog?.start(track, acct, source) }.getOrNull()
                if (gen == playGen && id != null) {
                    listenEventId = id
                    listenAccountId = acct
                    listenBasePos = startPositionMs
                }
            }
        }
        scope.launch {
            val c = awaitController() ?: run {
                _state.update { it.copy(loading = false, error = "播放服务未就绪") }
                return@launch
            }
            val playedLocal = track.localPath.ifEmpty {
                if (userSettings.preferLocal) localLookup?.invoke(track).orEmpty() else ""
            }
            val item: MediaItem = if (playedLocal.isNotEmpty()) {
                if (gen != playGen) return@launch
                trackGainDb = 0.0
                recomputeGain()
                MediaItem.Builder()
                    .setMediaId("local:${track.id}")
                    .setUri(android.net.Uri.fromFile(java.io.File(playedLocal)))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.name)
                            .setArtist(track.artistNames)
                            .build(),
                    )
                    .build()
            } else {
                val level = _state.value.level
                val key = streamKey(track.id, level)
                val now = System.currentTimeMillis()
                val cachedStream = resolvedStreams[key]
                    ?.takeIf { now - it.at <= STREAM_TTL_MS && it.stream.url.isNotEmpty() }
                    ?.stream
                val stream = if (cachedStream != null) {
                    Result.success(cachedStream)
                } else {
                    withContext(Dispatchers.IO) {
                        runCatching { netease.songURL(track.id, level) }
                    }
                }
                if (gen != playGen) return@launch // a newer play() came
                val result = stream.getOrElse { e ->
                    _state.update { it.copy(loading = false, error = e.message ?: "播放失败") }
                    return@launch
                }
                if (gen != playGen) return@launch
                if (cachedStream == null) {
                    resolvedStreams[key] = ResolvedStream(result, System.currentTimeMillis())
                }
                trackGainDb = result.gain
                recomputeGain()
                updateVolume()
                MediaItem.Builder()
                    .setMediaId(track.id.toString())
                    .setUri(result.url)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.name)
                            .setArtist(track.artistNames)
                            .setArtworkUri(track.album.picUrl.takeIf { it.isNotEmpty() }?.let { android.net.Uri.parse(secureUrl(it)) })
                            .build(),
                    )
                    .build()
            }
            c.setMediaItem(item)
            c.prepare()
            if (startPositionMs > 0) c.seekTo(startPositionMs)
            c.play()
            schedulePrefetch(queue, index)
        }
    }

    /**
     * 预加载下一首: resolve its URL once and keep the first ~30 seconds in
     * the same Media3 stream cache the player reads. The next song then
     * starts from the cache while the rest streams in. Failures are silent;
     * the normal startPlay path remains the fallback.
     */
    private fun schedulePrefetch(queue: List<Track>, index: Int) {
        prefetchJob?.cancel()
        runCatching { prefetchWriter?.cancel() }
        prefetchWriter = null
        val state = _state.value
        if (index !in queue.indices || queue.size <= 1 || state.shuffle) return
        val nextIndex = (index + 1) % queue.size
        if (nextIndex == index) return
        val next = queue[nextIndex]
        val level = state.level
        val key = streamKey(next.id, level)
        if (next.localPath.isNotEmpty()) return
        if (userSettings.preferLocal && localLookup?.invoke(next) != null) return
        if (prefetching.contains(key)) return
        prefetchJob = scope.launch {
            // Leave the current stream the bandwidth it needs; only prefetch
            // once it has a few seconds buffered ahead (or is a local file).
            // Wait up to twelve seconds for that room.
            var ready = false
            var total = 0L
            var step = 1500L
            while (total < 12_000) {
                delay(step)
                total += step
                step = 1000L
                val playingLocal = _state.value.track?.localPath?.isNotEmpty() == true
                val c = controller
                if (playingLocal || (c != null && c.bufferedPosition - c.currentPosition >= 5000)) {
                    ready = true
                    break
                }
            }
            if (!ready) return@launch
            val cached = resolvedStreams[key]?.takeIf { System.currentTimeMillis() - it.at <= STREAM_TTL_MS }?.stream
            val stream = cached ?: withContext(Dispatchers.IO) {
                runCatching { netease.songURL(next.id, level) }.getOrNull()
            } ?: return@launch
            if (stream.url.isEmpty() || !prefetching.add(key)) return@launch
            try {
                resolvedStreams[key] = ResolvedStream(stream, System.currentTimeMillis())
                cachePrefetch(stream.url, prefetchLength(stream, next))
            } finally {
                prefetching.remove(key)
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun cachePrefetch(url: String, length: Long) = withContext(Dispatchers.IO) {
        val cache = SimpleCacheHolder.get(context)
        val factory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val dataSource = factory.createDataSourceForDownloading()
        val spec = DataSpec.Builder()
            .setUri(url)
            .setPosition(0)
            .setLength(length)
            .build()
        val writer = CacheWriter(dataSource, spec, ByteArray(64 * 1024), null)
        prefetchWriter = writer
        try {
            writer.cache()
        } catch (_: Exception) {
            // A cancelled or failed prefetch never affects playback.
        } finally {
            if (prefetchWriter === writer) prefetchWriter = null
        }
    }

    private fun prefetchLength(stream: Stream, track: Track): Long {
        val duration = track.duration
        val size = stream.size
        if (duration > 0 && size > 0) {
            val proportional = size * (PREFETCH_SECONDS * 1000L) / duration
            return proportional.coerceIn(PREFETCH_MIN_BYTES, PREFETCH_CAP_BYTES)
        }
        return 1_000_000L
    }

    private fun streamKey(id: Long, level: String): String = "$id:$level"

    fun pause() {
        updateListenHeard()
        fadeOutAnd { controller?.pause() }
    }

    fun toggle() {
        val c = controller ?: return
        when {
            c.isPlaying -> fadeOutAnd { c.pause() }
            c.playbackState == Player.STATE_IDLE -> resume()
            else -> c.play()
        }
    }

    /** Fades the sound in over a moment, the desktop's ease into a song. */
    private fun fadeIn() {
        val c = controller ?: return
        fadeJob?.cancel()
        val settings = userSettings
        val ms = when {
            togetherActive -> 0
            settings.transition == "off" -> 0
            settings.transition == "smart" -> 700
            else -> min(2000, settings.crossfadeSec * 1000)
        }
        if (ms <= 0) {
            masterFade = 1f
            updateVolume()
            return
        }
        masterFade = 0f
        fadeJob = scope.launch {
            val steps = 24
            for (i in 1..steps) {
                masterFade = i.toFloat() / steps
                updateVolume()
                delay((ms / steps).toLong().coerceAtLeast(1))
            }
            masterFade = 1f
            updateVolume()
        }
    }

    private fun fadeOutAnd(then: () -> Unit) {
        val c = controller ?: return
        fadeJob?.cancel()
        fadeJob = scope.launch {
            for (i in 10 downTo 0) {
                masterFade = i / 10f
                updateVolume()
                delay(20)
            }
            then()
            // A notification's play bypasses fadeIn until the listener runs;
            // never leave the controller silently at zero volume.
            masterFade = 1f
            updateVolume()
        }
    }

    fun resume() {
        val c = controller
        val s = _state.value
        if (c == null || c.playbackState == Player.STATE_IDLE) {
            if (s.track == null) return
            startPlay(s.queue, s.index, s.positionMs, s.source)
        } else {
            c.play()
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0)) }
    }

    fun next() = advance(auto = false)

    /** Puts a song after the one playing, to be heard next. */
    fun playNext(track: Track) {
        val s = _state.value
        if (s.index < 0) {
            play(listOf(track), 0)
            return
        }
        var cur = s.index
        val had = s.queue.indexOfFirst { it.id == track.id }
        // The song playing is next by itself; the song comes once otherwise.
        if (had == cur) return
        val queue = s.queue.toMutableList()
        if (had >= 0) {
            queue.removeAt(had)
            if (had < cur) cur -= 1
        }
        val at = (cur + 1).coerceAtMost(queue.size)
        queue.add(at, track)
        _state.update { it.copy(queue = queue, index = cur) }
        persist()
    }

    /** Plays the song playing again from its start. */
    fun replay() {
        if (_state.value.track == null) return
        seekTo(0)
        resume()
    }

    fun previous() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val prev = previousQueueIndex(s.shuffle, s.queue.size, s.index) ?: return
        startPlay(s.queue, prev, 0, s.source)
    }

    fun setRepeat(mode: Int) {
        val (repeat, shuffle) = normalizeMode(mode, _state.value.shuffle)
        _state.update { it.copy(repeatMode = repeat, shuffle = shuffle) }
        persist()
    }

    fun setShuffle(on: Boolean) {
        val (repeat, shuffle) = normalizeMode(_state.value.repeatMode, on)
        _state.update { it.copy(repeatMode = repeat, shuffle = shuffle) }
        persist()
    }

    /** The single mode button: 顺序 → 列表循环 → 单曲循环 → 随机 → 顺序. */
    fun cycleMode() {
        val next = modeFields(nextMode(_state.value.playMode))
        _state.update { it.copy(repeatMode = next.first, shuffle = next.second) }
        persist()
    }

    private fun advance(auto: Boolean) {
        val s = _state.value
        when (val step = nextQueueStep(s.repeatMode, s.shuffle, s.queue.size, s.index, auto)) {
            QueueStep.ReplayCurrent -> {
                // Repeat one replays in place rather than asking for the stream again.
                controller?.seekTo(0)
                controller?.play()
                _state.update { it.copy(positionMs = 0) }
            }
            QueueStep.Stop -> Unit
            is QueueStep.Play -> startPlay(s.queue, step.index, 0, s.source)
        }
    }

    /** The level comes from the settings; a new one replays in place if playing. */
    fun setLevel(level: String) {
        if (level == _state.value.level) return
        _state.update { it.copy(level = level) }
        persist()
        val s = _state.value
        if (s.track != null && s.playing) startPlay(s.queue, s.index, s.positionMs, s.source)
    }

    /** Saves the queue and its place for the next launch. */
    fun persist() {
        val s = _state.value
        scope.launch(Dispatchers.IO) {
            runCatching {
                val saved = SavedPlayback(s.queue, s.index, s.positionMs, s.level, s.repeatMode, s.shuffle, s.source)
                writeFileAtomic(playbackFile(context), json.encodeToString(SavedPlayback.serializer(), saved))
            }
        }
    }

    fun savePosition() {
        val c = controller ?: return
        _state.update { it.copy(positionMs = c.currentPosition.coerceAtLeast(0)) }
        updateListenHeard()
        persist()
    }

    /** Adds the part of the song heard since it started to the listening ledger. */
    private fun updateListenHeard() {
        val id = listenEventId ?: return
        val pos = _state.value.positionMs.coerceAtLeast(0)
        val heard = (pos - listenBasePos).coerceAtLeast(0)
        scope.launch { runCatching { listenLog?.heard(id, heard, listenAccountId) } }
    }

    /** Jumps to NetEase's marked chorus of the song playing. */
    fun seekToChorus() {
        val s = _state.value
        if (s.chorusStartMs >= 0) seekTo(s.chorusStartMs)
    }

    private fun loadChorus(track: Track) {
        val gen = ++chorusGen
        if (track.localPath.isNotEmpty()) return
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching { netease.chorusOf(track.id) }.getOrNull()
            }
            if (gen != chorusGen) return@launch
            if (found != null) {
                _state.update { it.copy(chorusStartMs = found.first, chorusEndMs = found.second) }
            }
        }
    }

    /** 智能音效/情绪调音: chooses from the song's wiki tags, if the listener asked. */
    private fun loadAutoEffects(track: Track) {
        val preset = userSettings.effectsPreset
        if (!userSettings.effectsOn || userSettings.highFidelity || (preset != "smart" && preset != "mood")) return
        val gen = ++autoGen
        scope.launch {
            val tags = withContext(Dispatchers.IO) {
                runCatching { netease.songTags(track.id) }.getOrNull()
            } ?: return@launch
            if (gen != autoGen) return@launch
            val chosen = AudioEngine.autoPreset(tags.first, tags.second, preset == "mood")
            AudioEngine.configure(userSettings.copy(effectsPreset = chosen))
        }
    }

    private fun loadLyrics(track: Track) {
        val gen = ++lyricsGen
        _state.update { it.copy(lyrics = emptyList()) }
        scope.launch {
            val lines = withContext(Dispatchers.IO) {
                if (track.localPath.isNotEmpty()) {
                    val audio = File(track.localPath)
                    val sidecar = File(audio.parentFile, audio.nameWithoutExtension + ".lrc")
                    runCatching {
                        if (sidecar.exists()) LyricsParser.fromText(sidecar.readText()) else emptyList()
                    }.getOrDefault(emptyList())
                } else {
                    val built = runCatching { netease.lyrics(track.id) }.getOrNull()?.let {
                        LyricsParser.build(it.lrc, it.translation, it.yrc)
                    } ?: emptyList()
                    if (userSettings.wordLyricsOther && built.none { it.timed && it.words.isNotEmpty() }) {
                        runCatching { OtherWordLyrics.find(track.id) }.getOrNull() ?: built
                    } else {
                        built
                    }
                }
            }
            if (gen != lyricsGen) return@launch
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
                    // 淡入淡出: as a song nears its end its sound recedes over
                    // the configured seconds; the next one comes in on fadeIn.
                    val settings = userSettings
                    if (c.isPlaying && !togetherActive && settings.transition != "off" && dur > 0) {
                        val fadeMs = when (settings.transition) {
                            "smart" -> min(3000, settings.crossfadeSec * 1000)
                            else -> settings.crossfadeSec * 1000
                        }
                        val remaining = dur - pos
                        if (fadeMs > 0 && remaining in 1..fadeMs && (fadeJob?.isActive != true)) {
                            masterFade = (remaining.toFloat() / fadeMs).coerceIn(0.02f, 1f)
                            updateVolume()
                        }
                    }
                    // Report the play to NetEase's listening record every
                    // twenty seconds when the listener asked for it.
                    val now = System.currentTimeMillis()
                    if (c.isPlaying && now - lastReportAt > 20_000) {
                        lastReportAt = now
                        updateListenHeard()
                        val uid = accountId()
                        if (uid > 0 && userSettings.scrobble) {
                            scope.launch { runCatching { listenLog?.report(uid, true) } }
                        }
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
            // A downloaded file removed outside the app must not come back in
            // the restored queue as a track that cannot play.
            val savedTrack = saved.queue.getOrNull(saved.index)
            val kept = saved.queue.filter { it.localPath.isEmpty() || File(it.localPath).exists() }
            val index = if (savedTrack == null) -1 else kept.indexOfFirst { it.id == savedTrack.id }
            PlayerState(
                queue = kept,
                index = index,
                positionMs = if (index == saved.index) saved.positionMs else 0,
                level = level,
                repeatMode = saved.repeatMode,
                shuffle = saved.shuffle,
                source = saved.source,
            )
        }.getOrDefault(PlayerState(level = level))
    }

    private companion object {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        const val STREAM_TTL_MS = 10L * 60 * 1000
        const val PREFETCH_SECONDS = 30
        const val PREFETCH_MIN_BYTES = 256L * 1024
        const val PREFETCH_CAP_BYTES = 8L * 1024 * 1024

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
    val source: Long? = null,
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
