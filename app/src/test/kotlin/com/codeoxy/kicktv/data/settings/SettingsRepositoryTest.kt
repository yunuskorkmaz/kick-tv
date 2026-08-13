package com.codeoxy.kicktv.data.settings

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

class SettingsRepositoryTest {

    private val repo = SettingsRepository(FakePreferencesDataStore())

    @Test
    fun `defaults to chat enabled and live-first sorting`() = runTest {
        val settings = repo.settings.first()

        assertEquals(true, settings.chatEnabledByDefault)
        assertEquals(FavoritesSortOrder.LIVE_FIRST, settings.favoritesSortOrder)
    }

    @Test
    fun `setChatEnabledByDefault persists the flag`() = runTest {
        repo.setChatEnabledByDefault(false)

        assertEquals(false, repo.settings.first().chatEnabledByDefault)
    }

    @Test
    fun `toggleChatEnabledByDefault flips the stored value`() = runTest {
        // Starts at the default of true, so the first toggle turns it off.
        repo.toggleChatEnabledByDefault()
        assertEquals(false, repo.settings.first().chatEnabledByDefault)

        repo.toggleChatEnabledByDefault()
        assertEquals(true, repo.settings.first().chatEnabledByDefault)
    }

    @Test
    fun `setFavoritesSortOrder persists the choice`() = runTest {
        repo.setFavoritesSortOrder(FavoritesSortOrder.ALPHABETICAL)

        assertEquals(FavoritesSortOrder.ALPHABETICAL, repo.settings.first().favoritesSortOrder)
    }
}
