package com.codeoxy.kicktv.data.update

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.codeoxy.kicktv.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

class UpdateRepositoryTest {

    private val server = MockWebServer()
    private val settings = SettingsRepository(FakePreferencesDataStore())

    @After
    fun tearDown() = server.shutdown()

    private suspend fun repository(installed: String): UpdateRepository {
        settings.setUpdateServerUrl(server.url("/").toString().trimEnd('/'))
        return UpdateRepository(
            api = UpdateApi(OkHttpClient(), Json),
            settings = settings,
            installedVersionName = installed,
            // BuildConfig.DEBUG is true under unit test, and the default is
            // its inverse — so without this every test here would be
            // asserting against a build that declines to check at all.
            updatesSupported = true,
        )
    }

    private fun enqueueRelease(
        version: String,
        notes: String? = "Yeni: otomatik güncelleme",
        size: Long = 12_582_912,
    ) {
        val notesJson = notes?.let { "\"$it\"" } ?: "null"
        server.enqueue(
            MockResponse().setBody(
                """{"version":"$version","notes":$notesJson,"sizeBytes":$size,""" +
                    """"downloadUrl":"/v1/update/download/$version"}""",
            ),
        )
    }

    /**
     * The update on offer, or null when there is none — which is what nearly
     * every case here is about. Whether "none" means up to date or a failed
     * check is asserted separately, in the two tests that care.
     */
    private suspend fun UpdateRepository.offered(): AvailableUpdate? =
        (checkForUpdate() as? UpdateCheck.Available)?.update

    @Test
    fun `offers the release when it is newer than what is installed`() = runTest {
        enqueueRelease("v1.1.0")

        val update = repository(installed = "1.0.0").offered()

        assertEquals("1.1.0", update?.versionName)
        assertEquals("Yeni: otomatik güncelleme", update?.releaseNotes)
        assertEquals(12_582_912L, update?.sizeBytes)
    }

    @Test
    fun `the download address is made absolute against the configured server`() = runTest {
        enqueueRelease("v1.1.0")

        val update = repository(installed = "1.0.0").offered()

        // The installer is handed a URL, not a path plus the knowledge of
        // where the update server is.
        assertEquals(
            "${server.url("/").toString().trimEnd('/')}/v1/update/download/v1.1.0",
            update?.downloadUrl,
        )
    }

    @Test
    fun `no credential is sent — the token lives on the server now`() = runTest {
        enqueueRelease("v1.1.0")

        repository(installed = "1.0.0").offered()

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `offers nothing when the release matches the installed version`() = runTest {
        enqueueRelease("v1.0.0")

        assertNull(repository(installed = "1.0.0").offered())
    }

    @Test
    fun `offers nothing when the release is older than what is installed`() = runTest {
        enqueueRelease("v0.9.0")

        assertNull(repository(installed = "1.0.0").offered())
    }

    @Test
    fun `compares numerically so 1_10_0 beats 1_9_0`() = runTest {
        enqueueRelease("v1.10.0")

        assertEquals("1.10.0", repository(installed = "1.9.0").offered()?.versionName)
    }

    @Test
    fun `a failed check is reported as failed, not as being up to date`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))

        assertEquals(UpdateCheck.Failed, repository(installed = "1.0.0").checkForUpdate())
    }

    @Test
    fun `nothing newer is reported as up to date, not as a failure`() = runTest {
        enqueueRelease("v1.0.0")

        assertEquals(UpdateCheck.UpToDate, repository(installed = "1.0.0").checkForUpdate())
    }

    @Test
    fun `an unreadable version is not offered anyway`() = runTest {
        enqueueRelease("nightly")

        assertEquals(UpdateCheck.UpToDate, repository(installed = "1.0.0").checkForUpdate())
    }

    @Test
    fun `an installed version that cannot be parsed stops the check`() = runTest {
        enqueueRelease("v9.9.9")

        assertNull(repository(installed = "unknown").offered())
    }

    @Test
    fun `a build that cannot install a release does not ask for one`() = runTest {
        settings.setUpdateServerUrl(server.url("/").toString().trimEnd('/'))
        val repo = UpdateRepository(
            api = UpdateApi(OkHttpClient(), Json),
            settings = settings,
            installedVersionName = "1.0.0",
            updatesSupported = false,
        )

        assertEquals(UpdateCheck.NotForThisBuild, repo.checkForUpdate())
        // And says so without troubling the server.
        assertEquals(0, server.requestCount)
    }
}
