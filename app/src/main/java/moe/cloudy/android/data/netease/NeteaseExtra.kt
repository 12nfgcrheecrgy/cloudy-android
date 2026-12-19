package moe.cloudy.android.data.netease

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.Buffer
import okio.source

// ---- style daily ----

@Serializable
data class StyleTag(
    @SerialName("tagId") val id: Long = 0,
    @SerialName("tagName") val name: String = "",
    @SerialName("categoryId") val category: Long = 0,
)

@Serializable
data class StyleCategory(
    @SerialName("categoryId") val id: Long = 0,
    @SerialName("categoryName") val name: String = "",
    @SerialName("tagVOList") val tags: List<StyleTag> = emptyList(),
)

data class StyleSongs(val picked: StyleCategory = StyleCategory(), val songs: List<Track> = emptyList())

/** The styles the official client's 风格推荐 can pick songs in. */
suspend fun NeteaseClient.styleCategories(): List<StyleCategory> {
    val root = eapiPost("/api/homepage/daily/song/config/get", buildJsonObject {})
    root.requireOk("/api/homepage/daily/song/config/get")
    return root.jsonObject["data"]?.jsonObject?.get("categorys")?.jsonArray
        ?.map { json.decodeFromJsonElement(StyleCategory.serializer(), it) } ?: emptyList()
}

/** The day's songs in the styles the listener picked, with the tags kept for them. */
suspend fun NeteaseClient.dailyStyleSongs(): StyleSongs {
    val root = eapiPost("/api/homepage/category/daily/song/list", buildJsonObject {})
    root.requireOk("/api/homepage/category/daily/song/list")
    val data = root.jsonObject["data"]?.jsonObject
    val picked = data?.get("tags")?.let { json.decodeFromJsonElement(StyleCategory.serializer(), it) } ?: StyleCategory()
    val songs = data?.get("dailySongs")?.jsonArray?.map {
        json.decodeFromJsonElement(Track.serializer(), it)
    } ?: emptyList()
    return StyleSongs(picked, withDetailPrivileges(songs))
}

suspend fun NeteaseClient.saveStyleTags(category: Long, tags: List<Long>) {
    val b = buildJsonObject {
        put("tagIds", buildJsonArray { tags.forEach { add(JsonPrimitive(it)) } })
        put("categoryId", category)
    }
    val root = eapiPost("/api/homepage/daily/song/tag/save", buildJsonObject { put("tags", b.toString()) })
    root.requireOk("/api/homepage/daily/song/tag/save")
}

/** Public playlists of a category, best played first, for 风格漫游. */
suspend fun NeteaseClient.categoryPlaylists(category: String, limit: Int = 30): List<Playlist> {
    val root = get(
        "/api/playlist/list",
        mapOf("cat" to category, "order" to "hot", "limit" to limit.toString(), "offset" to "0", "total" to "true"),
    )
    return root.jsonObject["playlists"]?.jsonArray?.map {
        json.decodeFromJsonElement(Playlist.serializer(), it)
    } ?: emptyList()
}

/** The podcasts NetEase recommends. */
suspend fun NeteaseClient.recommendedPodcasts(): List<Podcast> {
    val root = get("/api/djradio/recommend/v1")
    return root.jsonObject["djRadios"]?.jsonArray?.map {
        json.decodeFromJsonElement(Podcast.serializer(), it)
    } ?: emptyList()
}

// ---- daily history ----

data class HistoryDays(val dates: List<String> = emptyList(), val note: String = "")

suspend fun NeteaseClient.historyDates(): HistoryDays {
    val root = postForm("/api/discovery/recommend/songs/history/recent", emptyMap())
    root.requireOk("/api/discovery/recommend/songs/history/recent", allowZero = true)
    val data = root.jsonObject["data"]?.jsonObject
    val dates = data?.get("dates")?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }?.sortedDescending() ?: emptyList()
    val note = if (dates.isEmpty()) {
        data?.get("noHistoryMessage")?.jsonPrimitive?.contentOrNull
            ?: data?.get("description")?.jsonPrimitive?.contentOrNull ?: ""
    } else {
        data?.get("description")?.jsonPrimitive?.contentOrNull ?: ""
    }
    return HistoryDays(dates, note)
}

suspend fun NeteaseClient.historySongs(date: String): List<Track> {
    val root = postForm("/api/discovery/recommend/songs/history/detail", mapOf("date" to date))
    root.requireOk("/api/discovery/recommend/songs/history/detail", allowZero = true)
    val songs = root.jsonObject["data"]?.jsonObject?.get("songs")?.jsonArray
        ?.map { json.decodeFromJsonElement(Track.serializer(), it) } ?: emptyList()
    return withDetailPrivileges(songs)
}

// ---- personal FM, heart mode, user pages ----

suspend fun NeteaseClient.personalFM(mode: String = "DEFAULT"): List<Track> {
    val root = eapiPost("/api/v1/radio/get", buildJsonObject {
        put("mode", mode)
        put("limit", 3)
    })
    root.requireOk("/api/v1/radio/get")
    val ids = root.jsonObject["data"]?.jsonArray?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.longOrNull } ?: emptyList()
    return if (ids.isEmpty()) emptyList() else songDetails(ids)
}

suspend fun NeteaseClient.fmTrash(id: Long) {
    val root = eapiPost("/api/radio/trash/add", buildJsonObject {
        put("songId", id.toString())
        put("alg", "RT")
        put("time", "25")
    })
    root.requireOk("/api/radio/trash/add")
}

/** 心动模式: songs like [song], from the mode's [start] song in playlist [pid]. */
suspend fun NeteaseClient.heartMode(song: Long, start: Long, pid: Long): List<Track> {
    val root = eapiPost("/api/playmode/intelligence/list", buildJsonObject {
        put("songId", song.toString())
        put("startMusicId", start.toString())
        put("playlistId", pid.toString())
        put("type", "fromPlayOne")
        put("count", 1)
    })
    root.requireOk("/api/playmode/intelligence/list")
    val songs = root.jsonObject["data"]?.jsonArray?.mapNotNull { element ->
        element.jsonObject["songInfo"]?.let { runCatching { json.decodeFromJsonElement(Track.serializer(), it) }.getOrNull() }
    } ?: emptyList()
    return withDetailPrivileges(songs)
}

