package com.codeoxy.kicktv.data.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.MutableStateFlow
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

class DeviceIdRepositoryTest {

    @Test
    fun `the id is generated once and then kept`() = runTest {
        var generated = 0
        val repo = DeviceIdRepository(FakePreferencesDataStore()) { "id-${generated++}" }

        val first = repo.deviceId()

        assertEquals("id-0", first)
        assertEquals(first, repo.deviceId())
        assertEquals(1, generated)
    }
}
