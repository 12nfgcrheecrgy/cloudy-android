package moe.cloudy.android.data.together

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.TogetherException
import moe.cloudy.android.data.netease.TogetherRoom
import moe.cloudy.android.data.netease.TogetherSnapshot
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.netease.parseTogetherLink
import moe.cloudy.android.data.netease.togetherAccept
import moe.cloudy.android.data.netease.togetherCreate
import moe.cloudy.android.data.netease.togetherEnd
import moe.cloudy.android.data.netease.togetherHeartbeat
import moe.cloudy.android.data.netease.togetherInvite
import moe.cloudy.android.data.netease.togetherLink
import moe.cloudy.android.data.netease.togetherReplace
import moe.cloudy.android.data.netease.togetherSend
import moe.cloudy.android.data.netease.togetherSync
import moe.cloudy.android.data.netease.togetherStatus
import moe.cloudy.android.player.PlayerRepository
import kotlin.math.abs

/** What the 一起听 page shows. */
data class TogetherUiState(
    val room: TogetherRoom? = null,
    val tracks: List<Track> = emptyList(),
    val snapshot: TogetherSnapshot? = null,
    val joinedAtMs: Long = 0,
    val busy: Boolean = false,
    val error: String? = null,
    val synced: Boolean = true,
    val status: String = "",
)

/**
 * 一起听: keeps the player in step with a NetEase two-person room, as the
 * desktop's together.go does. It polls the room and heartbeats while in it,
 * applies another member's commands once, and reports the listener's own
 * play/pause, song change, seek and shared queue back. Local playback is
 * never the origin of an echo: the moment a remote command is applied is
 * remembered, and the next poll takes that state as the new baseline.
 */
