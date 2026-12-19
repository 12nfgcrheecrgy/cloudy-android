package moe.cloudy.android.data.netease

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

/**
 * A number NetEase sends as a number or as a string ("01", "1/2" for a
 * disc), read as 0 when it is neither, as the desktop Num does.
 */
object NumSerializer : KSerializer<Int> {
    override val descriptor = PrimitiveSerialDescriptor("Num", PrimitiveKind.INT)
    override fun deserialize(decoder: Decoder): Int {
        val text = (decoder as JsonDecoder).decodeJsonElement().jsonPrimitive.content
        val part = text.trim().substringBefore("/").trim()
        return part.toIntOrNull()?.takeIf { it >= 0 } ?: 0
    }

    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)
}

@Serializable
data class Artist(val id: Long = 0, val name: String = "")

@Serializable
data class Album(
    val id: Long = 0,
    val name: String = "",
    @SerialName("picUrl") val picUrl: String = "",
    /** NetEase's flags; markExplicit among them. */
    val mark: Long = 0,
)

@Serializable
data class Privilege(
    val id: Long = 0,
    /** Below 0: taken down. */
    val st: Int = 0,
    /** The best bit rate the listener may play; 0 for none. */
    val pl: Int = 0,
    /** Whether the listener uploaded the track to their cloud drive. */
    val cs: Boolean = false,
)

@Serializable
data class Track(
    val id: Long,
    val name: String = "",
    @SerialName("ar") val artists: List<Artist> = emptyList(),
    @SerialName("al") val album: Album = Album(),
    /** Milliseconds. */
    @SerialName("dt") val duration: Long = 0,
    val fee: Int = 0,
    val mark: Long = 0,
    @Serializable(with = NumSerializer::class) @SerialName("no") val no: Int = 0,
    @Serializable(with = NumSerializer::class) @SerialName("cd") val cd: Int = 0,
    @SerialName("alia") val alias: List<String> = emptyList(),
    val reason: String = "",
    val privilege: Privilege? = null,
    @SerialName("programId") val programId: Long = 0,
    @SerialName("podcastId") val podcastId: Long = 0,
    val description: String = "",
    /** Where a downloaded or otherwise local song is; empty for a stream. */
    val localPath: String = "",
    /** 原唱, where NetEase knows the song this one covers (#484). */
    @SerialName("originSongSimpleData") val origin: TrackOrigin? = null,
) {
    /** Whether the listener can play the whole track, as the desktop Playable. */
    val playable: Boolean
        get() {
            if (localPath.isNotEmpty()) return true
            if (programId > 0) return true
            val p = privilege ?: return fee != 1 && fee != 4
            if (p.cs) return true
            return p.st >= 0 && p.pl > 0
        }

    /** How long the track lasts. */
    val lengthMs: Long get() = duration

    val artistNames: String get() = artists.joinToString(", ") { it.name }
}

@Serializable
data class PlaylistCreator(
    @SerialName("userId") val userId: Long = 0,
    val nickname: String = "",
)

@Serializable
data class TrackId(val id: Long = 0)

@Serializable
data class Playlist(
    val id: Long = 0,
    val name: String = "",
    @SerialName("coverImgUrl") val coverImgUrl: String = "",
    @SerialName("picUrl") val picUrl: String = "",
    val description: String = "",
    @SerialName("playCount") val playCount: Double = 0.0,
    val trackCount: Int = 0,
    @SerialName("updateFrequency") val updateFrequency: String = "",
    /** 5: the listener's liked songs. */
    @SerialName("specialType") val specialType: Int = 0,
    /** 10: only its creator sees it. */
    val privacy: Int = 0,
    /** The listener saved it. */
    val subscribed: Boolean = false,
    /** How many saved it, commented on it and shared it, on its page. */
    @SerialName("subscribedCount") val subscribedCount: Int = 0,
    @SerialName("commentCount") val commentCount: Int = 0,
    @SerialName("shareCount") val shareCount: Int = 0,
    val creator: PlaylistCreator = PlaylistCreator(),
    val tracks: List<Track> = emptyList(),
    @SerialName("trackIds") val trackIds: List<TrackId> = emptyList(),
) {
    val cover: String get() = coverImgUrl.ifEmpty { picUrl }
}

