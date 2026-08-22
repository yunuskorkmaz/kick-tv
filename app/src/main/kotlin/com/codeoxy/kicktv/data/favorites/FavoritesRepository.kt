package com.codeoxy.kicktv.data.favorites

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.codeoxy.kicktv.data.sync.SyncRecord
import com.codeoxy.kicktv.data.sync.mergeByLastWrite
import com.codeoxy.kicktv.data.sync.pruneTombstones
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
 * How a favourite is actually stored: the snapshot above plus the two fields
 * that let two TVs' lists be merged (see `SyncRecord`).
 *
 * The stored field names are unchanged from the version that had no
 * timestamps, so an existing entry still decodes — it arrives with
 * `updatedAt = 0`, which the DataStore migration stamps once on first
 * access.
 */
@Serializable
internal data class StoredFavorite(
    val slug: String,
    val username: String = "",
    val avatarUrl: String? = null,
    override val updatedAt: Long = 0L,
    override val deleted: Boolean = false,
) : SyncRecord {
    fun toChannel() = FavoriteChannel(slug, username, avatarUrl)
}

/**
 * Favorites in DataStore, keyed by slug. No Kick account integration — this
 * replaces the old Flutter app's SharedPreferences list (FollowersManage),
 * which stored the same kind of channel snapshot.
 *
 * Opt-in sync across the viewer's own TVs is built on top of this store
 * rather than replacing it: everything here still works, unchanged, with the
 * network switched off.
 */
class FavoritesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val stored: Flow<List<StoredFavorite>> =
        dataStore.data.map { prefs ->
            (prefs[FAVORITES] ?: emptySet()).mapNotNull(::decodeFavorite)
        }

    /**
     * Removed channels stay in the store as tombstones, so they are filtered
     * out here rather than being absent. Nothing above this line ever sees
     * one.
     */
    val favorites: Flow<List<FavoriteChannel>> =
        stored.map { entries ->
            entries.filterNot { it.deleted }.map { it.toChannel() }
        }

    val favoriteSlugs: Flow<Set<String>> =
        favorites.map { list -> list.map { it.slug }.toSet() }

    suspend fun toggle(channel: FavoriteChannel) {
        val stamp = now()
        edit { current ->
            val existing = current[channel.slug]
            if (existing != null && !existing.deleted) {
                current + (channel.slug to existing.copy(updatedAt = stamp, deleted = true))
            } else {
                current + (
                    channel.slug to StoredFavorite(
                        slug = channel.slug,
                        username = channel.username,
                        avatarUrl = channel.avatarUrl,
                        updatedAt = stamp,
                    )
                    )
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
        val stamp = now()
        edit { current ->
            val existing = current[slug] ?: return@edit current
            current + (slug to existing.copy(updatedAt = stamp, deleted = true))
        }
    }

    /** The records as stored, tombstones and all — only sync has any use for these. */
    internal suspend fun records(): Map<String, StoredFavorite> =
        (dataStore.data.first()[FAVORITES] ?: emptySet())
            .mapNotNull(::decodeFavorite)
            .associateBy { it.slug }

    /**
     * Throws this TV's list away, tombstones included, for the viewer who
     * joins a space and asks for the space's copy rather than this one's.
     */
    internal suspend fun clearAll() {
        dataStore.edit { prefs -> prefs[FAVORITES] = emptySet() }
    }

    /** Folds another TV's copy in, newest write per channel winning. */
    internal suspend fun merge(incoming: Map<String, StoredFavorite>) {
        edit { current -> mergeByLastWrite(current, incoming) }
    }

    private suspend fun edit(transform: (Map<String, StoredFavorite>) -> Map<String, StoredFavorite>) {
        dataStore.edit { prefs ->
            val current = (prefs[FAVORITES] ?: emptySet())
                .mapNotNull(::decodeFavorite)
                .associateBy { it.slug }
            val updated = pruneTombstones(transform(current), now())
            prefs[FAVORITES] = updated.values.map(::encodeFavorite).toSet()
        }
    }

    private companion object {
        val FAVORITES = stringSetPreferencesKey("favorite_channels")
    }
}

internal fun decodeFavorite(raw: String): StoredFavorite? =
    runCatching { Json.decodeFromString(StoredFavorite.serializer(), raw) }.getOrNull()

internal fun encodeFavorite(favorite: StoredFavorite): String =
    Json.encodeToString(StoredFavorite.serializer(), favorite)
