package com.codeoxy.kicktv.network

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

/**
 * Asserts the URLs Retrofit actually builds. The repository tests mock
 * KickWebApi wholesale, so they keep passing even if an endpoint points at
 * the wrong path — which is exactly how the category grid shipped showing
 * Home's unfiltered feed.
 */
class KickWebApiRequestTest {

    private lateinit var server: MockWebServer
    private lateinit var api: KickWebApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(KickWebApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun enqueueEmptyPage() {
        server.enqueue(
            MockResponse()
                .setBody("""{"current_page":1,"data":[],"next_page_url":null}""")
                .setHeader("Content-Type", "application/json"),
        )
    }

    @Test
    fun `the home feed uses the featured endpoint`() = runTest {
        enqueueEmptyPage()

        api.getFeaturedLivestreams(lang = "tr", page = 1)

        assertEquals("/stream/featured-livestreams/tr?page=1", server.takeRequest().path)
    }

    @Test
    fun `subcategories come from the paginated v1 list`() = runTest {
        server.enqueue(
            MockResponse()
                .setBody("""{"current_page":1,"data":[],"next_page_url":null}""")
                .setHeader("Content-Type", "application/json"),
        )

        api.getSubcategories(page = 3)

        assertEquals("/api/v1/subcategories?page=3", server.takeRequest().path)
    }

    @Test
    fun `featured feed avatar accepts camelCase profilePic`() = runTest {
        server.enqueue(
            MockResponse()
                .setBody(
                    """
                    {"current_page":1,"data":[{
                      "slug":"elraenn",
                      "session_title":"live",
                      "viewer_count":10,
                      "channel":{"slug":"elraenn","user":{"username":"elraenn","profilePic":"https://img/a.jpg"}}
                    }],"next_page_url":null}
                    """.trimIndent(),
                )
                .setHeader("Content-Type", "application/json"),
        )

        val page = api.getFeaturedLivestreams()

        assertEquals("https://img/a.jpg", page.data.first().channel?.user?.avatarUrl)
    }

    @Test
    fun `featured feed avatar accepts lowercase profilepic`() = runTest {
        server.enqueue(
            MockResponse()
                .setBody(
                    """
                    {"current_page":1,"data":[{
                      "slug":"elraenn",
                      "session_title":"live",
                      "viewer_count":10,
                      "channel":{"slug":"elraenn","user":{"username":"elraenn","profilepic":"https://img/c.jpg"}}
                    }],"next_page_url":null}
                    """.trimIndent(),
                )
                .setHeader("Content-Type", "application/json"),
        )

        val page = api.getFeaturedLivestreams()

        assertEquals("https://img/c.jpg", page.data.first().channel?.user?.avatarUrl)
    }

    @Test
    fun `channel detail avatar still accepts snake_case profile_pic`() = runTest {
        server.enqueue(
            MockResponse()
                .setBody(
                    """
                    {"current_page":1,"data":[{
                      "slug":"elraenn",
                      "session_title":"live",
                      "viewer_count":10,
                      "channel":{"slug":"elraenn","user":{"username":"elraenn","profile_pic":"https://img/b.jpg"}}
                    }],"next_page_url":null}
                    """.trimIndent(),
                )
                .setHeader("Content-Type", "application/json"),
        )

        val page = api.getFeaturedLivestreams()

        assertEquals("https://img/b.jpg", page.data.first().channel?.user?.avatarUrl)
    }
}
