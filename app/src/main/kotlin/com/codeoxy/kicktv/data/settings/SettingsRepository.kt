package com.codeoxy.kicktv.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

enum class FavoritesSortOrder {
    /** Live channels first, then offline — both groups alphabetical. */
    LIVE_FIRST,
    ALPHABETICAL,
}

enum class ChatDisplayMode {
    /** Chat floats over the video, which stays full-screen. */
    OVERLAY,

    /** Video shrinks to the left, chat gets its own column — Twitch's theatre mode. */
    THEATRE,
}

data class Settings(
    val chatEnabledByDefault: Boolean = true,
    val favoritesSortOrder: FavoritesSortOrder = FavoritesSortOrder.LIVE_FIRST,
    val chatDisplayMode: ChatDisplayMode = ChatDisplayMode.OVERLAY,
)

class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<Settings> = dataStore.data.map { prefs ->
        Settings(
            chatEnabledByDefault = prefs[CHAT_ENABLED_BY_DEFAULT] ?: true,
            favoritesSortOrder = prefs[FAVORITES_SORT_ORDER]
                ?.let { runCatching { FavoritesSortOrder.valueOf(it) }.getOrNull() }
                ?: FavoritesSortOrder.LIVE_FIRST,
            chatDisplayMode = prefs[CHAT_DISPLAY_MODE]
                ?.let { runCatching { ChatDisplayMode.valueOf(it) }.getOrNull() }
                ?: ChatDisplayMode.OVERLAY,
        )
    }

    suspend fun setChatEnabledByDefault(enabled: Boolean) {
        dataStore.edit { it[CHAT_ENABLED_BY_DEFAULT] = enabled }
    }

    /**
     * Flips the stored value rather than a value the caller read earlier —
     * a press before the first DataStore emission would otherwise toggle
     * against the seeded default and write the wrong direction.
     */
    suspend fun toggleChatEnabledByDefault() {
        dataStore.edit { prefs ->
            prefs[CHAT_ENABLED_BY_DEFAULT] = !(prefs[CHAT_ENABLED_BY_DEFAULT] ?: true)
        }
    }

    suspend fun setFavoritesSortOrder(order: FavoritesSortOrder) {
        dataStore.edit { it[FAVORITES_SORT_ORDER] = order.name }
    }

    suspend fun setChatDisplayMode(mode: ChatDisplayMode) {
        dataStore.edit { it[CHAT_DISPLAY_MODE] = mode.name }
    }

    private companion object {
        val CHAT_ENABLED_BY_DEFAULT = booleanPreferencesKey("chat_enabled_by_default")
        val FAVORITES_SORT_ORDER = stringPreferencesKey("favorites_sort_order")
        val CHAT_DISPLAY_MODE = stringPreferencesKey("chat_display_mode")
    }
}
