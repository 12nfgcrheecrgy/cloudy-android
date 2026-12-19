package moe.cloudy.android.data.store

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import moe.cloudy.android.ui.theme.Accent
import moe.cloudy.android.ui.theme.Appearance

/**
 * The stored choices, the Android counterpart of the desktop settings.json.
 * Every field has a default: a preference file from an older build keeps what
 * it knows and takes the rest from here.
 */
data class Settings(
    val appearance: Appearance = Appearance.SYSTEM,
    val accent: Accent = Accent.CLOUDY,
    /** standard, higher, exhigh, lossless, hires or jymaster. */
    val level: String = "exhigh",
    /** 音效: the equalizer and bass boost (legacy fields kept for old builds). */
    val effectsOn: Boolean = false,
    val effectPreset: Int = 0,
    val bassDb: Int = 0,
    /** The order of the home page's modules. */
    val homeOrder: List<String> = DefaultHomeOrder,
    /** The home page's modules the listener hid. */
    val homeHidden: Set<String> = emptySet(),
    /** A picture of the listener's own behind the home page, or "". */
    val background: String = "",

    // ---- playback ----
    /** 单击歌曲时: false replaces the queue, true inserts it. */
    val clickAdds: Boolean = false,
    /** 歌曲过渡: off, fade or smart. */
    val transition: String = "fade",
    val crossfadeSec: Int = 5,
    /** 智能混音的完全体: on-demand AI models. */
    val automixFull: Boolean = false,
    val buildUp: Boolean = false,
    val normalize: Boolean = false,
    val scrobble: Boolean = false,
    val chorusMarks: Boolean = true,

    // ---- sound ----
    /** original, pop, rock, jazz, classical, electronic, smart, mood, 8d, 360. */
    val effectsPreset: String = "original",
    /** Ten bands, -12..12 dB, low to high. */
    val eqBands: List<Int> = List(10) { 0 },
    /** off, 8d or 360. */
    val spatial: String = "off",
    val orbit: Float = 0.5f,
    val room: Float = 0f,
    val vocal: Float = 0f,
    val soundstage: Float = 0f,
    val preamp: Float = 0f,
    /** 高保真: effects and normalization off, output information shown. */
    val highFidelity: Boolean = false,

    // ---- appearance ----
    val material: String = "solid",
    val backgroundOpacity: Float = 0.35f,
    val backgroundBlur: Boolean = false,
    /** cloud-c, gradient, solid, cat or custom (in-app only on Android). */
    val appIcon: String = "cloud-c",
    val fontZh: String = "system",
    val fontEn: String = "system",
    val fontJa: String = "system",
    /** full, lite or off. */
    val motion: String = "full",
    val powerSave: Boolean = false,
    val colorFollowCover: Boolean = false,
    /** Now Playing background: "", smoke, silk, latent, bokeh, aurora, stars, deep, ripple or moon. */
    val backdrop: String = "",
    val latentPixel: Int = 4,
    val latentSpeed: Float = 0.5f,
    val latentWarp: Float = 0.4f,

    // ---- lyrics / now playing ----
    /** flow, cloud, confide, chisu, mind, scene. */
    val lyricStyle: String = "flow",
    /** calm, standard or chaos. */
    val stageIntensity: String = "standard",
    val showTranslation: Boolean = true,
    val showRoman: Boolean = false,
    val karaokeSweep: Boolean = true,
    val lineBright: Boolean = false,
    /** Look for word-timed lyrics beyond NetEase's own (AMLL, Kugou). */
    val wordLyricsOther: Boolean = true,
    /** Which tab the gear on Now Playing remembers: 0 player, 1 lyrics. */
    val nowPlayingTab: Int = 0,

    // ---- floating lyrics / mini window ----
    val desktopLyricsSize: Int = 100,
    val desktopLyricsOpacity: Float = 0.85f,
    val desktopLyricsAlign: String = "center",
    val desktopLyricsLocked: Boolean = false,
    val desktopLyricsVertical: Boolean = false,
    val desktopLyricsStyle: String = "outline",
    val desktopLyricsFont: String = "default",
    val desktopLyricsColor: String = "auto",
    val desktopLyricsAnimation: String = "fade",
    val desktopLyricsHideUnlock: Boolean = false,
    val miniWindowShown: Boolean = false,
    val miniWindowLocked: Boolean = false,
    val miniWindowRecord: Boolean = false,
    val miniWindowCoverOnly: Boolean = false,

    // ---- downloads / cache / local ----
    val downloadLevel: String = "exhigh",
    val downloadFolder: String = "Cloudy",
    val downloadName: String = "{artist} - {title}",
    val cacheLimitMb: Int = 2048,
    val preferLocal: Boolean = false,

    // ---- about / updates ----
    val updateChecks: Boolean = true,
    val autoInstall: Boolean = false,
    val updateChannel: String = "stable",
    val updateSource: String = "github",
    /** owner/repo of the Android releases; empty until a release repository exists. */
    val updateRepo: String = "",
    val qqGroupNoticeSeen: Boolean = false,
)