/** Who is signed in, as Account answers. */
@Serializable
data class Profile(
    @SerialName("userId") val userId: Long,
    val nickname: String = "",
    @SerialName("avatarUrl") val avatarUrl: String = "",
)

/**
 * Where a track streams from, and what it is, as the desktop Stream.
 * [url] and [path] are filled by the client, not NetEase's JSON.
 */
data class Stream(
    val url: String,
    val size: Long = 0,
    /** mp3, or flac for the lossless levels. */
    val type: String = "",
    val level: String = "",
    val gain: Double = 0.0,
    val peak: Double = 0.0,
)

/** An album as its page shows it, the desktop AlbumProfile. */
@Serializable
data class AlbumProfile(
    val id: Long = 0,
    val name: String = "",
    @SerialName("picUrl") val picUrl: String = "",
    val mark: Long = 0,
    val artists: List<Artist> = emptyList(),
    /** Unix milliseconds. */
    @SerialName("publishTime") val publishTime: Long = 0,
    /** How many songs it has. */
    val size: Int = 0,
    val description: String = "",
    /** When the listener saved it, Unix milliseconds; 0 when not saved. */
    @SerialName("subTime") val subTime: Long = 0,
)

/** Who an artist is, as their page shows them, the desktop ArtistProfile. */
@Serializable
data class ArtistProfile(
    val id: Long = 0,
    val name: String = "",
    /** The square portrait. */
    @SerialName("img1v1Url") val avatar: String = "",
    /** The wide picture. */
    @SerialName("picUrl") val picUrl: String = "",
    val alias: List<String> = emptyList(),
    val trans: String = "",
    @SerialName("briefDesc") val briefDesc: String = "",
    @SerialName("musicSize") val musicSize: Int = 0,
    @SerialName("albumSize") val albumSize: Int = 0,
    val followed: Boolean = false,
)

/** Someone on NetEase, as their page shows them. */
@Serializable
data class User(
    @SerialName("userId") val userId: Long = 0,
    val nickname: String = "",
    @SerialName("avatarUrl") val avatarUrl: String = "",
    val signature: String = "",
    val followeds: Int = 0,
    val follows: Int = 0,
)

/** How many listeners saved an album, commented on it and shared it. */
@Serializable
data class Counts(
    @SerialName("subCount") val saved: Int = 0,
    @SerialName("commentCount") val comments: Int = 0,
    @SerialName("shareCount") val shares: Int = 0,
)

/** Who wrote a comment. */
@Serializable
data class CommentUser(
    @SerialName("userId") val userId: Long = 0,
    val nickname: String = "",
    @SerialName("avatarUrl") val avatarUrl: String = "",
)

/** A comment this one answers. */
@Serializable
data class RepliedComment(val content: String = "")

/** A listener's comment on a song, an album, a playlist or a podcast. */
@Serializable
data class Comment(
    @SerialName("commentId") val id: Long = 0,
    val user: CommentUser = CommentUser(),
    val content: String = "",
    /** Unix milliseconds. */
    val time: Long = 0,
    val likedCount: Int = 0,
    /** Whether the listener signed in liked it. */
    val liked: Boolean = false,
    @SerialName("beReplied") val beReplied: List<RepliedComment> = emptyList(),
)

/** A page of comments: the hot ones on the first page, then the latest. */
@Serializable
data class CommentsPage(
    @SerialName("hotComments") val hot: List<Comment> = emptyList(),
    val comments: List<Comment> = emptyList(),
    val total: Int = 0,
    val more: Boolean = false,
)

/** A song at the top of a chart: its name and its artist. */
@Serializable
data class ChartLine(val first: String = "", val second: String = "")

/** A chart: a playlist with its top songs. */
data class Chart(val playlist: Playlist, val lines: List<ChartLine> = emptyList())

