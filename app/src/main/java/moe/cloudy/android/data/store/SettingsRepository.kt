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
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val APPEARANCE = stringPreferencesKey("appearance")
        val ACCENT = stringPreferencesKey("accent")
        val LEVEL = stringPreferencesKey("level")
        val EFFECTS_ON = booleanPreferencesKey("effectsOn")
        val EFFECT_PRESET = intPreferencesKey("effectPreset")
        val BASS_DB = intPreferencesKey("bassDb")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { prefs ->
        Settings(
            appearance = Appearance.fromString(prefs[Keys.APPEARANCE]),
            accent = Accent.fromString(prefs[Keys.ACCENT]),
            level = prefs[Keys.LEVEL] ?: "exhigh",
            effectsOn = prefs[Keys.EFFECTS_ON] ?: false,
            effectPreset = prefs[Keys.EFFECT_PRESET] ?: 0,
            bassDb = prefs[Keys.BASS_DB] ?: 0,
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
}
