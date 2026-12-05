package moe.cloudy.android.data.store

import android.content.Context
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.player.PlayerRepository
import java.io.File
import java.util.concurrent.TimeUnit

/** Where a playlist was left: the song, its place in the list, and how far in. */
@Serializable
data class Spot(
    val song: Long = 0,
    val index: Int = 0,
    val positionMs: Long = 0,
    /** Unix milliseconds, for dropping old ones. */
    val at: Long = 0,
)

/**
 * Where each playlist was left, kept in resume.json: a playlist played, then
 * left for other songs, offers to go on from the song it was left at, as the
 * desktop does (#145). The queue's playlist source comes from the player.
 */
class ResumeRepository(private val context: Context, player: PlayerRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _spots = MutableStateFlow<Map<Long, Spot>>(emptyMap())
    val spots: StateFlow<Map<Long, Spot>> = _spots.asStateFlow()

    private var lastSource: Long? = null
    private var lastWritten = ""
    private var saveJob: Job? = null

    init {
        _spots.value = load()
        lastWritten = readFile()
        scope.launch {
            player.state.collect { s -> note(s) }
        }
    }

    /** Where the playlist playlistId was left, if that song is still in tracks. */
    fun spotFor(playlistId: Long, tracks: List<Track>): Spot? =
        resumeSpot(_spots.value, playlistId, tracks)

    private fun note(s: moe.cloudy.android.player.PlayerState) {
        val source = s.source
        val track = s.track
        if (source != lastSource) {
            // Leaving a playlist keeps where it was; the next save is due at once.
            lastSource = source
            flush()
            if (source == null || track == null) return
        }
        if (source == null || track == null) return
        val previous = _spots.value[source]
        val second = s.positionMs / 1000
        if (previous != null && previous.song == track.id && previous.positionMs / 1000 == second) return
        val spot = Spot(song = track.id, index = s.index, positionMs = s.positionMs, at = System.currentTimeMillis())
        _spots.update { it + (source to spot) }
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(1500)
            flush()
        }
    }

    private fun flush() {
        saveJob?.cancel()
        saveJob = null
        val kept = _spots.value
            .filterValues { System.currentTimeMillis() - it.at < KEPT_MS }
            .entries
            .sortedByDescending { it.value.at }
            .take(MAX_SPOTS)
            .associate { it.key to it.value }
        if (kept.size != _spots.value.size) _spots.value = kept
        val text = runCatching { json.encodeToString(ResumeFile.serializer(), ResumeFile(kept)) }
            .getOrNull() ?: return
        if (text == lastWritten) return
        writeAtomic(text)
        lastWritten = text
    }

    private fun load(): Map<Long, Spot> = runCatching {
        val file = resumeFile()
        if (!file.exists()) return emptyMap()
        json.decodeFromString(ResumeFile.serializer(), file.readText()).spots
            .filterValues { System.currentTimeMillis() - it.at < KEPT_MS }
    }.getOrDefault(emptyMap())

    private fun readFile(): String = runCatching { resumeFile().readText() }.getOrDefault("")

    private fun resumeFile(): File = File(context.filesDir, "resume.json")

    private fun writeAtomic(text: String) {
        val target = resumeFile()
        runCatching {
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(target)) {
                target.writeText(text)
                tmp.delete()
            }
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val MAX_SPOTS = 200
        val KEPT_MS = TimeUnit.DAYS.toMillis(60)
    }
}

/**
 * Where the playlist was left, if that song is still in tracks and not at the
 * very start of the playlist: there is nothing to go on to there.
 */
fun resumeSpot(spots: Map<Long, Spot>, playlistId: Long, tracks: List<Track>): Spot? {
    val spot = spots[playlistId] ?: return null
    val index = tracks.indexOfFirst { it.id == spot.song }
    if (index < 0) return null
    if (index == 0 && spot.positionMs < 1000) return null
    return spot.copy(index = index)
}

@Serializable
private data class ResumeFile(val spots: Map<Long, Spot> = emptyMap())
