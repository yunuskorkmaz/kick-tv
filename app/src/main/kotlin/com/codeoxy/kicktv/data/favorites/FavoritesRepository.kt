package com.codeoxy.kicktv.data.favorites

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Local-only favorites (channel slugs) in DataStore. No Kick account
 * integration — this replaces the old Flutter app's SharedPreferences list.
 */
class FavoritesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val favoriteSlugs: Flow<Set<String>> =
        dataStore.data.map { it[FAVORITE_SLUGS] ?: emptySet() }

    suspend fun toggle(slug: String) {
        dataStore.edit { prefs ->
            val current = prefs[FAVORITE_SLUGS] ?: emptySet()
            prefs[FAVORITE_SLUGS] = if (slug in current) current - slug else current + slug
        }
    }

    private companion object {
        val FAVORITE_SLUGS = stringSetPreferencesKey("favorite_slugs")
    }
}
