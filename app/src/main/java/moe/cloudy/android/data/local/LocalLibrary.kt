package moe.cloudy.android.data.local

import android.content.Context
import android.provider.MediaStore
import moe.cloudy.android.data.netease.Album
import moe.cloudy.android.data.netease.Artist
import moe.cloudy.android.data.netease.Track

/** The songs on this phone, as the system's media store knows them. */
class LocalLibrary(private val context: Context) {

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
}
