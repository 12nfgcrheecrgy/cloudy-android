package moe.cloudy.android.data.netease

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Who is signed in and what they have: the desktop app's account state.
 * Loading resets what is personal, so a reply that a later sign-out or
 * sign-in made stale is dropped by its generation.
 */
class AccountRepository(private val netease: NeteaseClient) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _profile = MutableStateFlow<Profile?>(null)
    val profile: StateFlow<Profile?> = _profile.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private var gen = 0

    /** Loads who is signed in and their playlists; a failing list leaves who signed in. */
    fun refresh() {
        val g = ++gen
        _loading.value = true
        scope.launch {
            val prof = runCatching { netease.account() }.getOrNull()
            if (g != gen) return@launch
            _profile.value = prof
            if (prof == null) {
                _playlists.value = emptyList()
                _loading.value = false
                return@launch
            }
            val lists = runCatching { netease.userPlaylists(prof.userId) }.getOrNull()
            if (g != gen) return@launch
            _playlists.value = lists?.first ?: emptyList()
            _loading.value = false
        }
    }

    fun signedInBy(profile: Profile) {
        _profile.value = profile
        refresh()
    }

    fun signOut() {
        gen++
        scope.launch {
            runCatching { netease.logout() }
            _profile.value = null
            _playlists.value = emptyList()
        }
    }
}