/** What a search found, of the one type it looked for, and how many in all. */
data class SearchResult(
    val songs: List<Track> = emptyList(),
    val albums: List<AlbumProfile> = emptyList(),
    val artists: List<ArtistProfile> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val users: List<User> = emptyList(),
    val podcasts: List<Podcast> = emptyList(),
    val total: Int = 0,
)

/** What a search looks for, as NetEase codes the type. */
enum class SearchType(val code: Int) {
    SONGS(1),
    ALBUMS(10),
    ARTISTS(100),
    PLAYLISTS(1000),
    USERS(1002),
    PODCASTS(1009),
}

/** The song a cover or remix is of, as NetEase names it. */
@Serializable
data class TrackOrigin(val songId: Long = 0)

/** A song in the shape older endpoints send, as search suggestions do. */
@Serializable
data class LegacyTrack(
    val id: Long = 0,
    val name: String = "",
    val artists: List<Artist> = emptyList(),
    val album: Album = Album(),
    /** Milliseconds. */
    val duration: Long = 0,
) {
    fun toTrack(): Track = Track(id = id, name = name, artists = artists, album = album, duration = duration)
}

/** A suggested album carries the one artist. */
@Serializable
data class SuggestedAlbum(
    val id: Long = 0,
    val name: String = "",
    @SerialName("picUrl") val picUrl: String = "",
    val artist: Artist = Artist(),
)

/** What a search may be after, as its query is typed. */
data class Suggestions(
    val songs: List<Track> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<AlbumProfile> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val order: List<String> = emptyList(),
)

/** A song the listener played, on one of their devices. */
data class RecentPlay(
    val track: Track,
    /** Unix milliseconds. */
    val atMs: Long = 0,
    /** The system NetEase names the device by: iphone, android, osx, pc, web… */
    val device: String = "",
)

/** A song of the cloud drive, and the drive's own file of it. */
data class CloudSong(
    val track: Track,
    /** The drive's ID of the file, which a song matched to one of NetEase's may not share. */
    val fileId: Long,
    val fileSize: Long = 0,
)

/** The listener's cloud drive: the songs they uploaded, and the space left. */
data class CloudDrive(
    val songs: List<CloudSong> = emptyList(),
    val usedBytes: Long = 0,
    val maxBytes: Long = 0,
)

/** A channel of episodes, which NetEase calls a radio. */
@Serializable
data class Podcast(
    val id: Long = 0,
    val name: String = "",
    @SerialName("picUrl") val picUrl: String = "",
    @SerialName("desc") val description: String = "",
    val category: String = "",
    val dj: User = User(),
    @SerialName("programCount") val programCount: Int = 0,
    @SerialName("subCount") val subCount: Long = 0,
    @SerialName("commentCount") val commentCount: Int = 0,
    @SerialName("shareCount") val shareCount: Int = 0,
    @SerialName("playCount") val playCount: Double = 0.0,
    /** The listener subscribed. */
    val subed: Boolean = false,
    @SerialName("rcmdtext") val rcmdText: String = "",
    @SerialName("lastProgramName") val lastProgram: String = "",
)

/** An episode of a podcast. */
@Serializable
data class Program(
    val id: Long = 0,
    val name: String = "",
    @SerialName("coverUrl") val coverUrl: String = "",
    /** Milliseconds. */
    val duration: Long = 0,
    /** Unix milliseconds. */
    @SerialName("createTime") val createTime: Long = 0,
    val description: String = "",
    @SerialName("mainSong") val mainSong: Track = Track(id = 0),
) {
    /** The episode as it plays: its audio's id, under the episode's name and host. */
    fun track(pod: Podcast): Track {
        val cover = coverUrl.ifEmpty { pod.picUrl }
        return Track(
            id = mainSong.id,
            name = name,
            artists = if (pod.dj.nickname.isNotEmpty()) listOf(Artist(name = pod.dj.nickname)) else emptyList(),
            album = Album(name = pod.name, picUrl = cover),
            duration = duration,
            programId = id,
            podcastId = pod.id,
            description = description,
        )
    }
}