class TogetherRepository(
    private val netease: NeteaseClient,
    private val player: PlayerRepository,
    private val selfId: () -> Long,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(TogetherUiState())
    val state: StateFlow<TogetherUiState> = _state.asStateFlow()

    private var loop: Job? = null
    private var appliedSeq = 0L
    private var lastTrack = 0L
    private var lastPlaying = false
    private var lastProgress = 0L
    private var lastProgressAt = 0L
    private var suppressUntil = 0L
    private var lastIds: List<Long> = emptyList()
    private var seq = 0L
    private var sending = false

    fun restore() {
        scope.launch {
            runCatching { netease.togetherStatus() }.onSuccess { st ->
                if (st.inRoom && st.roomInfo.roomId.isNotEmpty()) start(st.roomInfo)
            }
        }
    }

    fun create() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        scope.launch {
            runCatching { netease.togetherCreate() }
                .onSuccess { start(it) }
                .onFailure { _state.update { s -> s.copy(busy = false, error = it.message ?: "创建一起听房间失败") } }
        }
    }

    fun joinLink(text: String) {
        val pair = parseTogetherLink(text)
        if (pair == null) {
            _state.update { it.copy(error = "没有找到一起听邀请链接；请粘贴完整链接") }
            return
        }
        join(pair.first, pair.second)
    }

    fun join(roomId: String, inviter: Long) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        scope.launch {
            runCatching { netease.togetherAccept(roomId, inviter) }
                .onSuccess { start(it) }
                .onFailure { _state.update { s -> s.copy(busy = false, error = it.message ?: "加入一起听房间失败") } }
        }
    }

    private fun start(room: TogetherRoom) {
        loop?.cancel()
        appliedSeq = 0
        lastIds = emptyList()
        lastTrack = 0
        lastPlaying = false
        lastProgress = 0
        lastProgressAt = System.currentTimeMillis()
        suppressUntil = System.currentTimeMillis() + 1500
        player.setTogetherActive(true)
        _state.value = TogetherUiState(room = room, joinedAtMs = System.currentTimeMillis(), busy = false)
        loop = scope.launch { run() }
    }

    fun leave() {
        val room = _state.value.room ?: return
        loop?.cancel()
        loop = null
        player.setTogetherActive(false)
        scope.launch { runCatching { netease.togetherEnd(room.roomId) } }
        _state.value = TogetherUiState()
    }

    fun invite(user: Long) {
        val room = _state.value.room ?: return
        scope.launch {
            runCatching { netease.togetherInvite(room.roomId, user) }
                .onSuccess { _state.update { it.copy(status = "已向对方发出邀请") } }
                .onFailure { err -> _state.update { it.copy(error = err.message ?: "邀请发送失败") } }
        }
    }

    fun inviteLink(): String {
        val room = _state.value.room ?: return ""
        val song = player.state.value.track?.id ?: 0
        return togetherLink(room.roomId, selfId(), song)
    }

    /** Shares the queue now in the player as the room's shared list. */
    fun shareQueue() {
        val room = _state.value.room ?: return
        val queue = player.state.value.queue
        if (queue.isEmpty()) return
        val ids = queue.map { it.id }
        val snap = _state.value.snapshot
        val versions = (snap?.versions ?: emptyMap()).toMutableMap()
        val me = selfId()
        if (me > 0) versions[me] = (versions[me] ?: 0) + 1
        scope.launch {
            runCatching { netease.togetherReplace(room.roomId, ids, ids, "ORDER_LOOP", versions) }
                .onFailure { err -> _state.update { it.copy(error = err.message ?: "共享歌单失败") } }
        }
    }

    fun goTo(index: Int) {
        val tracks = _state.value.tracks
        if (index !in tracks.indices) return
        player.play(tracks, index, 0)
        reportSong(tracks[index].id, playing = true, progress = 0)
    }

    fun toggleLocal() {
        if (player.state.value.playing) player.pause() else player.resume()
    }

    /** Sends the room a command for what the listener just did here. */
    private fun reportSong(songId: Long, playing: Boolean, progress: Long) {
        val room = _state.value.room ?: return
        val former = lastTrack
        seq++
        scope.launch {
            runCatching {
                netease.togetherSend(
                    room.roomId,
                    if (songId != former && former != 0L) "GOTO" else "PLAY",
                    former,
                    songId,
                    playing,
                    progress,
                    seq,
                )
            }.onFailure { err -> _state.update { it.copy(error = err.message ?: "上报房间失败") } }
        }
    }

    private suspend fun run() {
        while (scope.isActive) {
            val room = _state.value.room ?: break
            if (!loopIsActive()) break
            val result = runCatching { netease.togetherSync(room.roomId) }
            result.onSuccess { applySnapshot(it) }
                .onFailure { e ->
                    _state.update { it.copy(error = e.message ?: "一起听连接中断") }
                    if ((e as? TogetherException)?.code in setOf(301, 488)) {
                        leave()
                        return
                    }
                }
            val st = player.state.value
            val song = st.track?.id?.takeIf { it > 0 } ?: 0
            if (song > 0) {
                runCatching { netease.togetherHeartbeat(room.roomId, song, st.playing, st.positionMs) }
            }
            reportLocalChanges()
            _state.update { it.copy(busy = false) }
            delay(1500)
        }
    }

    private fun loopIsActive(): Boolean = loop?.isActive == true

    private suspend fun applySnapshot(snap: TogetherSnapshot) {
        _state.update { it.copy(snapshot = snap, synced = true) }
        if (snap.displayIds.isNotEmpty() && snap.displayIds != lastIds) {
            lastIds = snap.displayIds
            val details = runCatching { netease.songDetails(snap.displayIds) }.getOrDefault(emptyList())
            val byId = details.associateBy { it.id }
            val tracks = snap.displayIds.mapNotNull { byId[it] }
            _state.update { it.copy(tracks = tracks) }
        }
        if (snap.serverSeq == 0L || snap.serverSeq <= appliedSeq || snap.userId == selfId()) return
        appliedSeq = snap.serverSeq
        suppressUntil = System.currentTimeMillis() + 2000
        val tracks = _state.value.tracks
        val target = tracks.indexOfFirst { it.id == snap.targetSongId }
        val current = player.state.value
        when (snap.commandType) {
            "GOTO", "NEXT" -> if (target >= 0) {
                player.play(tracks, target, snap.progressMs)
            }
            "PROGRESS" -> if (current.track?.id == snap.targetSongId) player.seekTo(snap.progressMs)
            else -> {
                if (target >= 0 && current.track?.id != snap.targetSongId) {
                    player.play(tracks, target, snap.progressMs)
                }
            }
        }
        if (snap.playStatus == "PLAY") player.resume() else if (snap.playStatus == "PAUSE") player.pause()
        baseline(player.state.value)
    }

    private fun baseline(st: moe.cloudy.android.player.PlayerState) {
        lastTrack = st.track?.id ?: 0
        lastPlaying = st.playing
        lastProgress = st.positionMs
        lastProgressAt = System.currentTimeMillis()
    }

    /** Reports a local play/pause, song change or seek since the last poll. */
    private fun reportLocalChanges() {
        val st = player.state.value
        val room = _state.value.room ?: return
        val track = st.track ?: return
        val now = System.currentTimeMillis()
        if (now <= suppressUntil) {
            baseline(st)
            return
        }
        val song = track.id
        if (lastTrack != song) {
            baseline(st)
            reportSong(song, st.playing, st.positionMs)
            return
        }
        if (st.playing != lastPlaying) {
            baseline(st)
            seq++
            scope.launch {
                runCatching {
                    netease.togetherSend(
                        room.roomId,
                        if (st.playing) "PLAY" else "PAUSE",
                        lastTrack,
                        song,
                        st.playing,
                        st.positionMs,
                        seq,
                    )
                }
            }
            return
        }
        // A seek shows as a position away from where playing would have put it.
        val expected = lastProgress + if (lastPlaying) now - lastProgressAt else 0
        if (abs(st.positionMs - expected) > 3000) {
            baseline(st)
            seq++
            scope.launch {
                runCatching {
                    netease.togetherSend(
                        room.roomId,
                        "PROGRESS",
                        lastTrack,
                        song,
                        st.playing,
                        st.positionMs,
                        seq,
                    )
                }
            }
            return
        }
        if (st.playing) {
            lastProgress = st.positionMs
            lastProgressAt = now
        }
    }
}
