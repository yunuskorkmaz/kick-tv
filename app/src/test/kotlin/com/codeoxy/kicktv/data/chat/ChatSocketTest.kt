package com.codeoxy.kicktv.data.chat

import com.codeoxy.kicktv.network.KickWebApi
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.TimeUnit

/**
 * Drives ChatRepository's socket against a MockWebServer standing in for
 * Pusher. Covers the handshake behaviour that couldn't be verified against
 * a live chatroom: the subscribe frame, the ping/pong keepalive (without
 * which Pusher drops the connection after ~120s), and message delivery.
 */
class ChatSocketTest {

    private lateinit var server: MockWebServer
    private val framesFromClient = LinkedBlockingDeque<String>()
    private val serverSockets = LinkedBlockingDeque<WebSocket>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    serverSockets.put(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    framesFromClient.put(text)
                }
            }),
        )
        server.start()
    }

    @After
    fun tearDown() {
        serverSockets.forEach { runCatching { it.close(1000, null) } }
        // MockWebServer throws "Gave up waiting for queue to shut down" when
        // a WebSocket upgrade connection is still winding down. The test's
        // assertions have already run at this point, so a slow teardown
        // must not fail the run.
        runCatching { server.shutdown() }
    }

    private fun repository() = ChatRepository(
        webApi = mockk<KickWebApi>(),
        okHttpClient = OkHttpClient(),
        json = Json { ignoreUnknownKeys = true; coerceInputValues = true },
        socketUrl = server.url("/app/key").toString().replace("http://", "ws://"),
    )

    @Test
    fun `subscribes to the chatroom, answers pings, and emits chat messages`() {
        val collected = LinkedBlockingDeque<ChatMessage>()
        val scope = CoroutineScope(Dispatchers.IO)
        val job = scope.launch {
            repository().messages(668).collect { collected.put(it) }
        }

        try {
            val subscribe = framesFromClient.poll(5, TimeUnit.SECONDS)
            assertTrue("expected a subscribe frame, got: $subscribe", subscribe!!.contains("pusher:subscribe"))
            assertTrue("subscribe must target the chatroom channel", subscribe.contains("chatrooms.668.v2"))

            val socket = serverSockets.poll(5, TimeUnit.SECONDS)!!

            // Pusher pings an idle connection and closes it if nothing pongs
            // back; a read-only client sends nothing else, so this keepalive
            // is the only thing holding the socket open.
            socket.send("""{"event":"pusher:ping","data":"{}"}""")
            val pong = framesFromClient.poll(5, TimeUnit.SECONDS)
            assertTrue("expected a pong reply, got: $pong", pong!!.contains("pusher:pong"))

            socket.send(CHAT_FRAME)

            val message = collected.poll(5, TimeUnit.SECONDS)
            assertEquals("m1", message?.id)
            assertEquals("elraenn", message?.username)
            assertEquals("selam", message?.content)
        } finally {
            // Block until the flow's awaitClose has actually closed the
            // client socket, so the server can shut down cleanly.
            runBlocking { job.cancelAndJoin() }
        }
    }
}

// Pusher double-encodes: `data` is a JSON string, not an object.
private val CHAT_FRAME =
    "{\"event\":\"App\\\\Events\\\\ChatMessageEvent\",\"channel\":\"chatrooms.668.v2\"," +
        "\"data\":\"{\\\"id\\\":\\\"m1\\\",\\\"content\\\":\\\"selam\\\"," +
        "\\\"sender\\\":{\\\"id\\\":1,\\\"username\\\":\\\"elraenn\\\"}}\"}"
