package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

// Undocumented endpoints — every field nullable/defaulted so a shape change
// degrades to missing data instead of a crash.

/**
 * GET api/v1/{channel}/chatroom — verified live 2026-08-13. Carries the
 * chatroom id needed to join the Pusher channel, plus the channel's own
 * emote list.
 */
@Serializable
data class ChatroomResponse(
    val chatroom: ChatroomDto? = null,
    val emotes: List<EmoteDto> = emptyList(),
)

@Serializable
data class ChatroomDto(
    val id: Int = 0,
    val chatable_type: String? = null,
    val channel_id: Int = 0,
)

/**
 * GET emotes/{channel} — verified live 2026-08-13. A list whose first entry
 * is the channel itself (channel fields + its emotes) and whose remaining
 * entries are global sets ({name, id, emotes}). Both shapes are covered by
 * making every field optional.
 */
@Serializable
data class EmoteSetDto(
    val name: String? = null,
    val slug: String? = null,
    val emotes: List<EmoteDto> = emptyList(),
)

@Serializable
data class EmoteDto(
    val id: Int = 0,
    val name: String? = null,
    val subscribers_only: Boolean = false,
)

/** GET api/v1/channels/{channel}/livestream — needs auth, currently unused. */
@Serializable
data class LivestreamStatusResponse(
    val data: LivestreamStatusDto? = null,
)

/**
 * Pusher frame envelope. `data` is itself a JSON *string*, not an object —
 * Pusher double-encodes event payloads.
 */
@Serializable
data class PusherFrame(
    val event: String? = null,
    val channel: String? = null,
    val data: String? = null,
)

/** Payload of App\Events\ChatMessageEvent, once the outer string is decoded. */
@Serializable
data class ChatMessageDto(
    val id: String? = null,
    val content: String? = null,
    val type: String? = null,
    val sender: ChatSenderDto? = null,
)

@Serializable
data class ChatSenderDto(
    val id: Int = 0,
    val username: String? = null,
    val identity: ChatIdentityDto? = null,
)

@Serializable
data class ChatIdentityDto(
    val color: String? = null,
)
