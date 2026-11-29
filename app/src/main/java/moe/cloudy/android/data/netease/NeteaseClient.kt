package moe.cloudy.android.data.netease

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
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
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.Instant
import java.util.concurrent.TimeUnit

/** NetEase's public web API base, as the desktop `internal/netease` speaks it. */
const val API_BASE = "https://music.163.com"
const val USER_AGENT =
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"

/** Stream levels, from the lowest. */
val LEVELS = listOf("standard", "higher", "exhigh", "lossless", "hires", "jymaster")

fun lossless(level: String): Boolean = level == "lossless" || level == "hires" || level == "jymaster"

/** An API answer with a non-200 code, or a request that failed. */
class NeteaseException(
    message: String,
    val code: Int = 0,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * A stream request that failed. [code] -1 means the song is not available to
 * this account; 404 means NetEase holds no rights to it; [song] means the
 * service answered for the song itself with no address and no reason, which a
 * few retries may get.
 */
class StreamException(
    val code: Int,
    val song: Boolean = false,
    val noCopyright: Boolean = false,
    val unsupportedType: String? = null,
    cause: Throwable? = null,
) : Exception(cause) {
    val userMessage: String
        get() {
            val c = cause
            return when {
                c != null -> "获取播放地址失败：" + (c.message ?: "")
                unsupportedType != null -> "不支持的格式：$unsupportedType"
                noCopyright -> "该歌曲没有版权"
                code == -1 -> "该歌曲无法播放"
                code == 0 || code == 200 -> "暂未获取到播放地址"
                else -> "获取播放地址失败（$code）"
            }
        }
}

/** QR login states, as NetEase reports them. */
object QrCode {
    const val EXPIRED = 800
    const val WAITING = 801
    const val SCANNED = 802
    const val CONFIRMED = 803
}

data class QrState(
    val code: Int,
    val message: String = "",
    val nickname: String = "",
    val avatarUrl: String = "",
)

data class LyricTexts(
    val lrc: String = "",
    val translation: String = "",
    val yrc: String = "",
    val roman: String = "",
)

/**
 * The cookie jar keeps only the session cookies (MUSIC_U, __csrf, NMTID),
 * and saves them to [SessionStore] once signed in.
 */
class SessionCookieJar(private val store: SessionStore) : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    init {
        store.load()?.let { text ->
            text.split(";").forEach { part ->
                val name = part.substringBefore("=", "").trim()
                val value = part.substringAfter("=", "").trim()
                if (name.isNotEmpty() && value.isNotEmpty() && name in SESSION_COOKIES) {
                    cookies.add(Cookie.Builder().name(name).value(value).path("/").build())
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(cookies) { cookies.toList() }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(this.cookies) {
            for (c in cookies) {
                if (c.name !in SESSION_COOKIES) continue
                this.cookies.removeAll { it.name == c.name }
                this.cookies.add(c)
            }
        }
    }

    fun sessionCookies(): List<Cookie> = synchronized(cookies) { cookies.toList() }

    fun hasSession(): Boolean = sessionCookies().any { it.name == "MUSIC_U" && it.value.isNotEmpty() }

    fun saveSession() {
        val parts = sessionCookies()
            .filter { it.name == "MUSIC_U" || it.name == "__csrf" }
            .map { "${it.name}=${it.value}" }
        if (parts.isNotEmpty()) store.save(parts.joinToString("; "))
    }

    fun clear() {
        synchronized(cookies) { cookies.removeAll { it.name in SESSION_COOKIES } }
        store.clear()
    }

    private companion object {
        val SESSION_COOKIES = setOf("MUSIC_U", "__csrf", "NMTID")
    }
}

/**
 * The NetEase API as the app uses it: eapi for the login and streams (the
 * desktop client's), the web API for lists and lyrics. The counterpart of
 * `internal/netease`, ported call by call.
 */
class NeteaseClient(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        // NetEase sends null for "no" on fields like subscribed: take the default.
        coerceInputValues = true
    }
    private val deviceId = DeviceId.get(context)
    private val jar = SessionCookieJar(SessionStore(context))
    private val http = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val hasSession: Boolean get() = jar.hasSession()

    suspend fun restoreSession(): Boolean = jar.hasSession()

    // ---- login ----

    /** Starts a QR code login: the code shows [loginUrl] of the key. */
    suspend fun qrKey(): String {
        val root = eapiPost("/api/login/qrcode/unikey", buildJsonObject { put("type", 3) })
        val unikey = root.jsonObject["unikey"]?.jsonPrimitive?.contentOrNull
        val code = root.jsonObject["code"]?.jsonPrimitive?.intOrNull ?: 0
        if (unikey.isNullOrEmpty()) throw NeteaseException("netease: no QR key (code $code)", code)
        return unikey
    }

    fun loginUrl(key: String) = "$API_BASE/login?codekey=$key"

    /** Reports where the login of key is; once confirmed, the session is in the jar. */
    suspend fun qrCheck(key: String): QrState {
        val root = eapiPost(
            "/api/login/qrcode/client/login",
            buildJsonObject {
                put("key", key)
                put("type", 3)
            },
        )
        val o = root.jsonObject
        return QrState(
            code = o["code"]?.jsonPrimitive?.intOrNull ?: 0,
            message = o["message"]?.jsonPrimitive?.contentOrNull ?: "",
            nickname = o["nickname"]?.jsonPrimitive?.contentOrNull ?: "",
            avatarUrl = o["avatarUrl"]?.jsonPrimitive?.contentOrNull ?: "",
        )
    }

    /** Signs in with the session cookie copied from a browser signed in at music.163.com. */
    suspend fun importCookie(text: String): Profile {
        val cookies = parseCookie(text) ?: throw NeteaseException("netease: cookie holds no live session")
        jar.saveFromResponse("$API_BASE/".toHttpUrl(), cookies)
        val profile = account() ?: run {
            logout()
            throw NeteaseException("netease: cookie holds no live session")
        }
        jar.saveSession()
        return profile
    }

    /** Keeps the login cookies of the jar, once a QR login confirmed. */
    fun saveSession() = jar.saveSession()

    /** Returns whose the session is, or null when nobody is signed in. */
    suspend fun account(): Profile? {
        val root = get("/api/nuser/account/get")
        val p = root.jsonObject["profile"]
        if (p == null || p is JsonNull) return null
        return json.decodeFromJsonElement(Profile.serializer(), p)
    }

    /** Forgets the session at once, and ends it with NetEase too. */
    suspend fun logout() {
        val session = jar.sessionCookies()
        jar.clear()
        withContext(Dispatchers.IO) {
            runCatching {
                val cookieHeader = session.joinToString("; ") { "${it.name}=${it.value}" }
                val req = Request.Builder().url("$API_BASE/api/logout")
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", "$API_BASE/")
                    .header("Cookie", cookieHeader)
                    .post(ByteArray(0).toRequestBody())
                    .build()
                http.newCall(req).execute().close()
            }
        }
    }

    // ---- lists ----

    /**
     * The playlists a listener made, the liked songs first, and those they
     * saved. A list cut short by a failing later page keeps what came.
     */
    suspend fun userPlaylists(uid: Long): Pair<List<Playlist>, List<Playlist>> {
        val all = mutableListOf<Playlist>()
        val seen = mutableSetOf<Long>()
        for (page in 0 until 25) {
            val root = try {
                get(
                    "/api/user/playlist",
                    mapOf("uid" to uid.toString(), "limit" to "200", "offset" to (page * 200).toString()),
                )
            } catch (e: NeteaseException) {
                if (page > 0) break else throw e
            }
            val lists = root.jsonObject["playlist"]?.jsonArray
                ?.map { json.decodeFromJsonElement(Playlist.serializer(), it) }
                ?: break
            for (p in lists) if (seen.add(p.id)) all.add(p)
            val more = root.jsonObject["more"]?.jsonPrimitive?.booleanOrNull ?: false
            if (!more || lists.isEmpty()) break
        }
        return all.filter { !it.subscribed } to all.filter { it.subscribed }
    }

    /** A playlist with its tracks, privileges matched by id. */
    suspend fun playlistDetail(id: Long): Playlist {
        val root = get("/api/v6/playlist/detail", mapOf("id" to id.toString(), "n" to "10000"))
        val p = root.jsonObject["playlist"] ?: throw NeteaseException("netease: no playlist")
        val playlist = json.decodeFromJsonElement(Playlist.serializer(), p)
        val byId = (root.jsonObject["privileges"]?.jsonArray ?: JsonArray(emptyList()))
            .map { json.decodeFromJsonElement(Privilege.serializer(), it) }
            .associateBy { it.id }
        var tracks = playlist.tracks.map { t -> t.copy(privilege = byId[t.id] ?: t.privilege) }
        // Long playlists list only their first tracks in full, the rest by
        // id: one round of details fills them in, as the desktop does.
        if (tracks.size < playlist.trackIds.size) {
            val listed = tracks.mapTo(mutableSetOf()) { it.id }
            val missing = playlist.trackIds
                .map { it.id }
                .filter { it !in listed }
                .take(10000)
            val details = runCatching { songDetails(tracks.map { it.id } + missing) }.getOrDefault(emptyList())
            val byDetail = details.associateBy { it.id }
            tracks = tracks.map { t -> byDetail[t.id] ?: t }
            val added = details.filter { it.id !in listed }
            tracks = (tracks + added).take(10000)
        }
        return playlist.copy(tracks = tracks)
    }

    // ---- search ----

    /** What a search for query may be after, as its query is typed. */
    suspend fun searchSuggest(query: String): Suggestions {
        val root = get("/api/search/suggest/web", mapOf("s" to query))
        val r = root.jsonObject["result"] as? JsonObject ?: return Suggestions()
        val songs = r["songs"]?.jsonArray
            ?.map { json.decodeFromJsonElement(LegacyTrack.serializer(), it).toTrack() } ?: emptyList()
        val artists = r["artists"]?.jsonArray
            ?.map { json.decodeFromJsonElement(Artist.serializer(), it) } ?: emptyList()
        val albums = r["albums"]?.jsonArray?.map { element ->
            val suggested = json.decodeFromJsonElement(SuggestedAlbum.serializer(), element)
            AlbumProfile(id = suggested.id, name = suggested.name, picUrl = suggested.picUrl, artists = listOf(suggested.artist))
        } ?: emptyList()
        val playlists = r["playlists"]?.jsonArray
            ?.map { json.decodeFromJsonElement(Playlist.serializer(), it) } ?: emptyList()
        val order = r["order"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
        return Suggestions(songs, artists, albums, playlists, order)
    }

    /** Returns limit of what matches a query, of a type, from offset. */
    suspend fun search(query: String, type: SearchType, limit: Int = 30, offset: Int = 0): SearchResult {
        val root = get(
            "/api/cloudsearch/pc",
            mapOf(
                "s" to query,
                "type" to type.code.toString(),
                "limit" to limit.toString(),
                "offset" to offset.toString(),
                "total" to "true",
            ),
        )
        val r = root.jsonObject["result"] as? JsonObject ?: return SearchResult()
        fun <T> list(key: String, deserializer: kotlinx.serialization.DeserializationStrategy<T>): List<T> =
            r[key]?.jsonArray?.map { json.decodeFromJsonElement(deserializer, it) } ?: emptyList()
        fun count(key: String): Int = r[key]?.jsonPrimitive?.intOrNull ?: 0
        var songs = list("songs", Track.serializer())
        // Search marks whole catalogues as taken down that the listener may
        // play: the songs' details say right.
        songs = withDetailPrivileges(songs)
        return SearchResult(
            songs = songs,
            albums = list("albums", AlbumProfile.serializer()),
            artists = list("artists", ArtistProfile.serializer()),
            playlists = list("playlists", Playlist.serializer()),
            users = list("userprofiles", User.serializer()),
            total = count("songCount") + count("albumCount") + count("artistCount") +
                count("playlistCount") + count("userprofileCount"),
        )
    }

    // ---- podcasts ----

    /** The most popular podcasts, and whether there are more. */
    suspend fun hotPodcasts(limit: Int = 30, offset: Int = 0): Pair<List<Podcast>, Boolean> {
        val root = get("/api/djradio/hot/v1", mapOf("limit" to limit.toString(), "offset" to offset.toString()))
        val podcasts = root.jsonObject["djRadios"]?.jsonArray
            ?.map { json.decodeFromJsonElement(Podcast.serializer(), it) } ?: emptyList()
        val more = root.jsonObject["hasMore"]?.jsonPrimitive?.booleanOrNull ?: false
        return podcasts to more
    }

    suspend fun podcastDetail(id: Long): Podcast {
        val root = get("/api/djradio/v2/get", mapOf("id" to id.toString()))
        val data = root.jsonObject["data"] ?: throw NeteaseException("netease: no podcast")
        return json.decodeFromJsonElement(Podcast.serializer(), data)
    }

    /** A podcast's episodes, the newest first, and whether there are more. */
    suspend fun podcastPrograms(id: Long, limit: Int = 30, offset: Int = 0): Pair<List<Program>, Boolean> {
        val root = get(
            "/api/dj/program/byradio",
            mapOf("radioId" to id.toString(), "limit" to limit.toString(), "offset" to offset.toString(), "asc" to "false"),
        )
        val programs = root.jsonObject["programs"]?.jsonArray
            ?.map { json.decodeFromJsonElement(Program.serializer(), it) } ?: emptyList()
        val more = root.jsonObject["more"]?.jsonPrimitive?.booleanOrNull ?: false
        return programs to more
    }

    // ---- daily ----

    /** The day's recommended songs: chosen for the listener once signed in. */
    suspend fun dailySongs(): List<Track> {
        val root = get("/api/v3/discovery/recommend/songs")
        val songs = root.jsonObject["data"]?.jsonObject?.get("dailySongs")?.jsonArray
            ?.map { json.decodeFromJsonElement(Track.serializer(), it) } ?: emptyList()
        return withDetailPrivileges(songs)
    }

    /** The songs the listener played last, on any device signed in as them. */
    suspend fun recentPlays(limit: Int): List<RecentPlay> {
        val root = eapiPost("/api/play-record/song/list", buildJsonObject { put("limit", limit) })
        val list = root.jsonObject["data"]?.jsonObject?.get("list")?.jsonArray ?: return emptyList()
        val tracks = list.map { element ->
            val o = element.jsonObject
            json.decodeFromJsonElement(Track.serializer(), o["data"] ?: return@map null)
        }.filterNotNull()
        val withPrivs = withDetailPrivileges(tracks)
        val byId = withPrivs.associateBy { it.id }
        return list.mapNotNull { element ->
            val o = element.jsonObject
            val t = json.decodeFromJsonElement(Track.serializer(), o["data"] ?: return@mapNotNull null)
            RecentPlay(
                track = byId[t.id] ?: t,
                atMs = o["playTime"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0,
                device = o["multiTerminalInfo"]?.jsonObject?.get("os")?.jsonPrimitive?.contentOrNull ?: "",
            )
        }
    }

    // ---- cloud drive ----

    /** The songs of the listener's cloud drive, those uploaded last first. */
    suspend fun cloudSongs(): CloudDrive {
        val songs = mutableListOf<CloudSong>()
        var used = 0L
        var max = 0L
        for (page in 0 until 50) {
            val root = get("/api/v1/cloud/get", mapOf("limit" to "200", "offset" to (page * 200).toString()))
            val o = root.jsonObject
            val data = o["data"]?.jsonArray ?: break
            used = o["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: used
            max = o["maxSize"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: max
            for (element in data) {
                val item = element.jsonObject
                val songJson = item["simpleSong"]?.let { it as? JsonObject }
                val t = songJson?.let { json.decodeFromJsonElement(Track.serializer(), it) } ?: Track(id = 0)
                val songId = item["songId"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0
                val name = item["songName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val artist = item["artist"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val album = item["album"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val fileName = item["fileName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val fileSize = item["fileSize"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0
                val fixed = t.copy(
                    id = t.id.takeIf { it != 0L } ?: songId,
                    name = t.name.ifEmpty { name.ifEmpty { fileName } },
                    artists = if (t.artists.isEmpty() || t.artists[0].name.isEmpty()) {
                        if (artist.isNotEmpty()) listOf(Artist(name = artist)) else t.artists
                    } else t.artists,
                    album = t.album.copy(name = t.album.name.ifEmpty { album }),
                    privilege = Privilege(
                        id = t.id.takeIf { it != 0L } ?: songId,
                        pl = maxOf(320000, t.privilege?.pl ?: 0),
                        cs = true,
                    ),
                )
                songs.add(CloudSong(track = fixed, fileId = songId.takeIf { it != 0L } ?: fixed.id, fileSize = fileSize))
            }
            val more = o["hasMore"]?.jsonPrimitive?.booleanOrNull ?: false
            if (!more || data.isEmpty()) break
        }
        return CloudDrive(songs = songs, usedBytes = used, maxBytes = max)
    }

    /** Deletes files of ids from the cloud drive, for good; returns those it deleted. */
    suspend fun cloudDelete(ids: List<Long>): List<Long> {
        if (ids.isEmpty()) return emptyList()
        val list = ids.joinToString(",")
        val root = eapiPost("/api/cloud/del", buildJsonObject { put("songIds", "[$list]") })
        val o = root.jsonObject
        val code = o["code"]?.jsonPrimitive?.intOrNull ?: 0
        if (code != 200) throw NeteaseException("netease: cloud delete: code $code", code)
        val succ = o["succIds"]?.jsonArray ?: return ids
        return succ.mapNotNull { it.jsonPrimitive.contentOrNull?.toLongOrNull() }
    }

    // ---- catalog ----

    /** An album with its songs. */
    suspend fun albumDetail(id: Long): Pair<AlbumProfile, List<Track>> {
        val root = get("/api/v1/album/$id")
        val albumJson = root.jsonObject["album"] ?: throw NeteaseException("netease: no album")
        val album = json.decodeFromJsonElement(AlbumProfile.serializer(), albumJson)
        val songs = root.jsonObject["songs"]?.jsonArray
            ?.map { json.decodeFromJsonElement(Track.serializer(), it) } ?: emptyList()
        return album to withDetailPrivileges(songs)
    }

    /** An artist with their 50 most popular songs. */
    suspend fun artistDetail(id: Long): Pair<ArtistProfile, List<Track>> {
        val root = get("/api/v1/artist/$id")
        val artistJson = root.jsonObject["artist"] ?: throw NeteaseException("netease: no artist")
        val artist = json.decodeFromJsonElement(ArtistProfile.serializer(), artistJson)
        val songs = root.jsonObject["hotSongs"]?.jsonArray
            ?.map { json.decodeFromJsonElement(Track.serializer(), it) } ?: emptyList()
        return artist to withDetailPrivileges(songs)
    }

    /** The charts, each with its top songs. */
    suspend fun charts(): List<Chart> {
        val root = get("/api/toplist/detail")
        return root.jsonObject["list"]?.jsonArray?.map { element ->
            val o = element.jsonObject
            val playlist = json.decodeFromJsonElement(Playlist.serializer(), o)
            val lines = o["tracks"]?.jsonArray?.map {
                json.decodeFromJsonElement(ChartLine.serializer(), it)
            } ?: emptyList()
            Chart(playlist.copy(tracks = emptyList()), lines)
        } ?: emptyList()
    }

    /** The playlists the home page recommends. */
    suspend fun featuredPlaylists(limit: Int): List<Playlist> {
        val root = get("/api/personalized/playlist", mapOf("limit" to limit.toString()))
        return root.jsonObject["result"]?.jsonArray?.map {
            json.decodeFromJsonElement(Playlist.serializer(), it)
        } ?: emptyList()
    }

    /** The details of ids, privileges matched: batches of 400, four at once. */
    suspend fun songDetails(ids: List<Long>): List<Track> = kotlinx.coroutines.coroutineScope {
        ids.chunked(400).map { batch ->
            async(Dispatchers.IO) { runCatching { songDetailBatch(batch) }.getOrDefault(emptyList()) }
        }.awaitAll().flatten()
    }

    private suspend fun songDetailBatch(ids: List<Long>): List<Track> {
        val c = buildJsonArray {
            ids.forEach { add(buildJsonObject { put("id", it) }) }
        }
        val root = eapiPost("/api/v3/song/detail", buildJsonObject { put("c", c.toString()) })
        val code = root.jsonObject["code"]?.jsonPrimitive?.intOrNull ?: 0
        if (code != 200) throw NeteaseException("netease: song detail: code $code", code)
        val songs = root.jsonObject["songs"]?.jsonArray
            ?.map { json.decodeFromJsonElement(Track.serializer(), it) } ?: emptyList()
        val byId = (root.jsonObject["privileges"]?.jsonArray ?: JsonArray(emptyList()))
            .map { json.decodeFromJsonElement(Privilege.serializer(), it) }
            .associateBy { it.id }
        return songs.map { t -> t.copy(privilege = byId[t.id] ?: t.privilege) }
    }

    private suspend fun withDetailPrivileges(songs: List<Track>): List<Track> {
        if (songs.isEmpty()) return songs
        val details = runCatching { songDetails(songs.map { it.id }) }.getOrDefault(emptyList())
        val byId = details.associateBy { it.id }
        return songs.map { s ->
            val d = byId[s.id] ?: return@map s
            if (d.privilege != null) s.copy(privilege = d.privilege) else s
        }
    }

    // ---- account actions ----

    /** Likes a song, adding it to the listener's liked songs, or unlikes it. */
    suspend fun like(id: Long, like: Boolean) {
        val root = eapiPost(
            "/api/radio/like",
            buildJsonObject {
                put("alg", "itembased")
                put("trackId", id.toString())
                put("like", like)
                put("time", "3")
            },
        )
        val code = root.jsonObject["code"]?.jsonPrimitive?.intOrNull ?: 0
        if (code != 200) {
            val msg = root.jsonObject["msg"]?.jsonPrimitive?.contentOrNull.orEmpty()
            throw NeteaseException("netease: like: code $code $msg", code)
        }
    }

    // ---- streams ----

    suspend fun songURL(id: Long, level: String): Stream {
        try {
            return songURLAt(id, level)
        } catch (e: StreamException) {
            // A lossless level served in a format the player can't use tries the
            // highest MP3 level instead, as the desktop does.
            if (lossless(level) && e.unsupportedType != null) {
                try {
                    return songURLAt(id, "exhigh")
                } catch (_: StreamException) {
                    // Keep the first answer.
                }
            }
            throw NeteaseException(e.userMessage, e.code, e)
        }
    }

    private suspend fun songURLAt(id: Long, level: String): Stream {
        try {
            return eapiSongURL(id, level)
        } catch (e: StreamException) {
            if (e.cause != null) throw e
            // The desktop eapi sometimes refuses a playable song with -460,
            // while the web player still serves it; fall back there.
            try {
                return webSongURL(id, level)
            } catch (web: Exception) {
                if (web is StreamException && (web.code == 404 || web.code == -1)) throw web
            }
            throw e
        }
    }

    private suspend fun eapiSongURL(id: Long, level: String): Stream {
        val encode = if (lossless(level)) "flac" else "mp3"
        val data = buildJsonObject {
            put("ids", "[$id]")
            put("level", level)
            put("encodeType", encode)
        }
        val root = try {
            eapiPost("/api/song/enhance/player/url/v1", data)
        } catch (e: Exception) {
            throw StreamException(0, cause = e)
        }
        return streamFromSongURLData(root, level)
    }

    private suspend fun webSongURL(id: Long, level: String): Stream {
        val encode = if (lossless(level)) "flac" else "mp3"
        val root = get(
            "/api/song/enhance/player/url/v1",
            mapOf("ids" to "[$id]", "level" to level, "encodeType" to encode),
        )
        return streamFromSongURLData(root, level)
    }

    private fun streamFromSongURLData(root: JsonElement, level: String): Stream {
        val o = root.jsonObject
        val topCode = o["code"]?.jsonPrimitive?.intOrNull ?: 0
        val arr = o["data"]?.jsonArray
        if ((topCode != 0 && topCode != 200) || arr.isNullOrEmpty()) throw StreamException(topCode)
        val d = arr[0].jsonObject
        // A preview of a VIP song is no song.
        val freeTrial = d["freeTrialInfo"]
        if (freeTrial != null && freeTrial !is JsonNull) throw StreamException(-1)
        val url = d["url"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        if (url.isEmpty()) {
            when (d["code"]?.jsonPrimitive?.intOrNull ?: 0) {
                404 -> throw StreamException(404, noCopyright = true)
                0, 200 -> throw StreamException(topCode, song = true)
            }
            throw StreamException(-1)
        }
        val type = (d["type"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().lowercase())
            .ifEmpty { if (lossless(level)) "flac" else "mp3" }
        if (type !in setOf("mp3", "flac", "wav")) {
            throw StreamException(-1, unsupportedType = type)
        }
        val served = d["level"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val gain = d["gain"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0
        val peak = d["peak"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0
        return Stream(
            url = url,
            size = d["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0,
            type = type,
            level = if (served in LEVELS) served else level,
            gain = gain,
            peak = peak,
        )
    }

    // ---- lyrics ----

    /**
     * A track's timed lyrics, their translation, romanization and word-timed
     * lyrics (YRC), which only the desktop client's API serves, ported from
     * the desktop LyricsWithRoman.
     */
    suspend fun lyrics(id: Long): LyricTexts {
        fun lyricField(root: JsonElement, name: String): String {
            val obj = root.jsonObject[name] as? JsonObject ?: return ""
            return (obj["lyric"] as? JsonPrimitive)?.contentOrNull ?: ""
        }
        val web = runCatching {
            get("/api/song/lyric", mapOf("id" to id.toString(), "lv" to "1", "tv" to "-1", "rv" to "-1"))
        }.getOrNull()
        val words = runCatching {
            eapiPost(
                "/api/song/lyric/v1",
                buildJsonObject {
                    put("id", id.toString())
                    put("cp", false)
                    put("tv", 0)
                    put("lv", 0)
                    put("rv", 0)
                    put("kv", 0)
                    put("yv", 0)
                    put("ytv", 0)
                    put("yrv", 0)
                },
            )
        }.getOrNull()
        var lrc = web?.let { lyricField(it, "lrc") } ?: ""
        var translation = web?.let { lyricField(it, "tlyric") } ?: ""
        var roman = web?.let { lyricField(it, "romalrc") } ?: ""
        val yrc = words?.let { lyricField(it, "yrc") } ?: ""
        if (lrc.isEmpty() && words != null) lrc = lyricField(words, "lrc")
        if (translation.isEmpty() && words != null) translation = lyricField(words, "tlyric")
        if (roman.isEmpty() && words != null) roman = lyricField(words, "romalrc")
        // Word-timed lines can have different times from the ordinary LRC;
        // use the translation paired with them when both are available.
        if (yrc.isNotEmpty() && words != null) {
            val yt = lyricField(words, "ytlrc")
            if (yt.isNotEmpty()) translation = yt
            val yr = lyricField(words, "yromlrc")
            if (yr.isNotEmpty()) roman = yr
        }
        return LyricTexts(lrc = lrc, translation = translation, yrc = yrc, roman = roman)
    }

    // ---- questions ----

    private suspend fun get(path: String, query: Map<String, String> = emptyMap()): JsonElement {
        val base = (API_BASE + path).toHttpUrl()
        val url = if (query.isEmpty()) base else {
            base.newBuilder().apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        }
        val req = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", "$API_BASE/")
            .build()
        val body = execute(req)
        val root = json.parseToJsonElement(body)
        checkApiCode(path, root)
        return root
    }

    private suspend fun eapiPost(path: String, data: JsonObject): JsonElement {
        val header = eapiHeader()
        val full = buildJsonObject {
            data.forEach { (k, v) -> put(k, v) }
            put("header", headerJson(header))
            put("e_r", false)
        }
        val params = Eapi.encrypt(path, full.toString())
        val form = "params=" + URLEncoder.encode(params, "UTF-8")
        val req = Request.Builder()
            .url(Eapi.DOMAIN + "/eapi/" + path.removePrefix("/api/"))
            .header("Cookie", eapiCookie(header))
            .header("User-Agent", Eapi.UA)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        return json.parseToJsonElement(execute(req))
    }

    private suspend fun execute(req: Request): String = withContext(Dispatchers.IO) {
        http.newCall(req).execute().use { res ->
            res.body?.string().orEmpty()
        }
    }

    private fun checkApiCode(path: String, root: JsonElement) {
        val code = root.jsonObject["code"]?.jsonPrimitive?.intOrNull ?: 200
        if (code == 200) return
        val msg = root.jsonObject["message"]?.jsonPrimitive?.contentOrNull
            ?: root.jsonObject["msg"]?.jsonPrimitive?.contentOrNull ?: ""
        throw NeteaseException("netease: $path: code $code $msg", code)
    }

    private fun eapiHeader(): Map<String, String> {
        val instant = Instant.now()
        val millis = instant.toEpochMilli()
        val header = linkedMapOf(
            "osver" to Eapi.CLIENT.getValue("osver"),
            "deviceId" to deviceId,
            "os" to Eapi.CLIENT.getValue("os"),
            "appver" to Eapi.CLIENT.getValue("appver"),
            "versioncode" to "140",
            "mobilename" to "",
            "buildver" to (millis / 1000).toString(),
            "resolution" to "1920x1080",
            "channel" to Eapi.CLIENT.getValue("channel"),
            "requestId" to "${millis}_${(instant.nano % 1000).toString().padStart(4, '0')}",
            "__csrf" to "",
        )
        for (c in jar.sessionCookies()) {
            when (c.name) {
                "MUSIC_U", "NMTID", "__csrf" -> header[c.name] = c.value
            }
        }
        return header
    }

    private fun headerJson(header: Map<String, String>): JsonObject = buildJsonObject {
        header.forEach { (k, v) -> put(k, v) }
    }

    /** The eapi carries its headers as url-encoded cookies too. */
    private fun eapiCookie(header: Map<String, String>): String =
        header.entries.joinToString("; ") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }

    private fun parseCookie(text: String): List<Cookie>? {
        var t = text.trim()
        if (t.startsWith("Cookie:", ignoreCase = true)) t = t.substringAfter(":").trim()
        t = t.trim('"', '\'')
        if (!t.contains('=')) {
            if (t.isEmpty() || t.any { it == ';' || it.isWhitespace() }) return null
            return listOf(Cookie.Builder().name("MUSIC_U").value(t).path("/").build())
        }
        var music = false
        val cookies = mutableListOf<Cookie>()
        for (part in t.split(';', '\n', '\r')) {
            val name = part.substringBefore("=", "").trim()
            val value = part.substringAfter("=", "").trim().trim('"')
            if (name != "MUSIC_U" && name != "__csrf" || value.isEmpty()) continue
            if (name == "MUSIC_U") music = true
            cookies.add(Cookie.Builder().name(name).value(value).path("/").build())
        }
        return if (music) cookies else null
    }

}
