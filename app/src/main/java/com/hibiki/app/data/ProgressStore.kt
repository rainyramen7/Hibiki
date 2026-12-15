package com.hibiki.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hibiki.app.levels.RoomCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode {
    SYSTEM,
    WASHI,
    SUMI,
}

data class HibikiProgress(
    val currentRoomId: Int = 1,
    val clearedRoomIds: Set<Int> = emptySet(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val hasShownAimHint: Boolean = false,
)

private val Context.hibikiDataStore: DataStore<Preferences> by preferencesDataStore(name = "hibiki_progress")

/**
 * Preferences DataStore wrapper for room progress and user settings.
 */
class ProgressStore(context: Context) {

    private val appContext = context.applicationContext

    val progress: Flow<HibikiProgress> = appContext.hibikiDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toHibikiProgress() }
        .flowOn(Dispatchers.Default)

    suspend fun setCurrentRoom(id: Int) {
        val clampedId = id.coerceIn(1, maxRoomId)
        appContext.hibikiDataStore.edit { prefs ->
            prefs[KEY_CURRENT_ROOM_ID] = clampedId
        }
    }

    suspend fun markRoomCleared(id: Int) {
        if (id !in 1..maxRoomId) return
        appContext.hibikiDataStore.edit { prefs ->
            val current = prefs[KEY_CLEARED_ROOM_IDS].orEmpty()
            prefs[KEY_CLEARED_ROOM_IDS] = current + id.toString()
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.hibikiDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        appContext.hibikiDataStore.edit { prefs ->
            prefs[KEY_SOUND_ENABLED] = enabled
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        appContext.hibikiDataStore.edit { prefs ->
            prefs[KEY_HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun markAimHintShown() {
        appContext.hibikiDataStore.edit { prefs ->
            prefs[KEY_HAS_SHOWN_AIM_HINT] = true
        }
    }

    suspend fun resetProgress() {
        appContext.hibikiDataStore.edit { prefs ->
            prefs.remove(KEY_CURRENT_ROOM_ID)
            prefs.remove(KEY_CLEARED_ROOM_IDS)
        }
    }

    private fun Preferences.toHibikiProgress(): HibikiProgress {
        val roomId = (this[KEY_CURRENT_ROOM_ID] ?: 1).coerceIn(1, maxRoomId)
        val clearedIds = this[KEY_CLEARED_ROOM_IDS]
            .orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .filter { it in 1..maxRoomId }
            .toSet()
        val theme = this[KEY_THEME_MODE]
            ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM) }
            ?: ThemeMode.SYSTEM

        return HibikiProgress(
            currentRoomId = roomId,
            clearedRoomIds = clearedIds,
            themeMode = theme,
            soundEnabled = this[KEY_SOUND_ENABLED] ?: true,
            hapticsEnabled = this[KEY_HAPTICS_ENABLED] ?: true,
            hasShownAimHint = this[KEY_HAS_SHOWN_AIM_HINT] ?: false,
        )
    }

    private companion object {
        val KEY_CURRENT_ROOM_ID = intPreferencesKey("current_room_id")
        val KEY_CLEARED_ROOM_IDS = stringSetPreferencesKey("cleared_room_ids")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KEY_HAS_SHOWN_AIM_HINT = booleanPreferencesKey("has_shown_aim_hint")

        val maxRoomId: Int
            get() = RoomCatalog.rooms.size.coerceAtLeast(1)
    }
}