/** How the home page's modules are named, in the order they start in. */
val DefaultHomeOrder = listOf("daily", "style", "radar", "fm", "weekly", "featured", "recent")

/** What a home module is called in the settings. */
fun homeModuleName(id: String): String = when (id) {
    "daily" -> "今日推荐"
    "featured" -> "推荐歌单"
    "recent" -> "最近播放"
    "style" -> "风格推荐"
    "radar" -> "私人雷达"
    "fm" -> "私人 FM"
    "weekly" -> "听歌周报"
    else -> id
}

/**
 * The stored module order, dropping names it does not know and putting
 * modules added since it was saved after the ones it does, so that they show
 * rather than vanish.
 */
fun homeOrderFrom(saved: String?, known: List<String> = DefaultHomeOrder): List<String> {
    val kept = saved?.split(",")?.filter { it in known } ?: return known
    return (kept.distinct() + known.filter { it !in kept })
}

fun homeHiddenFrom(saved: String?): Set<String> =
    saved?.split(",")?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()

/** Splits a db list stored as comma-separated numbers, tolerating old text. */
private fun intsFrom(saved: String?, fallback: List<Int>): List<Int> {
    val parts = saved?.split(",")?.filter { it.isNotBlank() } ?: return fallback
    val parsed = parts.mapNotNull { it.trim().toIntOrNull() }
    return when {
        parsed.isEmpty() -> fallback
        parsed.size >= fallback.size -> parsed
        else -> parsed + fallback.drop(parsed.size)
    }
}

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val APPEARANCE = stringPreferencesKey("appearance")
        val ACCENT = stringPreferencesKey("accent")
        val LEVEL = stringPreferencesKey("level")
        val EFFECTS_ON = booleanPreferencesKey("effectsOn")
        val EFFECT_PRESET = intPreferencesKey("effectPreset")
        val BASS_DB = intPreferencesKey("bassDb")
        val HOME_ORDER = stringPreferencesKey("homeOrder")
        val HOME_HIDDEN = stringPreferencesKey("homeHidden")
        val BACKGROUND = stringPreferencesKey("background")

        val CLICK_ADDS = booleanPreferencesKey("clickAdds")
        val TRANSITION = stringPreferencesKey("transition")
        val CROSSFADE_SEC = intPreferencesKey("crossfadeSec")
        val AUTOMIX_FULL = booleanPreferencesKey("automixFull")
        val BUILD_UP = booleanPreferencesKey("buildUp")
        val NORMALIZE = booleanPreferencesKey("normalize")
        val SCROBBLE = booleanPreferencesKey("scrobble")
        val CHORUS_MARKS = booleanPreferencesKey("chorusMarks")

        val EFFECTS_PRESET = stringPreferencesKey("effectsPreset")
        val EQ_BANDS = stringPreferencesKey("eqBands")
        val SPATIAL = stringPreferencesKey("spatial")
        val ORBIT = floatPreferencesKey("orbit")
        val ROOM = floatPreferencesKey("room")
        val VOCAL = floatPreferencesKey("vocal")
        val SOUNDSTAGE = floatPreferencesKey("soundstage")
        val PREAMP = floatPreferencesKey("preamp")
        val HIGH_FIDELITY = booleanPreferencesKey("highFidelity")

        val MATERIAL = stringPreferencesKey("material")
        val BACKGROUND_OPACITY = floatPreferencesKey("backgroundOpacity")
        val BACKGROUND_BLUR = booleanPreferencesKey("backgroundBlur")
        val APP_ICON = stringPreferencesKey("appIcon")
        val FONT_ZH = stringPreferencesKey("fontZh")
        val FONT_EN = stringPreferencesKey("fontEn")
        val FONT_JA = stringPreferencesKey("fontJa")
        val MOTION = stringPreferencesKey("motion")
        val POWER_SAVE = booleanPreferencesKey("powerSave")
        val COLOR_FOLLOW_COVER = booleanPreferencesKey("colorFollowCover")
        val BACKDROP = stringPreferencesKey("backdrop")
        val LATENT_PIXEL = intPreferencesKey("latentPixel")
        val LATENT_SPEED = floatPreferencesKey("latentSpeed")
        val LATENT_WARP = floatPreferencesKey("latentWarp")

        val LYRIC_STYLE = stringPreferencesKey("lyricStyle")
        val STAGE_INTENSITY = stringPreferencesKey("stageIntensity")
        val SHOW_TRANSLATION = booleanPreferencesKey("showTranslation")
        val SHOW_ROMAN = booleanPreferencesKey("showRoman")
        val KARAOKE_SWEEP = booleanPreferencesKey("karaokeSweep")
        val LINE_BRIGHT = booleanPreferencesKey("lineBright")
        val WORD_LYRICS_OTHER = booleanPreferencesKey("wordLyricsOther")
        val NOW_PLAYING_TAB = intPreferencesKey("nowPlayingTab")

        val DESKTOP_LYRICS_SIZE = intPreferencesKey("desktopLyricsSize")
        val DESKTOP_LYRICS_OPACITY = floatPreferencesKey("desktopLyricsOpacity")
        val DESKTOP_LYRICS_ALIGN = stringPreferencesKey("desktopLyricsAlign")
        val DESKTOP_LYRICS_LOCKED = booleanPreferencesKey("desktopLyricsLocked")
        val DESKTOP_LYRICS_VERTICAL = booleanPreferencesKey("desktopLyricsVertical")
        val DESKTOP_LYRICS_STYLE = stringPreferencesKey("desktopLyricsStyle")
        val DESKTOP_LYRICS_FONT = stringPreferencesKey("desktopLyricsFont")
        val DESKTOP_LYRICS_COLOR = stringPreferencesKey("desktopLyricsColor")
        val DESKTOP_LYRICS_ANIMATION = stringPreferencesKey("desktopLyricsAnimation")
        val DESKTOP_LYRICS_HIDE_UNLOCK = booleanPreferencesKey("desktopLyricsHideUnlock")
        val MINI_WINDOW_SHOWN = booleanPreferencesKey("miniWindowShown")
        val MINI_WINDOW_LOCKED = booleanPreferencesKey("miniWindowLocked")
        val MINI_WINDOW_RECORD = booleanPreferencesKey("miniWindowRecord")
        val MINI_WINDOW_COVER_ONLY = booleanPreferencesKey("miniWindowCoverOnly")

        val DOWNLOAD_LEVEL = stringPreferencesKey("downloadLevel")
        val DOWNLOAD_FOLDER = stringPreferencesKey("downloadFolder")
        val DOWNLOAD_NAME = stringPreferencesKey("downloadName")
        val CACHE_LIMIT_MB = intPreferencesKey("cacheLimitMb")
        val PREFER_LOCAL = booleanPreferencesKey("preferLocal")

        val UPDATE_CHECKS = booleanPreferencesKey("updateChecks")
        val AUTO_INSTALL = booleanPreferencesKey("autoInstall")
        val UPDATE_CHANNEL = stringPreferencesKey("updateChannel")
        val UPDATE_SOURCE = stringPreferencesKey("updateSource")
        val UPDATE_REPO = stringPreferencesKey("updateRepo")
        val QQ_NOTICE_SEEN = booleanPreferencesKey("qqGroupNoticeSeen")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { prefs ->
        Settings(
            appearance = Appearance.fromString(prefs[Keys.APPEARANCE]),
            accent = Accent.fromString(prefs[Keys.ACCENT]),
            level = prefs[Keys.LEVEL] ?: "exhigh",
            effectsOn = prefs[Keys.EFFECTS_ON] ?: false,
            effectPreset = prefs[Keys.EFFECT_PRESET] ?: 0,
            bassDb = prefs[Keys.BASS_DB] ?: 0,
            homeOrder = homeOrderFrom(prefs[Keys.HOME_ORDER]),
            homeHidden = homeHiddenFrom(prefs[Keys.HOME_HIDDEN]),
            background = prefs[Keys.BACKGROUND] ?: "",
            clickAdds = prefs[Keys.CLICK_ADDS] ?: false,
            transition = prefs[Keys.TRANSITION] ?: "fade",
            crossfadeSec = prefs[Keys.CROSSFADE_SEC] ?: 5,
            automixFull = prefs[Keys.AUTOMIX_FULL] ?: false,
            buildUp = prefs[Keys.BUILD_UP] ?: false,
            normalize = prefs[Keys.NORMALIZE] ?: false,
            scrobble = prefs[Keys.SCROBBLE] ?: false,
            chorusMarks = prefs[Keys.CHORUS_MARKS] ?: true,
            effectsPreset = prefs[Keys.EFFECTS_PRESET] ?: "original",
            eqBands = intsFrom(prefs[Keys.EQ_BANDS], List(10) { 0 }),
            spatial = prefs[Keys.SPATIAL] ?: "off",
            orbit = prefs[Keys.ORBIT] ?: 0.5f,
            room = prefs[Keys.ROOM] ?: 0f,
            vocal = prefs[Keys.VOCAL] ?: 0f,
            soundstage = prefs[Keys.SOUNDSTAGE] ?: 0f,
            preamp = prefs[Keys.PREAMP] ?: 0f,
            highFidelity = prefs[Keys.HIGH_FIDELITY] ?: false,
            material = prefs[Keys.MATERIAL] ?: "solid",
            backgroundOpacity = prefs[Keys.BACKGROUND_OPACITY] ?: 0.35f,
            backgroundBlur = prefs[Keys.BACKGROUND_BLUR] ?: false,
            appIcon = prefs[Keys.APP_ICON] ?: "cloud-c",
            fontZh = prefs[Keys.FONT_ZH] ?: "system",
            fontEn = prefs[Keys.FONT_EN] ?: "system",
            fontJa = prefs[Keys.FONT_JA] ?: "system",
            motion = prefs[Keys.MOTION] ?: "full",
            powerSave = prefs[Keys.POWER_SAVE] ?: false,
            colorFollowCover = prefs[Keys.COLOR_FOLLOW_COVER] ?: false,
            backdrop = prefs[Keys.BACKDROP] ?: "",
            latentPixel = prefs[Keys.LATENT_PIXEL] ?: 4,
            latentSpeed = prefs[Keys.LATENT_SPEED] ?: 0.5f,
            latentWarp = prefs[Keys.LATENT_WARP] ?: 0.4f,
            lyricStyle = prefs[Keys.LYRIC_STYLE] ?: "flow",
            stageIntensity = prefs[Keys.STAGE_INTENSITY] ?: "standard",
            showTranslation = prefs[Keys.SHOW_TRANSLATION] ?: true,
            showRoman = prefs[Keys.SHOW_ROMAN] ?: false,
            karaokeSweep = prefs[Keys.KARAOKE_SWEEP] ?: true,
            lineBright = prefs[Keys.LINE_BRIGHT] ?: false,
            wordLyricsOther = prefs[Keys.WORD_LYRICS_OTHER] ?: true,
            nowPlayingTab = prefs[Keys.NOW_PLAYING_TAB] ?: 0,
            desktopLyricsSize = prefs[Keys.DESKTOP_LYRICS_SIZE] ?: 100,
            desktopLyricsOpacity = prefs[Keys.DESKTOP_LYRICS_OPACITY] ?: 0.85f,
            desktopLyricsAlign = prefs[Keys.DESKTOP_LYRICS_ALIGN] ?: "center",
            desktopLyricsLocked = prefs[Keys.DESKTOP_LYRICS_LOCKED] ?: false,
            desktopLyricsVertical = prefs[Keys.DESKTOP_LYRICS_VERTICAL] ?: false,
            desktopLyricsStyle = prefs[Keys.DESKTOP_LYRICS_STYLE] ?: "outline",
            desktopLyricsFont = prefs[Keys.DESKTOP_LYRICS_FONT] ?: "default",
            desktopLyricsColor = prefs[Keys.DESKTOP_LYRICS_COLOR] ?: "auto",
            desktopLyricsAnimation = prefs[Keys.DESKTOP_LYRICS_ANIMATION] ?: "fade",
            desktopLyricsHideUnlock = prefs[Keys.DESKTOP_LYRICS_HIDE_UNLOCK] ?: false,
            miniWindowShown = prefs[Keys.MINI_WINDOW_SHOWN] ?: false,
            miniWindowLocked = prefs[Keys.MINI_WINDOW_LOCKED] ?: false,
            miniWindowRecord = prefs[Keys.MINI_WINDOW_RECORD] ?: false,
            miniWindowCoverOnly = prefs[Keys.MINI_WINDOW_COVER_ONLY] ?: false,
            downloadLevel = prefs[Keys.DOWNLOAD_LEVEL] ?: "exhigh",
            downloadFolder = prefs[Keys.DOWNLOAD_FOLDER] ?: "Cloudy",
            downloadName = prefs[Keys.DOWNLOAD_NAME] ?: "{artist} - {title}",
            cacheLimitMb = prefs[Keys.CACHE_LIMIT_MB] ?: 2048,
            preferLocal = prefs[Keys.PREFER_LOCAL] ?: false,
            updateChecks = prefs[Keys.UPDATE_CHECKS] ?: true,
            autoInstall = prefs[Keys.AUTO_INSTALL] ?: false,
            updateChannel = prefs[Keys.UPDATE_CHANNEL] ?: "stable",
            updateSource = prefs[Keys.UPDATE_SOURCE] ?: "github",
            updateRepo = prefs[Keys.UPDATE_REPO] ?: "",
            qqGroupNoticeSeen = prefs[Keys.QQ_NOTICE_SEEN] ?: false,
        )
    }

    suspend fun setAppearance(appearance: Appearance) {
        context.dataStore.edit { it[Keys.APPEARANCE] = appearance.id }
    }

    suspend fun setAccent(accent: Accent) {
        context.dataStore.edit { it[Keys.ACCENT] = accent.id }
    }

    suspend fun setLevel(level: String) {
        context.dataStore.edit { it[Keys.LEVEL] = level }
    }

    suspend fun setEffectsOn(on: Boolean) {
        context.dataStore.edit { it[Keys.EFFECTS_ON] = on }
    }

    suspend fun setEffectPreset(preset: Int) {
        context.dataStore.edit { it[Keys.EFFECT_PRESET] = preset }
    }

    suspend fun setBassDb(db: Int) {
        context.dataStore.edit { it[Keys.BASS_DB] = db }
    }

    suspend fun setHomeOrder(order: List<String>) {
        context.dataStore.edit { it[Keys.HOME_ORDER] = order.joinToString(",") }
    }

    suspend fun setHomeHidden(hidden: Set<String>) {
        context.dataStore.edit { it[Keys.HOME_HIDDEN] = hidden.joinToString(",") }
    }

    suspend fun setBackground(path: String) {
        context.dataStore.edit { it[Keys.BACKGROUND] = path }
    }

    suspend fun setClickAdds(value: Boolean) = edit { it[Keys.CLICK_ADDS] = value }
    suspend fun setTransition(value: String) = edit { it[Keys.TRANSITION] = value }
    suspend fun setCrossfadeSec(value: Int) = edit { it[Keys.CROSSFADE_SEC] = value }
    suspend fun setAutomixFull(value: Boolean) = edit { it[Keys.AUTOMIX_FULL] = value }
    suspend fun setBuildUp(value: Boolean) = edit { it[Keys.BUILD_UP] = value }
    suspend fun setNormalize(value: Boolean) = edit { it[Keys.NORMALIZE] = value }
    suspend fun setScrobble(value: Boolean) = edit { it[Keys.SCROBBLE] = value }
    suspend fun setChorusMarks(value: Boolean) = edit { it[Keys.CHORUS_MARKS] = value }
    suspend fun setEffectsPreset(value: String) = edit { it[Keys.EFFECTS_PRESET] = value }
    suspend fun setEqBands(bands: List<Int>) = edit { it[Keys.EQ_BANDS] = bands.joinToString(",") }
    suspend fun setSpatial(value: String) = edit { it[Keys.SPATIAL] = value }
    suspend fun setOrbit(value: Float) = edit { it[Keys.ORBIT] = value }
    suspend fun setRoom(value: Float) = edit { it[Keys.ROOM] = value }
    suspend fun setVocal(value: Float) = edit { it[Keys.VOCAL] = value }
    suspend fun setSoundstage(value: Float) = edit { it[Keys.SOUNDSTAGE] = value }
    suspend fun setPreamp(value: Float) = edit { it[Keys.PREAMP] = value }
    suspend fun setHighFidelity(value: Boolean) = edit { it[Keys.HIGH_FIDELITY] = value }
    suspend fun setMaterial(value: String) = edit { it[Keys.MATERIAL] = value }
    suspend fun setBackgroundOpacity(value: Float) = edit { it[Keys.BACKGROUND_OPACITY] = value }
    suspend fun setBackgroundBlur(value: Boolean) = edit { it[Keys.BACKGROUND_BLUR] = value }
    suspend fun setAppIcon(value: String) = edit { it[Keys.APP_ICON] = value }
    suspend fun setFontZh(value: String) = edit { it[Keys.FONT_ZH] = value }
    suspend fun setFontEn(value: String) = edit { it[Keys.FONT_EN] = value }
    suspend fun setFontJa(value: String) = edit { it[Keys.FONT_JA] = value }
    suspend fun setMotion(value: String) = edit { it[Keys.MOTION] = value }
    suspend fun setPowerSave(value: Boolean) = edit { it[Keys.POWER_SAVE] = value }
    suspend fun setColorFollowCover(value: Boolean) = edit { it[Keys.COLOR_FOLLOW_COVER] = value }
    suspend fun setBackdrop(value: String) = edit { it[Keys.BACKDROP] = value }
    suspend fun setLatentPixel(value: Int) = edit { it[Keys.LATENT_PIXEL] = value }
    suspend fun setLatentSpeed(value: Float) = edit { it[Keys.LATENT_SPEED] = value }
    suspend fun setLatentWarp(value: Float) = edit { it[Keys.LATENT_WARP] = value }
    suspend fun setLyricStyle(value: String) = edit { it[Keys.LYRIC_STYLE] = value }
    suspend fun setStageIntensity(value: String) = edit { it[Keys.STAGE_INTENSITY] = value }
    suspend fun setShowTranslation(value: Boolean) = edit { it[Keys.SHOW_TRANSLATION] = value }
    suspend fun setShowRoman(value: Boolean) = edit { it[Keys.SHOW_ROMAN] = value }
    suspend fun setKaraokeSweep(value: Boolean) = edit { it[Keys.KARAOKE_SWEEP] = value }
    suspend fun setLineBright(value: Boolean) = edit { it[Keys.LINE_BRIGHT] = value }
    suspend fun setWordLyricsOther(value: Boolean) = edit { it[Keys.WORD_LYRICS_OTHER] = value }
    suspend fun setNowPlayingTab(value: Int) = edit { it[Keys.NOW_PLAYING_TAB] = value }
    suspend fun setDesktopLyricsSize(value: Int) = edit { it[Keys.DESKTOP_LYRICS_SIZE] = value }
    suspend fun setDesktopLyricsOpacity(value: Float) = edit { it[Keys.DESKTOP_LYRICS_OPACITY] = value }
    suspend fun setDesktopLyricsAlign(value: String) = edit { it[Keys.DESKTOP_LYRICS_ALIGN] = value }
    suspend fun setDesktopLyricsLocked(value: Boolean) = edit { it[Keys.DESKTOP_LYRICS_LOCKED] = value }
    suspend fun setDesktopLyricsVertical(value: Boolean) = edit { it[Keys.DESKTOP_LYRICS_VERTICAL] = value }
    suspend fun setDesktopLyricsStyle(value: String) = edit { it[Keys.DESKTOP_LYRICS_STYLE] = value }
    suspend fun setDesktopLyricsFont(value: String) = edit { it[Keys.DESKTOP_LYRICS_FONT] = value }
    suspend fun setDesktopLyricsColor(value: String) = edit { it[Keys.DESKTOP_LYRICS_COLOR] = value }
    suspend fun setDesktopLyricsAnimation(value: String) = edit { it[Keys.DESKTOP_LYRICS_ANIMATION] = value }
    suspend fun setDesktopLyricsHideUnlock(value: Boolean) = edit { it[Keys.DESKTOP_LYRICS_HIDE_UNLOCK] = value }
    suspend fun setMiniWindowShown(value: Boolean) = edit { it[Keys.MINI_WINDOW_SHOWN] = value }
    suspend fun setMiniWindowLocked(value: Boolean) = edit { it[Keys.MINI_WINDOW_LOCKED] = value }
    suspend fun setMiniWindowRecord(value: Boolean) = edit { it[Keys.MINI_WINDOW_RECORD] = value }
    suspend fun setMiniWindowCoverOnly(value: Boolean) = edit { it[Keys.MINI_WINDOW_COVER_ONLY] = value }
    suspend fun setDownloadLevel(value: String) = edit { it[Keys.DOWNLOAD_LEVEL] = value }
    suspend fun setDownloadFolder(value: String) = edit { it[Keys.DOWNLOAD_FOLDER] = value }
    suspend fun setDownloadName(value: String) = edit { it[Keys.DOWNLOAD_NAME] = value }
    suspend fun setCacheLimitMb(value: Int) = edit { it[Keys.CACHE_LIMIT_MB] = value }
    suspend fun setPreferLocal(value: Boolean) = edit { it[Keys.PREFER_LOCAL] = value }
    suspend fun setUpdateChecks(value: Boolean) = edit { it[Keys.UPDATE_CHECKS] = value }
    suspend fun setAutoInstall(value: Boolean) = edit { it[Keys.AUTO_INSTALL] = value }
    suspend fun setUpdateChannel(value: String) = edit { it[Keys.UPDATE_CHANNEL] = value }
    suspend fun setUpdateSource(value: String) = edit { it[Keys.UPDATE_SOURCE] = value }
    suspend fun setUpdateRepo(value: String) = edit { it[Keys.UPDATE_REPO] = value }
    suspend fun setQqGroupNoticeSeen(value: Boolean) = edit { it[Keys.QQ_NOTICE_SEEN] = value }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }
}
