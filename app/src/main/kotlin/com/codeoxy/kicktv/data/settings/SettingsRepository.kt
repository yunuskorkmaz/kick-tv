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

data class Settings(
    val chatEnabledByDefault: Boolean = true,
    val favoritesSortOrder: FavoritesSortOrder = FavoritesSortOrder.LIVE_FIRST,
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
        )
    }

    suspend fun setChatEnabledByDefault(enabled: Boolean) {
        dataStore.edit { it[CHAT_ENABLED_BY_DEFAULT] = enabled }
    }

    suspend fun setFavoritesSortOrder(order: FavoritesSortOrder) {
        dataStore.edit { it[FAVORITES_SORT_ORDER] = order.name }
    }

    private companion object {
        val CHAT_ENABLED_BY_DEFAULT = booleanPreferencesKey("chat_enabled_by_default")
        val FAVORITES_SORT_ORDER = stringPreferencesKey("favorites_sort_order")
    }
}