@Serializable
data class UserDetail(
    @SerialName("userId") val userId: Long = 0,
    val nickname: String = "",
    @SerialName("avatarUrl") val avatarUrl: String = "",
    val signature: String = "",
    val backgroundUrl: String = "",
    val followeds: Int = 0,
    val follows: Int = 0,
    val playlistCount: Int = 0,
    val listenSongs: Int = 0,
)

suspend fun NeteaseClient.userDetail(id: Long): UserDetail {
    val root = get("/api/v1/user/detail/$id")
    val profile = root.jsonObject["profile"]
        ?: throw NeteaseException("netease: no user $id")
    return json.decodeFromJsonElement(UserDetail.serializer(), profile)
}

suspend fun NeteaseClient.artistAlbums(id: Long, limit: Int = 50, offset: Int = 0): Pair<List<AlbumProfile>, Boolean> {
    val root = get("/api/artist/albums/$id", mapOf("limit" to limit.toString(), "offset" to offset.toString()))
    val albums = root.jsonObject["hotAlbums"]?.jsonArray
        ?.map { json.decodeFromJsonElement(AlbumProfile.serializer(), it) } ?: emptyList()
    return albums to (root.jsonObject["more"]?.jsonPrimitive?.booleanOrNull ?: false)
}

// ---- listening totals, ranking, weekly footprint ----

data class ListenTotal(val songs: Int = 0, val days: Int = 0)

data class Ranked(val track: Track, val plays: Int = 0, val score: Int = 0)

suspend fun NeteaseClient.listened(uid: Long): ListenTotal {
    val root = get("/api/v1/user/detail/$uid")
    fun n(k: String): Int = root.jsonObject[k]?.jsonPrimitive?.intOrNull ?: 0
    return ListenTotal(songs = n("listenSongs"), days = n("createDays"))
}

