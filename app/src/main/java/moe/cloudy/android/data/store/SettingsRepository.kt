package moe.cloudy.android.data.store

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import moe.cloudy.android.ui.theme.Accent
import moe.cloudy.android.ui.theme.Appearance

/** The stored choices, the Android counterpart of the desktop settings.json. */
data class Settings(
    val appearance: Appearance = Appearance.SYSTEM,
    val accent: Accent = Accent.CLOUDY,
    /** standard, higher, exhigh, lossless, hires or jymaster. */
    val level: String = "exhigh",
    /** 音效: the equalizer and bass boost. */
    val effectsOn: Boolean = false,
    val effectPreset: Int = 0,
    val bassDb: Int = 0,
    /** The order of the home page's modules: daily, featured, recent. */
    val homeOrder: List<String> = DefaultHomeOrder,
    /** The home page's modules the listener hid. */
    val homeHidden: Set<String> = emptySet(),
    /** A picture of the listener's own behind the home page, or "". */
    val background: String = "",
)

/** How the home page's modules are named, in the order they start in. */
val DefaultHomeOrder = listOf("daily", "featured", "recent")

/** What a home module is called in the settings. */
fun homeModuleName(id: String): String = when (id) {
    "daily" -> "今日推荐"
    "featured" -> "推荐歌单"
    "recent" -> "最近播放"
    else -> id
}

/**
 * The stored module order, dropping names it does not know and putting
 * modules added since it was saved after the ones it does, so that they show
 * rather than vanish.
 */
fun homeOrderFrom(saved: String?): List<String> {
    val kept = saved?.split(",")?.filter { it in DefaultHomeOrder } ?: return DefaultHomeOrder
    return (kept.distinct() + DefaultHomeOrder.filter { it !in kept })
}

fun homeHiddenFrom(saved: String?): Set<String> =
    saved?.split(",")?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()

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
}
