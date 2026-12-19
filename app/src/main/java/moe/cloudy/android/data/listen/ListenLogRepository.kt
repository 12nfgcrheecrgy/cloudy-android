package moe.cloudy.android.data.listen

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.store.AppDatabase
import moe.cloudy.android.data.store.ListenEventEntity

/**
 * 听歌账本: every song played here, kept for the weekly report and 听歌排行,
 * and, when the listener asked for it, sent to their NetEase listening
 * record. The desktop keeps the same ledger in files; Android keeps it in
 * Room so a week can be rebuilt after the process dies.
 */
class ListenLogRepository(
    private val db: AppDatabase,
    private val netease: NeteaseClient,
    private val scope: CoroutineScope,
) {
    private val _recent = MutableStateFlow<List<ListenEventEntity>>(emptyList())
    val recent: StateFlow<List<ListenEventEntity>> = _recent.asStateFlow()

    /** Records that a song started; returns its row id. */
    suspend fun start(track: Track, accountId: Long, source: Long? = null, atMs: Long = System.currentTimeMillis()): Long =
        withContext(Dispatchers.IO) {
            val id = db.listen().insert(
                ListenEventEntity(
                    accountId = accountId,
                    trackId = track.id,
                    name = track.name,
                    artist = track.artistNames,
                    source = source?.toString().orEmpty(),
                    atMs = atMs,
                ),
            )
            refresh(accountId)
            id
        }

    /** Adds how long the play was heard; a play counts from 30 seconds. */
    suspend fun heard(id: Long, playedMs: Long, accountId: Long) = withContext(Dispatchers.IO) {
        val event = db.listen().latest(accountId, 200).firstOrNull { it.id == id } ?: return@withContext
        db.listen().update(event.copy(playedMs = playedMs))
        refresh(accountId)
    }

    suspend fun refresh(accountId: Long) = withContext(Dispatchers.IO) {
        _recent.value = db.listen().latest(accountId, 100)
    }

    suspend fun eventsSince(accountId: Long, fromMs: Long): List<ListenEventEntity> =
        withContext(Dispatchers.IO) { db.listen().since(accountId, fromMs) }

    suspend fun latest(accountId: Long, limit: Int = 100): List<ListenEventEntity> =
        withContext(Dispatchers.IO) { db.listen().latest(accountId, limit) }

    /** Sends plays older than 30 seconds that have not been told yet. */
    suspend fun report(accountId: Long, enabled: Boolean) {
        if (!enabled) return
        val pending = withContext(Dispatchers.IO) { db.listen().unreported(50) }
        for (event in pending) {
            if (event.accountId != accountId) continue
            val seconds = (event.playedMs / 1000).toInt().coerceAtLeast(0)
            if (seconds < 30) continue
            val source = event.source.toLongOrNull() ?: 0
            val result = runCatching { netease.scrobble(event.trackId, source, seconds) }
            if (result.isSuccess) {
                withContext(Dispatchers.IO) {
                    db.listen().update(event.copy(reported = true))
                }
            } else {
                break
            }
        }
        refresh(accountId)
    }

    suspend fun clear(accountId: Long) = withContext(Dispatchers.IO) {
        db.listen().clearAccount(accountId)
        _recent.value = emptyList()
    }

    fun postRefresh(accountId: Long) {
        scope.launch { runCatching { refresh(accountId) } }
    }
}
