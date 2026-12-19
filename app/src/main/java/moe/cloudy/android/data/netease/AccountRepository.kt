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

    private val _savedPlaylists = MutableStateFlow<List<Playlist>>(emptyList())
    val savedPlaylists: StateFlow<List<Playlist>> = _savedPlaylists.asStateFlow()

    private val _albums = MutableStateFlow<List<AlbumProfile>>(emptyList())
    val albums: StateFlow<List<AlbumProfile>> = _albums.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var gen = 0

    /** Whether a session cookie is kept, even if this launch could not load it. */
    val hasSession: Boolean get() = netease.hasSession

    /** Loads who is signed in and their playlists; a network failure keeps the current session. */
    fun refresh() {
        val g = ++gen
        _loading.value = true
        _error.value = null
        scope.launch {
            val result = runCatching { netease.account() }
            if (g != gen) return@launch
            result.onFailure {
                // Offline is not signed out: keep the profile and lists we had.
                _error.value = it.message ?: "网络连接失败"
                _loading.value = false
                return@launch
            }
            val prof = result.getOrNull()
            val previousId = _profile.value?.userId
            _profile.value = prof
            if (prof == null) {
                // NetEase answered, but with nobody: the kept session is dead.
                _playlists.value = emptyList()
                _savedPlaylists.value = emptyList()
                _albums.value = emptyList()
                _loading.value = false
                runCatching { netease.logout() }
                return@launch
            }
            if (previousId != null && previousId != prof.userId) {
                _playlists.value = emptyList()
                _savedPlaylists.value = emptyList()
                _albums.value = emptyList()
            }
            val lists = runCatching { netease.userPlaylists(prof.userId) }
            if (g != gen) return@launch
            lists.onSuccess {
                _playlists.value = it.first
                _savedPlaylists.value = it.second
            }
                .onFailure { _error.value = it.message ?: "歌单加载失败" }
            runCatching { netease.subscribedAlbums() }
                .onSuccess { if (g == gen) _albums.value = it }
                .onFailure { if (g == gen) _error.value = it.message ?: "专辑加载失败" }
            _loading.value = false
        }
    }

    fun signedInBy(profile: Profile) {
        if (_profile.value?.userId != profile.userId) {
            _playlists.value = emptyList()
            _savedPlaylists.value = emptyList()
            _albums.value = emptyList()
        }
        _profile.value = profile
        refresh()
    }

    fun signOut() {
        gen++
        // Personal state disappears at once; ending the session can wait.
        _profile.value = null
        _playlists.value = emptyList()
        _savedPlaylists.value = emptyList()
        _albums.value = emptyList()
        _loading.value = false
        _error.value = null
        scope.launch { runCatching { netease.logout() } }
    }
}
