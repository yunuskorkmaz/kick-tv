package com.codeoxy.kicktv.data.favorites

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * Locally cached display info for a favorited channel — enough to render
 * the Favorites list without a network round-trip. Live status is NOT part
 * of this snapshot: per the design spec, each channel's live status is
 * refreshed fresh on screen open, live grouped above offline.
 */
@Serializable
data class FavoriteChannel(
    val slug: String,
    val username: String,
    val avatarUrl: String? = null,
)

/**
 * Local-only favorites in DataStore, keyed by slug. No Kick account
 * integration — this replaces the old Flutter app's SharedPreferences list
 * (FollowersManage), which stored the same kind of channel snapshot.
 */
class FavoritesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val favorites: Flow<List<FavoriteChannel>> =
        dataStore.data.map { prefs ->
            (prefs[FAVORITES] ?: emptySet()).mapNotNull { decode(it) }
        }

    val favoriteSlugs: Flow<Set<String>> =
        favorites.map { list -> list.map { it.slug }.toSet() }

    suspend fun toggle(channel: FavoriteChannel) {
        dataStore.edit { prefs ->
            val current = prefs[FAVORITES] ?: emptySet()
            val existingEntry = current.firstOrNull { decode(it)?.slug == channel.slug }
            prefs[FAVORITES] = if (existingEntry != null) {
                current - existingEntry
            } else {
                current + Json.encodeToString(FavoriteChannel.serializer(), channel)
            }
        }
    }

    /**
     * Removes by slug, without a snapshot to match against. A channel that
     * was renamed or deleted can no longer be opened, so the profile screen's
     * favourite button is out of reach — this is the only way its entry can
     * be got rid of.
     */
    suspend fun remove(slug: String) {
        dataStore.edit { prefs ->
            val current = prefs[FAVORITES] ?: emptySet()
            prefs[FAVORITES] = current.filterNot { decode(it)?.slug == slug }.toSet()
        }
    }

    private fun decode(raw: String): FavoriteChannel? =
        runCatching { Json.decodeFromString(FavoriteChannel.serializer(), raw) }.getOrNull()

    private companion object {
        val FAVORITES = stringSetPreferencesKey("favorite_channels")
    }
}
