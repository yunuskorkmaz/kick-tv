package com.codeoxy.kicktv.network

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

private const val TOKEN = "github_pat_test"

class GitHubAuthInterceptorTest {

    private val server = MockWebServer()
    private val client = OkHttpClient.Builder()
        .addInterceptor(gitHubAuthInterceptor(TOKEN, hosts = setOf("localhost")))
        .build()

    private val otherHostClient = OkHttpClient.Builder()
        .addInterceptor(gitHubAuthInterceptor(TOKEN))
        .build()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.shutdown()

    private fun get(path: String = "/repos/x/y/releases/latest") =
        client.newCall(Request.Builder().url(server.url(path)).build()).execute()

    @Test
    fun `a request to another host carries no credential`() {
        // Kick's endpoints are in exactly this position: they must never see
        // this token.
        server.enqueue(MockResponse().setResponseCode(200))

        otherHostClient.newCall(Request.Builder().url(server.url("/api/v1/channels/x")).build())
            .execute()
            .close()

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `the token rides along on GitHub's own requests`() {
        server.enqueue(MockResponse().setResponseCode(200))

        get().close()

        assertEquals("Bearer $TOKEN", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `a refused token is dropped and the request tried again anonymously`() {
        // What a dead token looks like: GitHub rejects it outright rather
        // than serving what is public.
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        val response = get()

        assertEquals(200, response.code)
        response.close()
        assertEquals("Bearer $TOKEN", server.takeRequest().getHeader("Authorization"))
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `any other answer is returned as it came`() {
        server.enqueue(MockResponse().setResponseCode(404))

        val response = get()

        assertEquals(404, response.code)
        response.close()
        assertEquals(1, server.requestCount)
    }
}
