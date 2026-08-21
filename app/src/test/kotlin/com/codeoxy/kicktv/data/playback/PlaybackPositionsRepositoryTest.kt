package com.codeoxy.kicktv.data.playback

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

private class FakePreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val next = transform(state.value)
        state.value = next
        return next
    }
}

private const val HOUR_MS = 60 * 60_000L

class PlaybackPositionsRepositoryTest {

    private var now = 1_000L
    private val repo = PlaybackPositionsRepository(FakePreferencesDataStore(), Json) { now }

    @Test
    fun `nothing remembered means start at the beginning`() = runTest {
        assertEquals(0L, repo.positionFor("v1"))
    }

    @Test
    fun `remembers where a long recording was left`() = runTest {
        repo.remember("v1", positionMs = 20 * 60_000L, durationMs = 3 * HOUR_MS)

        assertEquals(20 * 60_000L, repo.positionFor("v1"))
    }

    @Test
    fun `a short recording is not worth resuming`() = runTest {
        // A clip or a two-minute highlight restarts instead.
        repo.remember("clip", positionMs = 60_000L, durationMs = 2 * 60_000L)

        assertEquals(0L, repo.positionFor("clip"))
    }

    @Test
    fun `the first half-minute is not worth resuming`() = runTest {
        repo.remember("v1", positionMs = 10_000L, durationMs = 3 * HOUR_MS)

        assertEquals(0L, repo.positionFor("v1"))
    }

    @Test
    fun `watching to the end clears an earlier position`() = runTest {
        repo.remember("v1", positionMs = HOUR_MS, durationMs = 3 * HOUR_MS)
        // Within the end margin — finished, as far as the next visit cares.
        repo.remember("v1", positionMs = 3 * HOUR_MS - 10_000L, durationMs = 3 * HOUR_MS)

        assertEquals(0L, repo.positionFor("v1"))
    }

    @Test
    fun `forget drops a single recording`() = runTest {
        repo.remember("v1", positionMs = HOUR_MS, durationMs = 3 * HOUR_MS)
        repo.forget("v1")

        assertEquals(0L, repo.positionFor("v1"))
    }

    @Test
    fun `only the fifty most recent recordings are kept`() = runTest {
        repeat(55) { index ->
            repo.remember("v$index", positionMs = HOUR_MS, durationMs = 3 * HOUR_MS)
        }

        // The oldest fell off the end; the newest are all still there.
        assertEquals(0L, repo.positionFor("v0"))
        assertEquals(0L, repo.positionFor("v4"))
        assertEquals(HOUR_MS, repo.positionFor("v5"))
        assertEquals(HOUR_MS, repo.positionFor("v54"))
    }

    @Test
    fun `re-watching an entry keeps it from being evicted as the oldest`() = runTest {
        repeat(50) { index ->
            repo.remember("v$index", positionMs = HOUR_MS, durationMs = 3 * HOUR_MS)
        }
        // Touched again, so it is the most recent rather than the first out.
        repo.remember("v0", positionMs = 2 * HOUR_MS, durationMs = 3 * HOUR_MS)
        repo.remember("new", positionMs = HOUR_MS, durationMs = 3 * HOUR_MS)

        assertEquals(2 * HOUR_MS, repo.positionFor("v0"))
        assertEquals(0L, repo.positionFor("v1"))
    }

    @Test
    fun `a finished recording stops being offered on the other TV too`() = runTest {
        repo.remember("v1", positionMs = 20 * 60_000L, durationMs = 3 * HOUR_MS)
        now = 2_000L
        repo.forget("v1")

        assertEquals(0L, repo.positionFor("v1"))
        assertEquals(emptyMap<String, Long>(), repo.positions.first())
    }

    @Test
    fun `nothing is buried for a recording that was never worth remembering`() = runTest {
        // Every clip routes through forget(); a tombstone each would soon be
        // most of what the store holds.
        repo.remember("clip", positionMs = 60_000L, durationMs = 2 * 60_000L)

        assertEquals(emptyMap<String, Long>(), repo.positions.first())
    }

    @Test
    fun `the oldest write is what gets dropped when the store is full`() = runTest {
        repeat(51) { i ->
            now = 1_000L + i
            repo.remember("v$i", positionMs = 20 * 60_000L, durationMs = 3 * HOUR_MS)
        }

        val kept = repo.positions.first()
        assertEquals(50, kept.size)
        assertEquals(false, kept.containsKey("v0"))
        assertEquals(true, kept.containsKey("v50"))
    }

    @Test
    fun `watching something again moves it out of the way of the cap`() = runTest {
        repo.remember("v0", positionMs = 20 * 60_000L, durationMs = 3 * HOUR_MS)
        repeat(50) { i ->
            now = 2_000L + i
            repo.remember("other$i", positionMs = 20 * 60_000L, durationMs = 3 * HOUR_MS)
        }
        // v0 would have fallen off, except it was picked up again last.
        now = 9_000L
        repo.remember("v0", positionMs = 40 * 60_000L, durationMs = 3 * HOUR_MS)

        assertEquals(40 * 60_000L, repo.positionFor("v0"))
    }
}
