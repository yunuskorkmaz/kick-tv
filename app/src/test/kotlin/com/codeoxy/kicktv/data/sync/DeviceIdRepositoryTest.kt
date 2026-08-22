package com.codeoxy.kicktv.data.sync

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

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
