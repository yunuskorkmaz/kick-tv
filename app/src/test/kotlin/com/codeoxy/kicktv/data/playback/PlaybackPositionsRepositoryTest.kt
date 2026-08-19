package com.codeoxy.kicktv.data.playback

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.MutableStateFlow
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

    private val repo = PlaybackPositionsRepository(FakePreferencesDataStore(), Json)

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
}
