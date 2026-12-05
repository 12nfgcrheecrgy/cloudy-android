package moe.cloudy.android.data.netease

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Which songs the listener liked. The heart changes at once as it is tapped,
 * and goes back where it was if NetEase refuses, so a refusal is never shown
 * as a heart that stays filled.
 */
class LikeRepository(private val netease: NeteaseClient, account: AccountRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _liked = MutableStateFlow<Set<Long>>(emptySet())
    val liked: StateFlow<Set<Long>> = _liked.asStateFlow()

    private var loadedUser: Long? = null

    init {
        scope.launch {
            account.profile.collect { profile ->
                if (profile == null) {
                    loadedUser = null
                    _liked.value = emptySet()
                } else if (profile.userId != loadedUser) {
                    loadedUser = profile.userId
                    load(profile.userId)
                }
            }
        }
    }

    fun isLiked(id: Long): Boolean = id in _liked.value

    /** Loads the liked songs again, for a refresh or a load that failed. */
    suspend fun refresh(uid: Long) {
        loadedUser = uid
        load(uid)
    }

    private suspend fun load(uid: Long) {
        _liked.value = runCatching { netease.likedIds(uid) }.getOrDefault(emptySet())
    }

    /**
     * Likes or unlikes a song. Returns what to say when NetEase refused, or
     * null when it went through.
     */
    suspend fun setLiked(id: Long, like: Boolean): String? {
        val before = _liked.value
        if ((id in before) == like) return null
        _liked.value = if (like) before + id else before - id
        return try {
            netease.like(id, like)
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _liked.value = before
            refusalReason(e) ?: e.message ?: "操作失败"
        }
    }
}
