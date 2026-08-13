package com.codeoxy.kicktv.data.chat

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ChatMessageDto
import com.codeoxy.kicktv.network.dto.EmoteDto
import com.codeoxy.kicktv.network.dto.PusherFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import javax.inject.Inject

data class ChatMessage(
    val id: String,
    val username: String,
    val colorHex: String?,
    val content: String,
)

/** A chat message split into plain text and emote pieces for rendering. */
sealed interface MessagePart {
    data class Text(val text: String) : MessagePart
    data class Emote(val name: String, val imageUrl: String) : MessagePart
}

private const val PUSHER_APP_KEY = "32cbd69e4b950bf97679"
private const val PUSHER_URL =
    "wss://ws-us2.pusher.com/app/$PUSHER_APP_KEY?protocol=7&client=js&version=7.6.0&flash=false"
private const val CHAT_MESSAGE_EVENT = "App\\Events\\ChatMessageEvent"
private const val PUSHER_PING_EVENT = "pusher:ping"
private const val PUSHER_PONG_FRAME = """{"event":"pusher:pong","data":"{}"}"""
private const val RECONNECT_DELAY_MS = 3_000L

// Kick renders every emote from this fixed CDN path; the emote payload's own
// `image` field is null in practice (verified live 2026-08-13).
private fun emoteImageUrl(id: Int) = "https://files.kick.com/emotes/$id/fullsize"

// Kick writes emotes into message text as [emote:1234:name].
private val EMOTE_PATTERN = Regex("""\[emote:(\d+):([^\]]*)]""")

class ChatRepository @Inject constructor(
    private val webApi: KickWebApi,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    // Overridable so the socket handshake can be tested against a local
    // server; production always uses Kick's public Pusher endpoint.
    private val socketUrl: String = PUSHER_URL,
) {
    /**
     * Returns null on failure — chat is optional overlay content; per the
     * design spec a failure hides it rather than surfacing an error.
     */
    suspend fun getChatroomId(channel: String): Int? = try {
        webApi.getChatroom(channel).chatroom?.id?.takeIf { it != 0 }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("ChatRepository", "Failed to load chatroom id for $channel", e)
        null
    }

    /**
     * Channel-specific plus global emotes, keyed by name for message
     * rendering. Empty map on failure — messages then just show the raw
     * emote text instead of images.
     */
    suspend fun getEmotes(channel: String): Map<String, String> = try {
        webApi.getChannelEmotes(channel)
            .flatMap { it.emotes }
            .toImageUrlsByName()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("ChatRepository", "Failed to load emotes for $channel", e)
        emptyMap()
    }

    /**
     * Live chat messages for a chatroom. The WebSocket opens when collection
     * starts and closes when it stops — the design spec ties the connection
     * to the player screen's lifetime to save battery and bandwidth. A
     * dropped connection retries quietly on a fixed delay.
     */
    fun messages(chatroomId: Int): Flow<ChatMessage> = callbackFlow {
        val request = Request.Builder().url(socketUrl).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val subscribe = """{"event":"pusher:subscribe","data":{"auth":"","channel":"chatrooms.$chatroomId.v2"}}"""
                webSocket.send(subscribe)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                // Pusher drops a connection that doesn't answer its ping
                // within activity_timeout (~120s), and a read-only chat
                // sends nothing else — so the pong is what keeps us alive.
                if (PUSHER_PING_EVENT in text) {
                    webSocket.send(PUSHER_PONG_FRAME)
                    return
                }
                parseChatMessage(text)?.let { trySend(it) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // Surface as a flow error so retryWhen below reconnects.
                close(t)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                // Also an error, not a normal completion: Pusher closes the
                // socket gracefully on its own timeouts, and completing the
                // flow here would leave chat permanently silent instead of
                // reconnecting.
                close(IOException("Chat socket closed: $code $reason"))
            }
        }
        val socket = okHttpClient.newWebSocket(request, listener)
        awaitClose { socket.close(1000, null) }
    }.retryWhen { cause, _ ->
        // Reconnect quietly, per the design spec — chat dropping out is not
        // worth an error UI over the stream.
        Log.w("ChatRepository", "Chat socket dropped, reconnecting", cause)
        delay(RECONNECT_DELAY_MS)
        true
    }

    // Internal rather than private so the frame-parsing contract can be
    // unit-tested — this is the one piece that couldn't be verified against
    // a live chatroom while writing it.
    internal fun parseChatMessage(raw: String): ChatMessage? {
        val frame = runCatching { json.decodeFromString<PusherFrame>(raw) }.getOrNull() ?: return null
        if (frame.event != CHAT_MESSAGE_EVENT) return null
        val payload = frame.data ?: return null
        // Pusher double-encodes: `data` is a JSON string, not an object.
        val message = runCatching { json.decodeFromString<ChatMessageDto>(payload) }.getOrNull() ?: return null
        val content = message.content ?: return null
        return ChatMessage(
            id = message.id ?: return null,
            username = message.sender?.username ?: return null,
            colorHex = message.sender?.identity?.color,
            content = content,
        )
    }
}

private fun List<EmoteDto>.toImageUrlsByName(): Map<String, String> =
    mapNotNull { emote ->
        val name = emote.name ?: return@mapNotNull null
        if (emote.id == 0) return@mapNotNull null
        name to emoteImageUrl(emote.id)
    }.toMap()

/**
 * Splits message text on Kick's `[emote:id:name]` markers so emotes render
 * as images. Unknown emotes fall back to their name as plain text.
 */
fun splitIntoParts(content: String, emoteUrlsByName: Map<String, String>): List<MessagePart> {
    val parts = mutableListOf<MessagePart>()
    var lastIndex = 0
    EMOTE_PATTERN.findAll(content).forEach { match ->
        if (match.range.first > lastIndex) {
            parts += MessagePart.Text(content.substring(lastIndex, match.range.first))
        }
        val id = match.groupValues[1].toIntOrNull()
        val name = match.groupValues[2]
        // The marker carries the id, so an emote works even if it wasn't in
        // the channel/global list we fetched.
        val url = id?.let { emoteImageUrl(it) } ?: emoteUrlsByName[name]
        parts += if (url != null) MessagePart.Emote(name = name, imageUrl = url) else MessagePart.Text(name)
        lastIndex = match.range.last + 1
    }
    if (lastIndex < content.length) {
        parts += MessagePart.Text(content.substring(lastIndex))
    }
    return parts
}
