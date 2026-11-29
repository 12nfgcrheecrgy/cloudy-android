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
) {
    /** Whether the listener can play the whole track, as the desktop Playable. */
    val playable: Boolean
        get() {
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
