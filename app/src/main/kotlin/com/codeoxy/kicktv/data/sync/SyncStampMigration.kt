package com.codeoxy.kicktv.data.sync

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.codeoxy.kicktv.data.favorites.decodeFavorite
import com.codeoxy.kicktv.data.favorites.encodeFavorite
import com.codeoxy.kicktv.data.playback.PlaybackPosition
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Gives the records written before there was any sync the one thing they are
 * missing: a time they were last written.
 *
 * It matters that this is a stamp and not a default of zero. Zero means "the
 * beginning of time", which is exactly the wrong answer at the first merge —
 * every favourite the viewer has ever added would lose to whatever the other
 * TV happened to hold. Stamping them at first launch says what is actually
 * true: this is the copy in front of us and we have nothing older to compare
 * it with.
 *
 * Playback positions additionally change shape here, from a bare
 * `slug -> milliseconds` map to records, so the old form is read with the old
 * serializer and written back in the new one.
 *
 * Runs through DataStore's own migration hook, so it happens once, before the
 * first read, and never races a write.
 */
class SyncStampMigration(
    private val json: Json,
    private val now: () -> Long = System::currentTimeMillis,
) : DataMigration<Preferences> {

    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        unstampedFavorites(currentData) || legacyPositions(currentData) != null

    override suspend fun migrate(currentData: Preferences): Preferences {
        val stamp = now()
        val migrated = currentData.toMutablePreferences()

        if (unstampedFavorites(currentData)) {
            migrated[FAVORITES] = (currentData[FAVORITES] ?: emptySet())
                .mapNotNull { decodeFavorite(it) }
                .map { if (it.updatedAt == 0L) it.copy(updatedAt = stamp) else it }
                .map(::encodeFavorite)
                .toSet()
        }

        legacyPositions(currentData)?.let { legacy ->
            migrated[POSITIONS] = json.encodeToString(
                MapSerializer(String.serializer(), PlaybackPosition.serializer()),
                legacy.mapValues { (_, positionMs) ->
                    PlaybackPosition(positionMs, updatedAt = stamp)
                },
            )
        }

        return migrated
    }

    override suspend fun cleanUp() = Unit

    private fun unstampedFavorites(prefs: Preferences): Boolean =
        (prefs[FAVORITES] ?: emptySet()).any { decodeFavorite(it)?.updatedAt == 0L }

    /**
     * The old `slug -> milliseconds` map, or null when the stored value is
     * already in the new shape (or is not readable at all, in which case
     * there is nothing to carry forward).
     */
    private fun legacyPositions(prefs: Preferences): Map<String, Long>? {
        val raw = prefs[POSITIONS] ?: return null
        return runCatching {
            json.decodeFromString(MapSerializer(String.serializer(), Long.serializer()), raw)
        }.getOrNull()
    }

    private companion object {
        val FAVORITES = stringSetPreferencesKey("favorite_channels")
        val POSITIONS = stringPreferencesKey("playback_positions")
    }
}
