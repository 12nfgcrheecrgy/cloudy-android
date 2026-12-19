package moe.cloudy.android.data.local

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.cloudy.android.data.netease.Album
import moe.cloudy.android.data.netease.Artist
import moe.cloudy.android.data.netease.Track
import java.io.File

/** The songs on this phone, as the system's media store knows them. */
class LocalLibrary(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private fun importsFile(): File = File(context.filesDir, "local-imports.json")

    private fun importDir(): File = File(context.filesDir, "imported").apply { mkdirs() }

    /** The songs imported from files, including formats the system does not open itself. */
    fun imported(): List<Track> = runCatching {
        val f = importsFile()
        if (!f.exists()) return emptyList()
        json.decodeFromString(ListSerializer(Track.serializer()), f.readText())
            .filter { it.localPath.isNotEmpty() && File(it.localPath).exists() }
    }.getOrDefault(emptyList())

    private fun saveImported(list: List<Track>) {
        runCatching {
            val f = importsFile()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(ListSerializer(Track.serializer()), list))
            if (!tmp.renameTo(f)) {
                tmp.copyTo(f, overwrite = true)
                tmp.delete()
            }
        }
    }

    /**
     * Imports a file: a format the system decodes is kept as it is, and
     * WMA / AIFF / DSD (and anything else FFmpeg understands) is converted
     * to PCM WAV with the bundled FFmpeg. The imported copy lives in the
     * app's own files, beside the media library's songs.
     */
    suspend fun importAudio(uri: Uri, displayName: String?): Track = withContext(Dispatchers.IO) {
        val rawName = displayName?.takeIf { it.isNotBlank() } ?: "import-${System.currentTimeMillis()}"
        val ext = rawName.substringAfterLast('.', "").lowercase()
        val direct = ext in setOf("mp3", "flac", "m4a", "mp4", "aac", "wav", "ogg", "opus")
        val suffix = if (direct && ext.isNotEmpty()) ".$ext" else ".wav"
        val base = rawName.substringBeforeLast('.').ifBlank { "import-${System.currentTimeMillis()}" }
            .replace(Regex("""[\\/:*?"<>|]"""), "_").take(80)
        var target = File(importDir(), base + suffix)
        var n = 1
        while (target.exists()) {
            target = File(importDir(), "$base ($n)$suffix")
            n++
        }
        val temp = File(context.cacheDir, "local-import-" + System.currentTimeMillis() + "." + ext.ifEmpty { "bin" })
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { out -> input.copyTo(out) }
            } ?: throw java.io.IOException("打不开文件")
            if (direct) {
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
            } else {
                val session = FFmpegKit.executeWithArguments(
                    arrayOf(
                        "-y", "-i", temp.absolutePath, "-vn",
                        "-c:a", "pcm_s16le", "-ar", "44100", "-ac", "2",
                        target.absolutePath,
                    ),
                )
                if (!ReturnCode.isSuccess(session.returnCode) || !target.exists()) {
                    val reason = session.output?.lineSequence()?.lastOrNull { it.isNotBlank() }.orEmpty()
                    target.delete()
                    throw java.io.IOException(if (reason.isEmpty()) "无法解码这个音频文件" else reason.take(140))
                }
            }
        } finally {
            temp.delete()
        }
        var duration = 0L
        var title = ""
        var artist = ""
        var album = ""
        val mmr = MediaMetadataRetriever()
        runCatching {
            mmr.setDataSource(target.absolutePath)
            duration = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
        }
        runCatching { mmr.release() }
        val track = Track(
            id = -(System.nanoTime() and 0x7fffffffL).let { if (it == 0L) -1L else -it },
            name = title.ifEmpty { base },
            artists = if (artist.isNotBlank()) listOf(Artist(name = artist)) else listOf(Artist(name = "本地")),
            album = Album(name = album),
            duration = duration,
            localPath = target.absolutePath,
        )
        val list = imported() + track
        saveImported(list)
        track
    }

    fun scan(): List<Track> {
        val songs = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
        )
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} ASC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            while (cursor.moveToNext()) {
                val path = cursor.getString(dataCol) ?: continue
                songs.add(
                    Track(
                        id = cursor.getLong(idCol),
                        name = cursor.getString(titleCol).orEmpty(),
                        artists = listOf(Artist(name = cursor.getString(artistCol).orEmpty())),
                        album = Album(name = cursor.getString(albumCol).orEmpty()),
                        duration = cursor.getLong(durationCol),
                        localPath = path,
                    ),
                )
            }
        }
        return songs
    }

    /** The phone's media library and the imported files together. */
    fun all(): List<Track> = scan() + imported()
}
