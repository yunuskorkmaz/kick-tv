package com.codeoxy.kicktv.data.sync

import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.playback.PlaybackPositionsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import okio.Buffer

private const val HOUR_MS = 60 * 60_000L

class SyncRepositoryTest {

    private val server = MockWebServer()
    private val json = Json
    private val store = FakePreferencesDataStore()

    private var now = 1_000L
    private val space = SpaceRepository(store)
    private val favorites = FavoritesRepository(store) { now }
    private val positions = PlaybackPositionsRepository(store, json) { now }
    private val deviceIds = DeviceIdRepository(store) { "this-tv" }

    // Two bits instead of twenty: the server is a fake here, and mining the
    // real thing would cost the suite a second per test for nothing.
    private val repo = SyncRepository(
        space, SyncApi(OkHttpClient()), favorites, positions, deviceIds, json, powBits = 2,
    )

    private val baseUrl: String get() = server.url("/").toString().trimEnd('/')

    @After
    fun tearDown() = server.shutdown()

    private suspend fun joinSpace(): SpaceCrypto {
        space.setServerUrl(baseUrl)
        return space.create()
    }

    /** A blob as the other TV would have left it. */
    private fun blobOf(crypto: SpaceCrypto, payload: SyncPayload): Buffer =
        Buffer().write(crypto.encrypt(json.encodeToString(SyncPayload.serializer(), payload).toByteArray()))

    @Test
    fun `with no space, nothing reaches the network`() = runTest {
        assertEquals(SyncOutcome.OFF, repo.sync())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `the first TV creates the space and pays the proof of work`() = runTest {
        joinSpace()
        favorites.toggle(FavoriteChannel("elraenn", "elraenn"))
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(201).setHeader("ETag", "\"1\""))

        assertEquals(SyncOutcome.SYNCED, repo.sync())

        server.takeRequest()
        val put = server.takeRequest()
        assertEquals("*", put.getHeader("If-Match"))
        assertTrue("a create carries proof of work", put.getHeader("X-Pow") != null)
        assertTrue("a write is signed", put.getHeader("X-Signature") != null)
    }

    @Test
    fun `what the other TV favourited turns up here`() = runTest {
        val crypto = joinSpace()
        val fromKitchen = SyncPayload(
            writtenBy = "kitchen-tv",
            favorites = mapOf(
                "sofia" to com.codeoxy.kicktv.data.favorites.StoredFavorite(
                    slug = "sofia", username = "sofia", updatedAt = 5_000L,
                ),
            ),
            positions = mapOf("v1" to com.codeoxy.kicktv.data.playback.PlaybackPosition(20 * 60_000L, 5_000L)),
        )
        server.enqueue(MockResponse().setResponseCode(200).setHeader("ETag", "\"7\"").setBody(blobOf(crypto, fromKitchen)))
        server.enqueue(MockResponse().setResponseCode(200).setHeader("ETag", "\"8\""))

        repo.sync()

        assertEquals(listOf("sofia"), favorites.favorites.first().map { it.slug })
        assertEquals(20 * 60_000L, positions.positionFor("v1"))
    }

    @Test
    fun `a TV that has nothing new to say does not write`() = runTest {
        joinSpace()
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(201).setHeader("ETag", "\"1\""))
        repo.sync()
        val afterFirst = server.requestCount

        server.enqueue(MockResponse().setResponseCode(304))
        assertEquals(SyncOutcome.UP_TO_DATE, repo.sync())
        assertEquals("only the read", afterFirst + 1, server.requestCount)
    }

    @Test
    fun `losing the race means merging and writing again, not losing the write`() = runTest {
        val crypto = joinSpace()
        favorites.toggle(FavoriteChannel("elraenn", "elraenn"))

        val kitchen = SyncPayload(
            writtenBy = "kitchen-tv",
            favorites = mapOf(
                "sofia" to com.codeoxy.kicktv.data.favorites.StoredFavorite(
                    slug = "sofia", username = "sofia", updatedAt = 900L,
                ),
            ),
        )
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(409))
        server.enqueue(MockResponse().setResponseCode(200).setHeader("ETag", "\"4\"").setBody(blobOf(crypto, kitchen)))
        server.enqueue(MockResponse().setResponseCode(200).setHeader("ETag", "\"5\""))

        assertEquals(SyncOutcome.SYNCED, repo.sync())

        // Both TVs' favourites survived the collision.
        assertEquals(setOf("elraenn", "sofia"), favorites.favoriteSlugs.first())
    }

    @Test
    fun `a server that is not there changes nothing here`() = runTest {
        joinSpace()
        favorites.toggle(FavoriteChannel("elraenn", "elraenn"))
        server.enqueue(MockResponse().setResponseCode(500))

        assertEquals(SyncOutcome.FAILED, repo.sync())
        assertEquals(setOf("elraenn"), favorites.favoriteSlugs.first())
    }

    @Test
    fun `a blob from a newer client is left alone`() = runTest {
        val crypto = joinSpace()
        val newer = SyncPayload(version = 99, writtenBy = "kitchen-tv")
        server.enqueue(MockResponse().setResponseCode(200).setHeader("ETag", "\"2\"").setBody(blobOf(crypto, newer)))

        assertEquals(SyncOutcome.FAILED, repo.sync())
        // Nothing was written over it.
        assertEquals(1, server.requestCount)
    }
}
