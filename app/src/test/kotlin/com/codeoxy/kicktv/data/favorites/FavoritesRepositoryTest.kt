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

    private val repo = FavoritesRepository(FakePreferencesDataStore())

    @Test
    fun `starts empty`() = runTest {
        assertEquals(emptySet<String>(), repo.favoriteSlugs.first())
    }

    @Test
    fun `toggle adds then removes a slug`() = runTest {
        repo.toggle("elraenn")
        assertEquals(setOf("elraenn"), repo.favoriteSlugs.first())

        repo.toggle("sofia")
        assertEquals(setOf("elraenn", "sofia"), repo.favoriteSlugs.first())

        repo.toggle("elraenn")
        assertEquals(setOf("sofia"), repo.favoriteSlugs.first())
    }
}
