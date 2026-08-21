package com.codeoxy.kicktv.data.favorites

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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

class FavoritesRepositoryTest {

    private var now = 1_000L
    private val store = FakePreferencesDataStore()
    private val repo = FavoritesRepository(store) { now }

    private val elraenn = FavoriteChannel(slug = "elraenn", username = "elraenn", avatarUrl = "https://img/elraenn.jpg")
    private val sofia = FavoriteChannel(slug = "sofia", username = "sofia")

    @Test
    fun `starts empty`() = runTest {
        assertEquals(emptyList<FavoriteChannel>(), repo.favorites.first())
        assertEquals(emptySet<String>(), repo.favoriteSlugs.first())
    }

    @Test
    fun `toggle adds then removes a channel, round-tripping its display info`() = runTest {
        repo.toggle(elraenn)
        assertEquals(listOf(elraenn), repo.favorites.first())
        assertEquals(setOf("elraenn"), repo.favoriteSlugs.first())

        repo.toggle(sofia)
        assertEquals(setOf("elraenn", "sofia"), repo.favoriteSlugs.first())

        repo.toggle(elraenn)
        assertEquals(listOf(sofia), repo.favorites.first())
    }

    @Test
    fun `an un-favourited channel leaves a tombstone the list does not show`() = runTest {
        repo.toggle(elraenn)
        now = 2_000L
        repo.toggle(elraenn)

        assertEquals(emptyList<FavoriteChannel>(), repo.favorites.first())

        // The record is still there, marked deleted and stamped with the
        // removal — that is what stops the other TV re-adding it.
        val stored = store.data.first().asMap().values
            .filterIsInstance<Set<*>>()
            .single()
            .map { decodeFavorite(it as String) }
        assertEquals(listOf(StoredFavorite("elraenn", "elraenn", "https://img/elraenn.jpg", 2_000L, deleted = true)), stored)
    }

    @Test
    fun `favouriting again after removal brings the channel back`() = runTest {
        repo.toggle(elraenn)
        now = 2_000L
        repo.toggle(elraenn)
        now = 3_000L
        repo.toggle(elraenn)

        assertEquals(listOf(elraenn), repo.favorites.first())
        assertEquals(setOf("elraenn"), repo.favoriteSlugs.first())
    }

    @Test
    fun `remove by slug also leaves a tombstone`() = runTest {
        repo.toggle(elraenn)
        now = 2_000L
        repo.remove("elraenn")

        assertEquals(emptyList<FavoriteChannel>(), repo.favorites.first())
    }

    @Test
    fun `a tombstone is dropped once every TV has had time to see it`() = runTest {
        repo.toggle(elraenn)
        now = 2_000L
        repo.toggle(elraenn)

        // A hundred days later, writing anything sweeps it up.
        now = 100L * 24 * 60 * 60 * 1000
        repo.toggle(sofia)

        val entries = store.data.first().asMap().values.filterIsInstance<Set<*>>().single()
        assertEquals(1, entries.size)
        assertEquals("sofia", decodeFavorite(entries.single() as String)?.slug)
    }
}