suspend fun NeteaseClient.allRanking(uid: Long): List<Ranked> {
    val root = postForm("/api/v1/play/record", mapOf("uid" to uid.toString(), "type" to "0"))
    root.requireOk("/api/v1/play/record", allowZero = true)
    val rows = root.jsonObject["allData"]?.jsonArray ?: return emptyList()
    val tracks = rows.mapNotNull {
        it.jsonObject["song"]?.let { s -> runCatching { json.decodeFromJsonElement(Track.serializer(), s) }.getOrNull() }
    }
    val detailed = withDetailPrivileges(tracks).associateBy { it.id }
    return rows.mapNotNull { row ->
        val o = row.jsonObject
        val track = o["song"]?.let { runCatching { json.decodeFromJsonElement(Track.serializer(), it) }.getOrNull() } ?: return@mapNotNull null
        Ranked(
            track = detailed[track.id] ?: track,
            plays = o["playCount"]?.jsonPrimitive?.intOrNull ?: 0,
            score = o["score"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }
}

private val beijing: ZoneId = ZoneId.of("Asia/Shanghai")

/** Sunday's midnight in Beijing of the week millis is in, the desktop's weekStartOf. */
fun weekStartOf(millis: Long): Long {
    val date = Instant.ofEpochMilli(millis).atZone(beijing).toLocalDate()
    val sunday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    return sunday.atStartOfDay(beijing).toInstant().toEpochMilli()
}

/** NetEase 听歌足迹 minutes for each day, Sunday first, of the week from start. */
suspend fun NeteaseClient.weekMinutes(startMs: Long, current: Boolean): Pair<IntArray, Boolean> {
    val start = Instant.ofEpochMilli(startMs).atZone(beijing).toLocalDate()
    val path = if (current) "/api/content/activity/listen/data/realtime/report" else "/api/content/activity/listen/data/report"
    val data = buildJsonObject {
        put("type", "week")
        if (!current) put("endTime", start.plusDays(6).atStartOfDay(beijing).toInstant().toEpochMilli())
    }
    val root = eapiPost(path, data)
    root.requireOk(path)
    val d = root.jsonObject["data"]?.jsonObject ?: return IntArray(7) to false
    val startTime = d["startTime"]?.jsonPrimitive?.longOrNull ?: 0
    if (startTime != startMs) return IntArray(7) to false
    val block = d["listenTimeDistributionBlock"]?.jsonObject ?: return IntArray(7) to false
    val days = block["durationDetails"]?.jsonArray ?: return IntArray(7) to false
    val out = IntArray(7)
    for (e in days) {
        val p = e.jsonObject["period"]?.jsonPrimitive?.contentOrNull ?: continue
        val date = runCatching { LocalDate.parse(p) }.getOrNull() ?: continue
        val i = java.time.temporal.ChronoUnit.DAYS.between(start, date).toInt()
        if (i in 0..6) out[i] = e.jsonObject["duration"]?.jsonPrimitive?.intOrNull ?: 0
    }
    return out to true
}

// ---- subscriptions, playlist edits ----

suspend fun NeteaseClient.subscribePodcast(id: Long, subscribe: Boolean) {
    val path = if (subscribe) "/api/djradio/sub" else "/api/djradio/unsub"
    val root = eapiPost(path, buildJsonObject { put("id", id.toString()) })
    root.requireOk(path)
}

suspend fun NeteaseClient.subscribedPodcasts(): List<Podcast> {
    val out = mutableListOf<Podcast>()
    var offset = 0
    while (true) {
        val root = get("/api/djradio/get/subed", mapOf("limit" to "100", "offset" to offset.toString(), "total" to "true"))
        val page = root.jsonObject["djRadios"]?.jsonArray?.map {
            json.decodeFromJsonElement(Podcast.serializer(), it)
        } ?: emptyList()
        out += page
        if (root.jsonObject["hasMore"]?.jsonPrimitive?.booleanOrNull != true || page.isEmpty()) break
        offset += 100
    }
    return out
}

/** 我的专辑: the albums the listener saved, those saved last first. */
suspend fun NeteaseClient.subscribedAlbums(): List<AlbumProfile> {
    val out = mutableListOf<AlbumProfile>()
    var offset = 0
    while (true) {
        val root = get("/api/album/sublist", mapOf("limit" to "100", "offset" to offset.toString(), "total" to "true"))
        val page = root.jsonObject["data"]?.jsonArray?.map {
            json.decodeFromJsonElement(AlbumProfile.serializer(), it)
        } ?: emptyList()
        out += page
        if (root.jsonObject["hasMore"]?.jsonPrimitive?.booleanOrNull != true || page.isEmpty()) break
        offset += 100
    }
    return out
}

suspend fun NeteaseClient.subscribeAlbum(id: Long, subscribe: Boolean) {
    val path = if (subscribe) "/api/album/sub" else "/api/album/unsub"
    val root = postForm(path, mapOf("id" to id.toString()))
    root.requireOk(path, allowZero = true)
}

suspend fun NeteaseClient.subscribePlaylist(id: Long, subscribe: Boolean) {
    val path = if (subscribe) "/api/playlist/subscribe" else "/api/playlist/unsubscribe"
    val root = eapiPost(path, buildJsonObject { put("id", id.toString()) })
    root.requireOk(path)
}

suspend fun NeteaseClient.followArtist(id: Long, follow: Boolean) {
    val path = if (follow) "/api/artist/sub" else "/api/artist/unsub"
    val root = postForm(path, mapOf("artistId" to id.toString(), "artistIds" to "[$id]"))
    root.requireOk(path, allowZero = true)
}

suspend fun NeteaseClient.createPlaylist(name: String): Playlist {
    val root = eapiPost("/api/playlist/create", buildJsonObject {
        put("name", name)
        put("privacy", "0")
        put("type", "NORMAL")
    })
    root.requireOk("/api/playlist/create")
    val pl = root.jsonObject["playlist"]?.let { runCatching { json.decodeFromJsonElement(Playlist.serializer(), it) }.getOrNull() }
    val id = pl?.id ?: root.jsonObject["id"]?.jsonPrimitive?.longOrNull ?: 0
    return (pl ?: Playlist(id = id)).copy(id = id, name = (pl?.name ?: name))
}

suspend fun NeteaseClient.renamePlaylist(id: Long, name: String) {
    val root = eapiPost("/api/playlist/update/name", buildJsonObject {
        put("id", id.toString())
        put("name", name)
    })
    root.requireOk("/api/playlist/update/name")
}

suspend fun NeteaseClient.deletePlaylist(id: Long) {
    val root = eapiPost("/api/playlist/remove", buildJsonObject { put("ids", "[$id]") })
    root.requireOk("/api/playlist/remove")
}

private suspend fun NeteaseClient.playlistTrackIds(pid: Long): List<Long> {
    val root = get("/api/v6/playlist/detail", mapOf("id" to pid.toString(), "n" to "0", "t" to System.currentTimeMillis().toString()))
    val p = root.jsonObject["playlist"]?.let { json.decodeFromJsonElement(Playlist.serializer(), it) } ?: throw NeteaseException("netease: no playlist")
    if (p.trackIds.size < p.trackCount) {
        throw NeteaseException("netease: playlist $pid came with ${p.trackIds.size} of ${p.trackCount} songs")
    }
    return p.trackIds.map { it.id }
}

/** Moves songs to before [before]; 0 = end, -1 = top. Saves a whole new order. */
suspend fun NeteaseClient.movePlaylistSongs(pid: Long, moving: List<Long>, before: Long): List<Long> {
    val had = playlistTrackIds(pid)
    val want = moveIds(had, moving, before) ?: throw NeteaseException("netease: the playlist changed meanwhile")
    if (want == had) return had
    val root = eapiPost("/api/playlist/manipulate/tracks", buildJsonObject {
        put("op", "update")
        put("pid", pid.toString())
        put("trackIds", want.joinToString(",", "[", "]"))
    })
    root.requireOk("/api/playlist/manipulate/tracks")
    return runCatching { playlistTrackIds(pid) }.getOrDefault(want)
}

/** Moves ids as the desktop MoveIDs does; null when before is not in the list. */
fun moveIds(ids: List<Long>, moving: List<Long>, before: Long): List<Long>? {
    val inList = ids.toSet()
    val move = moving.filter { it in inList }.distinct().toSet()
    val rest = ids.filter { it !in move }
    val at = when (before) {
        0L -> rest.size
        -1L -> 0
        else -> rest.indexOf(before).takeIf { it >= 0 } ?: return null
    }
    return rest.take(at) + moving.filter { it in inList }.distinct() + rest.drop(at)
}

// ---- song tags (genres and moods, for 智能音效/情绪调音) ----

suspend fun NeteaseClient.songTags(id: Long): Pair<List<String>, List<String>> {
    val root = eapiPost("/api/song/play/about/block/page", buildJsonObject { put("songId", id.toString()) })
    root.requireOk("/api/song/play/about/block/page")
    val genres = mutableListOf<String>()
    val moods = mutableListOf<String>()
    val blocks = root.jsonObject["data"]?.jsonObject?.get("blocks")?.jsonArray ?: return genres to moods
    for (b in blocks) {
        val bo = b.jsonObject
        if (bo["code"]?.jsonPrimitive?.contentOrNull != "SONG_PLAY_ABOUT_SONG_BASIC") continue
        for (c in bo["creatives"]?.jsonArray ?: JsonArray(emptyList())) {
            val co = c.jsonObject
            val kind = co["creativeType"]?.jsonPrimitive?.contentOrNull
            for (r in co["resources"]?.jsonArray ?: JsonArray(emptyList())) {
                val title = r.jsonObject["uiElement"]?.jsonObject?.get("mainTitle")?.jsonObject
                    ?.get("title")?.jsonPrimitive?.contentOrNull ?: continue
                when (kind) {
                    "songTag" -> genres += title
                    "songBizTag" -> moods += title
                }
            }
        }
    }
    return genres to moods
}

/** Where NetEase marks the chorus of song id, in milliseconds. */
suspend fun NeteaseClient.chorusOf(id: Long): Pair<Long, Long>? {
    val root = postForm("/api/song/chorus", mapOf("ids" to "[$id]"))
    val chorus = root.jsonObject["chorus"]?.jsonArray ?: return null
    for (e in chorus) {
        val o = e.jsonObject
        if ((o["id"]?.jsonPrimitive?.longOrNull ?: 0) != id) continue
        val start = o["startTime"]?.jsonPrimitive?.longOrNull ?: 0
        val end = o["endTime"]?.jsonPrimitive?.longOrNull ?: 0
        if (end > start && start >= 0) return start to end
    }
    return null
}

/** Deletes one of the listener's own comments from a thread. */
suspend fun NeteaseClient.deleteComment(thread: String, commentId: Long) {
    val root = eapiPost("/api/resource/comments/delete", buildJsonObject {
        put("threadId", thread)
        put("commentId", commentId.toString())
    })
    root.requireOk("/api/resource/comments/delete")
}

/** 歌曲百科: facts, credits and related songs of one track. */
data class WikiSnapshot(
    val intro: String = "",
    val facts: List<Pair<String, List<String>>> = emptyList(),
    val credits: List<Pair<String, List<String>>> = emptyList(),
    val awards: List<Pair<String, String>> = emptyList(),
    val artists: List<Triple<Long, String, String>> = emptyList(),
    val versions: List<Pair<Long, String>> = emptyList(),
    val similar: List<Pair<Long, String>> = emptyList(),
    val playlists: List<Pair<Long, String>> = emptyList(),
)

suspend fun NeteaseClient.songWiki(id: Long): WikiSnapshot {
    var intro = ""
    val facts = mutableListOf<Pair<String, List<String>>>()
    val credits = mutableListOf<Pair<String, List<String>>>()
    val awards = mutableListOf<Pair<String, String>>()
    val artists = mutableListOf<Triple<Long, String, String>>()
    val versions = mutableListOf<Pair<Long, String>>()
    val similar = mutableListOf<Pair<Long, String>>()
    val playlists = mutableListOf<Pair<Long, String>>()

    runCatching {
        val ext = buildJsonObject {
            put("states", buildJsonObject {
                put("playingResource", buildJsonObject {
                    put("current", id)
                    put("scene", "songWiki")
                })
            })
        }
        val info = eapiPost("/api/link/page/parent/relation/construct/info", buildJsonObject {
            put("extJson", ext.toString())
            put("positionCode", "songWikiMainPosition")
        })
        val blocks = info.jsonObject["data"]?.jsonObject?.get("blocks")?.jsonArray ?: JsonArray(emptyList())
        for (b in blocks) {
            val bo = b.jsonObject
            val code = bo["bizCode"]?.jsonPrimitive?.contentOrNull
            val rn = bo["rnData"] as? JsonObject
            when (code) {
                "songDetailNewSongWiki" -> {
                    val detail = rn ?: continue
                    val detailBlocks = detail["blocks"]?.jsonArray ?: JsonArray(emptyList())
                    for (db in detailBlocks) {
                        val dbo = db.jsonObject
                        val blockCode = dbo["blockCode"]?.jsonPrimitive?.contentOrNull
                        val blockInfo = dbo["blockInfo"]?.jsonObject ?: continue
                        val elements = blockInfo["wikiSubElementVos"]?.jsonArray ?: JsonArray(emptyList())
                        when (blockCode) {
                            "wikiSubBlockSongInfoVo" -> {
                                intro = blockInfo["desc"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                for (e in elements) {
                                    val eo = e.jsonObject
                                    val role = eo["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                                    val people = eo["wikiSubMetaVos"]?.jsonArray?.mapNotNull {
                                        it.jsonObject["text"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { t -> t.isNotEmpty() }
                                    }.orEmpty()
                                    if (role.isNotEmpty() && people.isNotEmpty()) credits += role to people
                                }
                            }
                            "wikiSubBlockBaseInfoVo" -> {
                                for (e in elements) {
                                    val eo = e.jsonObject
                                    val label = eo["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                                    val values = eo["wikiSubMetaVos"]?.jsonArray?.mapNotNull {
                                        it.jsonObject["text"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { t -> t.isNotEmpty() }
                                    }.orEmpty().ifEmpty {
                                        listOfNotNull(eo["content"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() })
                                    }
                                    if (label.isNotEmpty() && values.isNotEmpty()) facts += label to values
                                }
                            }
                            "wikiSubBlockAwardRecordVo" -> {
                                for (e in elements) {
                                    val eo = e.jsonObject
                                    val title = eo["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                                    if (title.isNotEmpty()) awards += title to (eo["subTitle"]?.jsonPrimitive?.contentOrNull.orEmpty())
                                }
                            }
                        }
                    }
                }
                "songWikiArtistInfo" -> {
                    val arr = rn?.get("artists")?.jsonArray ?: JsonArray(emptyList())
                    for (a in arr) {
                        val ao = a.jsonObject
                        val artistId = ao["artistId"]?.jsonPrimitive?.longOrNull ?: 0
                        val name = ao["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (artistId > 0 && name.isNotEmpty()) {
                            artists += Triple(artistId, name, ao["artistCoverUrl"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        }
                    }
                }
                "songWikiMoreVersions" -> {
                    rn?.get("moreVersionSongs")?.jsonArray?.forEach { s ->
                        val so = s.jsonObject
                        val sid = so["id"]?.jsonPrimitive?.longOrNull ?: 0
                        val name = so["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (sid > 0 && name.isNotEmpty()) versions += sid to name
                    }
                }
                "songWikiSimPlaylist" -> {
                    rn?.get("simPlaylist")?.jsonArray?.forEach { p ->
                        val po = p.jsonObject
                        val pid = po["playlistId"]?.jsonPrimitive?.longOrNull ?: 0
                        val name = po["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (pid > 0 && name.isNotEmpty()) playlists += pid to name
                    }
                }
                "songWikiSimSongs" -> {
                    rn?.get("simSongs")?.jsonArray?.forEach { s ->
                        val so = s.jsonObject
                        val sid = so["id"]?.jsonPrimitive?.longOrNull ?: 0
                        val name = so["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (sid > 0 && name.isNotEmpty()) similar += sid to name
                    }
                }
            }
        }
    }
    runCatching {
        val basic = eapiPost("/api/song/play/about/block/page", buildJsonObject { put("songId", id.toString()) })
        val blocks = basic.jsonObject["data"]?.jsonObject?.get("blocks")?.jsonArray ?: JsonArray(emptyList())
        for (b in blocks) {
            val bo = b.jsonObject
            if (bo["code"]?.jsonPrimitive?.contentOrNull != "SONG_PLAY_ABOUT_SONG_BASIC") continue
            for (c in bo["creatives"]?.jsonArray ?: JsonArray(emptyList())) {
                val co = c.jsonObject
                val kind = co["creativeType"]?.jsonPrimitive?.contentOrNull
                if (kind == "songComment") {
                    val r = co["resources"]?.jsonArray?.firstOrNull()?.jsonObject
                    val text = r?.get("uiElement")?.jsonObject?.get("descriptions")?.jsonArray?.joinToString("\n") {
                        it.jsonObject["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    }.orEmpty()
                    if (text.isNotBlank()) facts += "乐评" to listOf(text)
                }
            }
        }
    }
    return WikiSnapshot(
        intro = intro,
        facts = facts,
        credits = credits,
        awards = awards,
        artists = artists,
        versions = versions,
        similar = similar,
        playlists = playlists,
    )
}

// ---- private messages (text and shared resources) ----

@Serializable
data class MessageUser(
    @SerialName("userId") val userId: Long = 0,
    val nickname: String = "",
    @SerialName("avatarUrl") val avatarUrl: String = "",
)

data class PrivateConversation(
    val user: MessageUser,
    val summary: String,
    val atMs: Long,
    val unread: Int = 0,
)

data class PrivateHistoryPage(
    val items: List<PrivateMessage>,
    val more: Boolean,
    /** Earliest message time in this page, for the next page. */
    val before: Long,
)

data class PrivateMessage(
    val id: Long,
    val from: MessageUser,
    val to: MessageUser,
    val atMs: Long,
    val preview: String,
    val raw: JsonElement? = null,
)

suspend fun NeteaseClient.privateConversations(self: Long, offset: Int = 0): Pair<List<PrivateConversation>, Boolean> {
    val root = weapiPost("/api/msg/private/users", buildJsonObject {
        put("offset", offset)
        put("limit", 30)
        put("total", "true")
    })
    root.requireOk("/api/msg/private/users")
    val msgs = root.jsonObject["msgs"]?.jsonArray?.mapNotNull { e ->
        val o = e.jsonObject
        val from = o["fromUser"]?.let { runCatching { json.decodeFromJsonElement(MessageUser.serializer(), it) }.getOrNull() }
        val to = o["toUser"]?.let { runCatching { json.decodeFromJsonElement(MessageUser.serializer(), it) }.getOrNull() }
        val me = self
        val user = if (from != null && from.userId != me) from else to ?: return@mapNotNull null
        if (user.userId <= 0 || user.userId == me) return@mapNotNull null
        PrivateConversation(
            user = user,
            summary = messagePreview(o["lastMsg"]),
            atMs = o["lastMsgTime"]?.jsonPrimitive?.longOrNull ?: 0,
            unread = o["newMsgCount"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    } ?: emptyList()
    return msgs to (root.jsonObject["more"]?.jsonPrimitive?.booleanOrNull ?: false)
}

suspend fun NeteaseClient.privateHistory(user: Long, before: Long): PrivateHistoryPage {
    val root = weapiPost("/api/msg/private/history", buildJsonObject {
        put("userId", user)
        put("time", before)
        put("limit", 30)
        put("total", "true")
    })
    root.requireOk("/api/msg/private/history")
    val items = root.jsonObject["msgs"]?.jsonArray?.map { e ->
        val o = e.jsonObject
        val from = o["fromUser"]?.let { runCatching { json.decodeFromJsonElement(MessageUser.serializer(), it) }.getOrNull() } ?: MessageUser()
        val to = o["toUser"]?.let { runCatching { json.decodeFromJsonElement(MessageUser.serializer(), it) }.getOrNull() } ?: MessageUser()
        PrivateMessage(
            id = o["id"]?.jsonPrimitive?.longOrNull ?: 0,
            from = from,
            to = to,
            atMs = o["time"]?.jsonPrimitive?.longOrNull ?: 0,
            preview = messagePreview(o["msg"]),
            raw = o["msg"],
        )
    } ?: emptyList()
    val beforeMs = items.map { it.atMs }.filter { it > 0 }.minOrNull() ?: 0
    return PrivateHistoryPage(
        items = items,
        more = (root.jsonObject["more"]?.jsonPrimitive?.booleanOrNull ?: false) && (before == 0L || beforeMs < before),
        before = beforeMs,
    )
}

suspend fun NeteaseClient.sendPrivateMessage(user: Long, text: String) {
    if (user <= 0 || text.trim().isEmpty()) throw NeteaseException("私信内容或收件人无效")
    val root = eapiPost("/api/msg/private/send", buildJsonObject {
        put("type", "text")
        put("msg", text)
        put("userIds", "[$user]")
    })
    root.requireOk("/api/msg/private/send")
}

suspend fun NeteaseClient.readPrivateMessage(user: Long) {
    val root = eapiPost("/api/communication/msg/unread/count/clean", buildJsonObject { put("userId", user) })
    root.requireOk("/api/communication/msg/unread/count/clean")
}

private fun messagePreview(element: JsonElement?): String {
    if (element == null || element is JsonNull) return "暂不支持的消息类型"
    if (element is JsonPrimitive) {
        val text = element.contentOrNull ?: return "暂不支持的消息类型"
        val parsed = runCatching { Json.parseToJsonElement(text) }.getOrNull()
        if (parsed is JsonObject) return messagePreview(parsed)
        return text
    }
    if (element is JsonObject) {
        val text = element["msg"]?.let { messagePreview(it) }?.takeIf { it.isNotEmpty() && it != "暂不支持的消息类型" }
        element["song"]?.let { media ->
            val name = media.jsonObject["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            return (if (text != null) "$text\n" else "") + "[分享歌曲]" + if (name.isNotEmpty()) " $name" else ""
        }
        element["playlist"]?.let { media ->
            val name = media.jsonObject["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            return (if (text != null) "$text\n" else "") + "[分享歌单]" + if (name.isNotEmpty()) " $name" else ""
        }
        element["album"]?.let { media ->
            val name = media.jsonObject["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            return (if (text != null) "$text\n" else "") + "[分享专辑]" + if (name.isNotEmpty()) " $name" else ""
        }
        if (element["type"]?.jsonPrimitive?.contentOrNull == "1" || element["body"] != null) return "[表情]"
        if (text != null) return text
    }
    return "暂不支持的消息类型"
}

// ---- together listening ----

@Serializable(with = FlexLongSerializer::class)
data class TogetherId(val value: Long = 0)

object FlexLongSerializer : KSerializer<TogetherId> {
    override val descriptor = PrimitiveSerialDescriptor("TogetherId", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): TogetherId {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return TogetherId()
        val text = element.jsonPrimitive.contentOrNull?.trim() ?: return TogetherId()
        return TogetherId(text.toLongOrNull() ?: 0)
    }

    override fun serialize(encoder: Encoder, value: TogetherId) = encoder.encodeString(value.value.toString())
}

@Serializable
data class TogetherUser(
    @SerialName("userId") val userId: TogetherId = TogetherId(),
    val nickname: String = "",
    @SerialName("avatarUrl") val avatarUrl: String = "",
)

@Serializable
data class TogetherRoom(
    val roomId: String = "",
    val creatorId: TogetherId = TogetherId(),
    @SerialName("roomUsers") val users: List<TogetherUser> = emptyList(),
)

@Serializable
data class TogetherState(
    val inRoom: Boolean = false,
    val roomInfo: TogetherRoom = TogetherRoom(),
    val status: String = "",
)

@Serializable
data class TogetherJoinable(
    val joinable: Boolean = false,
    val type: String = "",
    val status: String = "",
    @SerialName("copywriting") val text: String = "",
)

data class TogetherSnapshot(
    /** The last command's song and play state, null before anyone acted. */
    val targetSongId: Long = 0,
    val formerSongId: Long = 0,
    val commandType: String = "",
    val playStatus: String = "",
    val progressMs: Long = 0,
    val serverSeq: Long = 0,
    val userId: Long = 0,
    val displayIds: List<Long> = emptyList(),
    val randomIds: List<Long> = emptyList(),
    val mode: String = "",
    val versions: Map<Long, Long> = emptyMap(),
)

class TogetherException(message: String, val code: Int = 0) : Exception(message)

private suspend fun NeteaseClient.togetherCall(path: String, data: JsonObject): JsonElement? {
    val root = eapiPost(path, data)
    val code = root.jsonObject["code"]?.jsonPrimitive?.intOrNull ?: 0
    val d = root.jsonObject["data"]
    val failed = d?.asObjectOrNull()?.get("success")?.jsonPrimitive?.booleanOrNull
    if (code != 200 || failed == false) {
        val msg = root.jsonObject["message"]?.jsonPrimitive?.contentOrNull
            ?: root.jsonObject["msg"]?.jsonPrimitive?.contentOrNull
            ?: d?.asObjectOrNull()?.get("failedMessage")?.jsonPrimitive?.contentOrNull
            ?: ""
        throw TogetherException("netease: $path: code $code $msg", code)
    }
    if (d == null || d is JsonNull) return null
    return d
}

private fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject

suspend fun NeteaseClient.togetherStatus(): TogetherState {
    val d = togetherCall("/api/listen/together/status/get", buildJsonObject {})
    return if (d == null) TogetherState() else runCatching { json.decodeFromJsonElement(TogetherState.serializer(), d) }.getOrDefault(TogetherState())
}

suspend fun NeteaseClient.togetherCheck(roomId: String): TogetherJoinable {
    val d = togetherCall("/api/listen/together/room/check", buildJsonObject { put("roomId", roomId) })
    return if (d == null) TogetherJoinable() else runCatching {
        json.decodeFromJsonElement(TogetherJoinable.serializer(), d)
    }.getOrDefault(TogetherJoinable())
}

suspend fun NeteaseClient.togetherCreate(): TogetherRoom {
    val d = togetherCall("/api/listen/together/room/create", buildJsonObject { put("refer", "songplay_more") })
    val room = d?.asObjectOrNull()?.get("roomInfo")?.let {
        runCatching { json.decodeFromJsonElement(TogetherRoom.serializer(), it) }.getOrNull()
    } ?: throw TogetherException("netease: room create: no room")
    if (room.roomId.isEmpty()) throw TogetherException("netease: room create: no room")
    return room
}

suspend fun NeteaseClient.togetherAccept(roomId: String, inviter: Long): TogetherRoom {
    val d = togetherCall("/api/listen/together/play/invitation/accept", buildJsonObject {
        put("refer", "inbox_invite")
        put("roomId", roomId)
        put("inviterId", inviter.toString())
    })
    return d?.asObjectOrNull()?.get("roomInfo")?.let {
        runCatching { json.decodeFromJsonElement(TogetherRoom.serializer(), it) }.getOrNull()
    } ?: TogetherRoom(roomId = roomId)
}

suspend fun NeteaseClient.togetherSync(roomId: String): TogetherSnapshot {
    val d = togetherCall("/api/listen/together/sync/playlist/get", buildJsonObject { put("roomId", roomId) })?.asObjectOrNull()
        ?: return TogetherSnapshot()
    val cmd = d["playCommand"]?.asObjectOrNull()
    val list = d["playlist"]?.asObjectOrNull()
    fun idOf(o: JsonObject?, key: String): Long {
        val v = o?.get(key) ?: return 0
        return v.jsonPrimitive.contentOrNull?.toLongOrNull() ?: v.jsonPrimitive.longOrNull ?: 0
    }
    fun idsOf(v: JsonElement?): List<Long> {
        if (v == null) return emptyList()
        val arr = v.asObjectOrNull()?.get("result")?.jsonArray ?: v.jsonArray
        return arr.mapNotNull { it.jsonPrimitive.contentOrNull?.toLongOrNull() ?: it.jsonPrimitive.longOrNull }
    }
    val versions = mutableMapOf<Long, Long>()
    list?.get("version")?.jsonArray?.forEach { v ->
        val o = v.jsonObject
        versions[idOf(o, "userId")] = idOf(o, "version")
    }
    return TogetherSnapshot(
        targetSongId = idOf(cmd, "targetSongId"),
        formerSongId = idOf(cmd, "formerSongId"),
        commandType = cmd?.get("commandType")?.jsonPrimitive?.contentOrNull ?: "",
        playStatus = cmd?.get("playStatus")?.jsonPrimitive?.contentOrNull ?: "",
        progressMs = idOf(cmd, "progress"),
        serverSeq = idOf(cmd, "serverSeq"),
        userId = idOf(cmd, "userId"),
        displayIds = idsOf(list?.get("displayList")),
        randomIds = idsOf(list?.get("randomList")),
        mode = list?.get("playMode")?.jsonPrimitive?.contentOrNull ?: "",
        versions = versions,
    )
}

suspend fun NeteaseClient.togetherHeartbeat(roomId: String, songId: Long, playing: Boolean, progressMs: Long): Pair<Long, Long> {
    val d = togetherCall("/api/listen/together/heartbeat", buildJsonObject {
        put("roomId", roomId)
        put("songId", songId.toString())
        put("playStatus", if (playing) "PLAY" else "PAUSE")
        put("progress", progressMs.toString())
    })?.asObjectOrNull() ?: return 0L to 0L
    val span = d["timeSpan"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        ?: d["timeSpan"]?.jsonPrimitive?.longOrNull?.toDouble() ?: 0.0
    val time = d["time"]?.jsonPrimitive?.longOrNull ?: 0L
    return (span * 1000).toLong() to time
}

suspend fun NeteaseClient.togetherSend(
    roomId: String,
    type: String,
    former: Long,
    song: Long,
    playing: Boolean,
    progressMs: Long,
    seq: Long,
) {
    val info = buildJsonObject {
        put("commandType", type)
        put("progress", progressMs)
        put("playStatus", if (playing) "PLAY" else "PAUSE")
        put("formerSongId", if (former > 0) former.toString() else "-1")
        put("targetSongId", song.toString())
        put("clientSeq", seq)
    }
    togetherCall("/api/listen/together/play/command/report", buildJsonObject {
        put("roomId", roomId)
        put("commandInfo", info.toString())
    })
}

suspend fun NeteaseClient.togetherReplace(
    roomId: String,
    display: List<Long>,
    random: List<Long>,
    mode: String,
    versions: Map<Long, Long>,
) {
    val param = buildJsonObject {
        put("commandType", "REPLACE")
        put("version", buildJsonArray {
            versions.forEach { (uid, version) ->
                add(buildJsonObject { put("userId", uid); put("version", version) })
            }
        })
        put("anchorSongId", "")
        put("anchorPosition", -1)
        put("playMode", mode)
        put("displayList", buildJsonArray { display.forEach { add(JsonPrimitive(it)) } })
        put("randomList", buildJsonArray { (random.ifEmpty { display }).forEach { add(JsonPrimitive(it)) } })
    }
    togetherCall("/api/listen/together/sync/list/command/report", buildJsonObject {
        put("roomId", roomId)
        put("playlistParam", param.toString())
    })
}

suspend fun NeteaseClient.togetherEnd(roomId: String) {
    runCatching { togetherCall("/api/listen/together/end/v2", buildJsonObject { put("roomId", roomId) }) }
}

suspend fun NeteaseClient.togetherInvite(roomId: String, user: Long) {
    val d = togetherCall("/api/listen/together/invite/message/send", buildJsonObject {
        put("roomId", roomId)
        put("acceptorId", user.toString())
    })?.asObjectOrNull()
    if (d?.get("result")?.jsonPrimitive?.booleanOrNull == false) {
        throw TogetherException("netease: listen together invite: not sent")
    }
}

fun togetherLink(roomId: String, inviter: Long, song: Long = 0): String {
    val base = "https://st.music.163.com/listen-together/share/?roomId=$roomId&inviterId=$inviter"
    return if (song > 0) "$base&songId=$song" else base
}

/** Finds the room and inviter in a shared together link, as the desktop parses it. */
fun parseTogetherLink(text: String): Pair<String, Long>? {
    val start = text.indexOf("http")
    if (start < 0) return null
    var raw = text.substring(start)
    val end = raw.indexOfFirst { it == ' ' || it == '\t' || it == '\r' || it == '\n' || it == '"' || it == '\'' || it == '<' || it == '>' }
    if (end >= 0) raw = raw.substring(0, end)
    val uri = runCatching { android.net.Uri.parse(raw) }.getOrNull() ?: return null
    if (!uri.host.equals("st.music.163.com", ignoreCase = true)) return null
    if (uri.path.orEmpty().contains("/multishare")) return null
    val room = uri.getQueryParameter("roomId").orEmpty()
    val inviter = uri.getQueryParameter("inviterId")?.toLongOrNull() ?: 0
    if (room.isEmpty() || inviter <= 0) return null
    return room to inviter
}

// ---- helpers ----

private fun JsonElement.requireOk(path: String, allowZero: Boolean = false) {
    val o = this as? JsonObject ?: return
    val code = o["code"]?.jsonPrimitive?.intOrNull ?: 200
    if (code == 200 || (allowZero && code == 0)) return
    val msg = o["message"]?.jsonPrimitive?.contentOrNull ?: o["msg"]?.jsonPrimitive?.contentOrNull ?: ""
    throw NeteaseException("netease: $path: code $code $msg", code, msg = msg)
}

// ---- cloud drive upload ----

private const val CLOUD_BUCKET = "jd-musicrep-privatecloud-audio-public"
private const val CLOUD_BITRATE = "999000"
private val cloudHttp: OkHttpClient by lazy { OkHttpClient() }

private class ProgressFileBody(private val file: File, private val progress: (Long, Long) -> Unit) : RequestBody() {
    override fun contentType() = "audio/mpeg".toMediaType()
    override fun contentLength(): Long = file.length()
    override fun writeTo(sink: BufferedSink) {
        val total = file.length()
        val source = file.source()
        val buf = Buffer()
        var sent = 0L
        while (true) {
            val n = source.read(buf, 64 * 1024)
            if (n < 0) break
            sink.write(buf, n)
            sent += n
            progress(sent, total)
        }
        source.close()
    }
}

private fun md5Hex(file: File): String {
    val md = MessageDigest.getInstance("MD5")
    file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

private fun cloudUploadName(file: File): String {
    val base = file.nameWithoutExtension
    val name = base.filterNot { it.isWhitespace() }.replace(".", "_")
    return name.ifEmpty { "song" }
}

private fun nosKey(key: String): String {
    val parts = key.split("/")
    fun esc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    return if (parts.size < 2) esc(parts[0]) else esc(parts[0]) + "%2F" + parts.drop(1).joinToString("/") { esc(it) }
}

/**
 * Uploads a file to the listener's cloud drive as NetEase's own clients do:
 * check by MD5, ask an NOS token, send the file, describe the song and
 * publish it. Returns the cloud song's id.
 */
suspend fun NeteaseClient.cloudUpload(
    file: File,
    title: String,
    artist: String,
    album: String,
    onProgress: (Float) -> Unit = {},
): Long {
    if (!file.exists() || file.length() == 0L) throw NeteaseException("文件是空的")
    val sum = md5Hex(file)
    val size = file.length()
    val ext = file.extension.lowercase()
    val check = eapiPost("/api/cloud/upload/check", buildJsonObject {
        put("bitrate", CLOUD_BITRATE)
        put("ext", "")
        put("length", size)
        put("md5", sum)
        put("songId", "0")
        put("version", 1)
    })
    check.requireOk("/api/cloud/upload/check")
    val needUpload = check.jsonObject["needUpload"]?.jsonPrimitive?.booleanOrNull ?: false
    val oldSongId = check.jsonObject["songId"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val alloc = eapiPost("/api/nos/token/alloc", buildJsonObject {
        put("bucket", CLOUD_BUCKET)
        put("ext", ext)
        put("filename", cloudUploadName(file))
        put("local", false)
        put("nos_product", 3)
        put("type", "audio")
        put("md5", sum)
    })
    alloc.requireOk("/api/nos/token/alloc")
    val result = alloc.jsonObject["result"]?.jsonObject
    val objectKey = result?.get("objectKey")?.jsonPrimitive?.contentOrNull.orEmpty()
    val token = result?.get("token")?.jsonPrimitive?.contentOrNull.orEmpty()
    val resourceId = result?.get("resourceId")?.jsonPrimitive?.longOrNull ?: 0
    if (needUpload) {
        val lbsReq = Request.Builder()
            .url("https://wanproxy.127.net/lbs?version=1.0&bucketname=$CLOUD_BUCKET")
            .build()
        val hosts = cloudHttp.newCall(lbsReq).execute().use { res ->
            val parsed = runCatching { json.parseToJsonElement(res.body?.string().orEmpty()) }.getOrNull()
            parsed?.jsonObject?.get("upload")?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        }
        val host = hosts.firstOrNull() ?: throw NeteaseException("云盘上传：没有可用的上传主机")
        val url = host.trimEnd('/') + "/" + CLOUD_BUCKET + "/" + nosKey(objectKey) + "?offset=0&complete=true&version=1.0"
        val body = ProgressFileBody(file) { sent, total -> onProgress(if (total > 0) sent.toFloat() / total else 1f) }
        val req = Request.Builder()
            .url(url)
            .header("x-nos-token", token)
            .header("Content-MD5", sum)
            .header("Content-Type", "audio/mpeg")
            .post(body)
            .build()
        val ok = cloudHttp.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw NeteaseException("云盘上传：HTTP ${res.code}")
            true
        }
        if (!ok) throw NeteaseException("云盘上传失败")
    } else {
        onProgress(1f)
    }
    val songTitle = title.ifEmpty { cloudUploadName(file) }
    val songArtist = artist.ifEmpty { "未知艺术家" }
    val songAlbum = album.ifEmpty { "未知专辑" }
    var songId = ""
    var lastError: Exception? = null
    for (tryIndex in 0 until 4) {
        val info = try {
            eapiPost("/api/upload/cloud/info/v2", buildJsonObject {
                put("md5", sum)
                put("songid", oldSongId)
                put("filename", file.name)
                put("song", songTitle)
                put("album", songAlbum)
                put("artist", songArtist)
                put("bitrate", CLOUD_BITRATE)
                put("resourceId", resourceId)
            })
        } catch (e: Exception) {
            lastError = e as? Exception ?: Exception(e)
            delay(1500)
            continue
        }
        val code = info.jsonObject["code"]?.jsonPrimitive?.intOrNull ?: 0
        songId = info.jsonObject["songId"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (code == 200) {
            lastError = null
            break
        }
        lastError = NeteaseException("云盘上传：信息保存失败（$code）")
        if (code != 409) break
        delay(2000)
    }
    if (lastError != null) throw lastError!!
    if (songId.isEmpty()) throw NeteaseException("云盘上传：没有拿到歌曲 ID")
    val pub = eapiPost("/api/cloud/pub/v2", buildJsonObject { put("songid", songId) })
    val pubCode = pub.jsonObject["code"]?.jsonPrimitive?.intOrNull ?: 0
    if (pubCode != 200 && pubCode != 201) {
        throw NeteaseException("云盘上传：发布失败（$pubCode）")
    }
    onProgress(1f)
    return songId.toLongOrNull() ?: 0L
}
