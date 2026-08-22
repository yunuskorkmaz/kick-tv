package com.codeoxy.kicktv.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.codeoxy.kicktv.data.update.DEFAULT_UPDATE_SERVER_URL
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

/**
 * Ceiling for the video track the player is allowed to pick.
 *
 * A ceiling, never a floor: 0004 removed a minimum video size because it
 * took away ABR's only way to cope with a slow network. This does the
 * opposite — it keeps a weak box from being handed 1080p it cannot decode,
 * while everything below the cap stays available.
 */
enum class MaxVideoQuality(val maxHeight: Int?) {
    AUTO(null),
    P1080(1080),
    P720(720),
    P480(480),
}

data class Settings(
    val chatEnabledByDefault: Boolean = true,
    val favoritesSortOrder: FavoritesSortOrder = FavoritesSortOrder.LIVE_FIRST,
    val chatDisplayMode: ChatDisplayMode = ChatDisplayMode.OVERLAY,
    val maxVideoQuality: MaxVideoQuality = MaxVideoQuality.AUTO,
    /**
     * Kept apart from the sync server address on purpose: someone who runs
     * their own Worker for privacy should not lose the ability to update by
     * doing so.
     */
    val updateServerUrl: String = DEFAULT_UPDATE_SERVER_URL,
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
            maxVideoQuality = prefs[MAX_VIDEO_QUALITY]
                ?.let { runCatching { MaxVideoQuality.valueOf(it) }.getOrNull() }
                ?: MaxVideoQuality.AUTO,
            updateServerUrl = prefs[UPDATE_SERVER_URL] ?: DEFAULT_UPDATE_SERVER_URL,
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

    suspend fun setMaxVideoQuality(quality: MaxVideoQuality) {
        dataStore.edit { it[MAX_VIDEO_QUALITY] = quality.name }
    }

    suspend fun setUpdateServerUrl(url: String) {
        dataStore.edit { prefs ->
            if (url.isBlank()) prefs.remove(UPDATE_SERVER_URL) else prefs[UPDATE_SERVER_URL] = url.trim()
        }
    }

    private companion object {
        val CHAT_ENABLED_BY_DEFAULT = booleanPreferencesKey("chat_enabled_by_default")
        val FAVORITES_SORT_ORDER = stringPreferencesKey("favorites_sort_order")
        val CHAT_DISPLAY_MODE = stringPreferencesKey("chat_display_mode")
        val MAX_VIDEO_QUALITY = stringPreferencesKey("max_video_quality")
        val UPDATE_SERVER_URL = stringPreferencesKey("update_server_url")
    }
}
