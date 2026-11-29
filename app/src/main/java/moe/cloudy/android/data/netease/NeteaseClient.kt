package moe.cloudy.android.data.netease

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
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

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }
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
        return playlist.copy(
            tracks = playlist.tracks.map { t -> t.copy(privilege = byId[t.id] ?: t.privilege) },
        )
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

    /** A track's timed lyrics, their translation and romanization. */
    suspend fun lyrics(id: Long): LyricTexts {
        val root = get("/api/song/lyric", mapOf("id" to id.toString(), "lv" to "1", "tv" to "-1", "rv" to "-1"))
        fun field(name: String): String {
            val obj = root.jsonObject[name] as? JsonObject ?: return ""
            return (obj["lyric"] as? JsonPrimitive)?.contentOrNull ?: ""
        }
        return LyricTexts(lrc = field("lrc"), translation = field("tlyric"), roman = field("romalrc"))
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
