package com.codeoxy.kicktv.data.playback

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * Where the viewer left off in a past broadcast, kept locally like
 * favourites. Nothing is sent anywhere; Kick has no watch history to sync
 * with and this app has no account.
 *
 * Deliberately narrow about what is worth remembering, because the wrong
 * resume is more annoying than none: a three-hour broadcast picked up in the
 * middle is the case this exists for, and a clip, a short VOD, the first
 * half-minute or the last stretch before the end all start from the top.
 */
class PlaybackPositionsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
) {
    /**
     * Every stored position, updating as they are written.
     *
     * A flow rather than a one-off read because the profile screen outlives
     * the player it launches: it stays on the back stack while a recording
     * plays and is not reloaded on the way back, so a value read once at
     * load time would still say "not started" about the thing just watched.
     */
    val positions: Flow<Map<String, Long>> = dataStore.data.map { prefs ->
        prefs[POSITIONS]?.let { raw ->
            runCatching { json.decodeFromString(SERIALIZER, raw) }.getOrNull()
        } ?: emptyMap()
    }

    /** Milliseconds to resume from, or 0 for "start at the beginning". */
    suspend fun positionFor(id: String): Long = positions()[id] ?: 0L

    suspend fun remember(id: String, positionMs: Long, durationMs: Long) {
        if (!isWorthRemembering(positionMs, durationMs)) {
            forget(id)
            return
        }
        edit { current ->
            // Re-inserted so it counts as the most recent; the map is ordered
            // by insertion and the oldest entries are what get dropped.
            (current - id) + (id to positionMs)
        }
    }

    suspend fun forget(id: String) {
        edit { it - id }
    }

    private suspend fun positions(): Map<String, Long> {
        val raw = dataStore.data.first()[POSITIONS] ?: return emptyMap()
        return runCatching { json.decodeFromString(SERIALIZER, raw) }.getOrDefault(emptyMap())
    }

    private suspend fun edit(transform: (Map<String, Long>) -> Map<String, Long>) {
        dataStore.edit { prefs ->
            val current = prefs[POSITIONS]
                ?.let { runCatching { json.decodeFromString(SERIALIZER, it) }.getOrNull() }
                ?: emptyMap()
            val updated = transform(current).entries
                .toList()
                .takeLast(MAX_REMEMBERED)
                .associate { it.key to it.value }
            prefs[POSITIONS] = json.encodeToString(SERIALIZER, updated)
        }
    }

    private companion object {
        val POSITIONS = stringPreferencesKey("playback_positions")
        val SERIALIZER = MapSerializer(String.serializer(), Long.serializer())

        // Enough history to cover what anyone is part-way through, small
        // enough that the whole map is cheap to read and rewrite.
        const val MAX_REMEMBERED = 50
    }
}

/**
 * A position is worth keeping only when resuming from it would actually save
 * the viewer something and not rob them of an ending.
 */
internal fun isWorthRemembering(positionMs: Long, durationMs: Long): Boolean {
    if (durationMs < MIN_DURATION_MS) return false
    if (positionMs < MIN_POSITION_MS) return false
    return positionMs < durationMs - END_MARGIN_MS
}

// Clips and short recordings restart instead: five minutes in, "carry on
// where you were" is a courtesy; thirty seconds in it is a nuisance.
private const val MIN_DURATION_MS = 5 * 60_000L
private const val MIN_POSITION_MS = 30_000L

// Close enough to the end counts as finished.
private const val END_MARGIN_MS = 60_000L
