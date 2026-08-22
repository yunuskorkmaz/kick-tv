package com.codeoxy.kicktv.data.playback

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.codeoxy.kicktv.data.sync.SyncRecord
import com.codeoxy.kicktv.data.sync.mergeByLastWrite
import com.codeoxy.kicktv.data.sync.pruneTombstones
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * How far into a recording the viewer got, and when that was last written.
 *
 * A finished recording keeps its entry as a tombstone rather than losing it:
 * the whole point of watching something to the end on one TV is that the
 * other one stops offering to resume it.
 */
@Serializable
data class PlaybackPosition(
    val positionMs: Long,
    override val updatedAt: Long,
    override val deleted: Boolean = false,
) : SyncRecord

/**
 * Where the viewer left off in a past broadcast, kept in DataStore like
 * favourites and shared across their own TVs by the opt-in sync
 * (`docs/decisions/0010-cihazlar-arasi-senkron.md`). Kick has no watch
 * history of its own to reconcile with, and this app has no account.
 *
 * Deliberately narrow about what is worth remembering, because the wrong
 * resume is more annoying than none: a three-hour broadcast picked up in the
 * middle is the case this exists for, and a clip, a short VOD, the first
 * half-minute or the last stretch before the end all start from the top.
 */
class PlaybackPositionsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /**
     * Every live position, updating as they are written.
     *
     * A flow rather than a one-off read because the profile screen outlives
     * the player it launches: it stays on the back stack while a recording
     * plays and is not reloaded on the way back, so a value read once at
     * load time would still say "not started" about the thing just watched.
     */
    val positions: Flow<Map<String, Long>> = dataStore.data.map { prefs ->
        decode(prefs[POSITIONS])
            .filterValues { !it.deleted }
            .mapValues { (_, record) -> record.positionMs }
    }

    /** Milliseconds to resume from, or 0 for "start at the beginning". */
    suspend fun positionFor(id: String): Long = positions.first()[id] ?: 0L

    suspend fun remember(id: String, positionMs: Long, durationMs: Long) {
        if (!isWorthRemembering(positionMs, durationMs)) {
            forget(id)
            return
        }
        val stamp = now()
        edit { current ->
            // Re-inserted rather than overwritten in place: the cap sorts by
            // when a position was written, and two writes inside the same
            // millisecond can only be told apart by the order they arrived.
            (current - id) + (id to PlaybackPosition(positionMs, updatedAt = stamp))
        }
    }

    /**
     * Marks a recording as finished with, leaving a tombstone behind. A
     * plain removal would be undone by the next merge with a TV that still
     * remembers the old position.
     */
    suspend fun forget(id: String) {
        val stamp = now()
        edit { current ->
            // Nothing to bury. `remember` routes every too-short clip and
            // every finished recording here, and a tombstone each would
            // quickly be most of what the store holds.
            val existing = current[id] ?: return@edit current
            if (existing.deleted) return@edit current
            current + (id to PlaybackPosition(0L, updatedAt = stamp, deleted = true))
        }
    }

    /** The records as stored, tombstones and all — only sync has any use for these. */
    internal suspend fun records(): Map<String, PlaybackPosition> = decode(dataStore.data.first()[POSITIONS])

    /** Throws this TV's positions away. See the favourites of the same name. */
    internal suspend fun clearAll() {
        dataStore.edit { prefs -> prefs.remove(POSITIONS) }
    }

    /** Folds another TV's copy in, newest write per recording winning. */
    internal suspend fun merge(incoming: Map<String, PlaybackPosition>) {
        edit { current -> mergeByLastWrite(current, incoming) }
    }

    private fun decode(raw: String?): Map<String, PlaybackPosition> {
        if (raw == null) return emptyMap()
        return runCatching { json.decodeFromString(SERIALIZER, raw) }.getOrDefault(emptyMap())
    }

    private suspend fun edit(
        transform: (Map<String, PlaybackPosition>) -> Map<String, PlaybackPosition>,
    ) {
        dataStore.edit { prefs ->
            val stamp = now()
            val transformed = pruneTombstones(transform(decode(prefs[POSITIONS])), stamp)

            // The cap applies to live positions only. Tombstones are tiny and
            // already expire on their own; letting a run of finished
            // recordings push out something half-watched would defeat the
            // point of keeping them.
            val (tombstones, live) = transformed.entries.partition { it.value.deleted }
            val keptLive = live
                .sortedBy { it.value.updatedAt }
                .takeLast(MAX_REMEMBERED)

            prefs[POSITIONS] = json.encodeToString(
                SERIALIZER,
                (keptLive + tombstones).associate { it.key to it.value },
            )
        }
    }

    private companion object {
        val POSITIONS = stringPreferencesKey("playback_positions")
        val SERIALIZER = MapSerializer(String.serializer(), PlaybackPosition.serializer())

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
