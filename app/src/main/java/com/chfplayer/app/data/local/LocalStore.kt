package com.chfplayer.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chf_player")

@Serializable
data class FavoriteEntry(
    val id: String,
    val type: String,
    val title: String,
    val poster: String? = null,
    val backdrop: String? = null,
    val year: String? = null,
    val rating: String? = null,
    val updatedAt: Long = 0L,
)

@Serializable
data class HistoryEntry(
    val id: String,
    val type: String,
    val title: String,
    val poster: String? = null,
    val backdrop: String? = null,
    val season: Int = 0,
    val episode: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val key: String get() = "$id|$type|$season|$episode"
    val progressFraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Serializable
data class PlayerSettings(
    /** Preferred subtitle language code: "id", "en", or "" for automatic. */
    val preferredSubtitleLanguage: String = "id",
    /** When true, try alternate providers until the preferred subtitle is found. */
    val tryAlternatesForSubtitle: Boolean = true,
    /** When true, automatically play the next episode when the current one ends. */
    val autoplayNextEpisode: Boolean = true,
)

/** Favorites + watch history + settings in DataStore (JSON blobs). No account, all local. */
class LocalStore(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    private val favoritesKey = stringPreferencesKey("favorites_json")
    private val historyKey = stringPreferencesKey("history_json")
    private val settingsKey = stringPreferencesKey("settings_json")

    val favorites: Flow<List<FavoriteEntry>> =
        appContext.dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { prefs -> decodeList(prefs[favoritesKey]) }

    val history: Flow<List<HistoryEntry>> =
        appContext.dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { prefs -> decodeList(prefs[historyKey]) }

    val settings: Flow<PlayerSettings> =
        appContext.dataStore.data
            .catch { emit(emptyPreferences()) }
            .map { prefs ->
                prefs[settingsKey]?.let { raw ->
                    runCatching { json.decodeFromString<PlayerSettings>(raw) }.getOrDefault(PlayerSettings())
                } ?: PlayerSettings()
            }

    suspend fun saveSettings(newSettings: PlayerSettings) {
        appContext.dataStore.edit { it[settingsKey] = json.encodeToString(newSettings) }
    }

    suspend fun clearFavorites() {
        appContext.dataStore.edit { it.remove(favoritesKey) }
    }

    suspend fun isFavorite(
        id: String,
        type: String,
    ): Boolean = currentFavorites().any { it.id == id && it.type == type }

    /** Returns true if [entry] is now a favorite, false if it was removed. */
    suspend fun toggleFavorite(entry: FavoriteEntry): Boolean {
        var nowFavorite = false
        appContext.dataStore.edit { prefs ->
            val current = decodeList<FavoriteEntry>(prefs[favoritesKey])
            val exists = current.any { it.id == entry.id && it.type == entry.type }
            val next =
                if (exists) {
                    nowFavorite = false
                    current.filterNot { it.id == entry.id && it.type == entry.type }
                } else {
                    nowFavorite = true
                    (listOf(entry.copy(updatedAt = System.currentTimeMillis())) + current)
                        .sortedByDescending { it.updatedAt }
                        .take(MAX_FAVORITES)
                }
            prefs[favoritesKey] = json.encodeToString(next)
        }
        return nowFavorite
    }

    suspend fun saveProgress(entry: HistoryEntry) {
        // Ignore near-end / near-start noise.
        if (entry.durationMs > 0 && entry.positionMs > entry.durationMs - 10_000) return
        if (entry.positionMs < 5_000) return
        appContext.dataStore.edit { prefs ->
            val current = decodeList<HistoryEntry>(prefs[historyKey])
            val next =
                (
                    listOf(entry.copy(updatedAt = System.currentTimeMillis())) +
                        current.filterNot { it.key == entry.key }
                ).sortedByDescending { it.updatedAt }
                    .take(MAX_HISTORY)
            prefs[historyKey] = json.encodeToString(next)
        }
    }

    suspend fun progressFor(
        id: String,
        type: String,
        season: Int,
        episode: Int,
    ): HistoryEntry? = currentHistory().firstOrNull { it.id == id && it.type == type && it.season == season && it.episode == episode }

    suspend fun removeHistory(entryKey: String) {
        appContext.dataStore.edit { prefs ->
            val current = decodeList<HistoryEntry>(prefs[historyKey])
            prefs[historyKey] = json.encodeToString(current.filterNot { it.key == entryKey })
        }
    }

    suspend fun clearHistory() {
        appContext.dataStore.edit { it.remove(historyKey) }
    }

    private suspend fun currentFavorites(): List<FavoriteEntry> = decodeList(appContext.dataStore.data.first()[favoritesKey])

    private suspend fun currentHistory(): List<HistoryEntry> = decodeList(appContext.dataStore.data.first()[historyKey])

    private inline fun <reified T> decodeList(raw: String?): List<T> =
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<T>>(raw) }.getOrDefault(emptyList())
        }

    private fun emptyPreferences(): Preferences =
        androidx.datastore.preferences.core
            .emptyPreferences()

    private companion object {
        const val MAX_FAVORITES = 200
        const val MAX_HISTORY = 60
    }
}
