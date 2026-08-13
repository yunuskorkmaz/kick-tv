package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

// Undocumented endpoints — every field nullable/defaulted so a shape change
// degrades to missing data instead of a crash.

/** GET emotes/{channel} — response is a list of emote sets (channel-specific + global). */
@Serializable
data class EmoteSetDto(
    val id: Int = 0,
    val name: String? = null,
    val emotes: List<EmoteDto> = emptyList(),
)

@Serializable
data class EmoteDto(
    val id: Int = 0,
    val name: String? = null,
)

/** GET api/v1/channels/{channel}/livestream — used for polling viewer count. */
@Serializable
data class LivestreamStatusResponse(
    val data: LivestreamStatusDto? = null,
)

/** GET api/v2/channels/{channel}/chatroom — chatroom id needed to join the Pusher channel. */
@Serializable
data class ChatroomDto(
    val id: Int = 0,
    val chatable_type: String? = null,
    val channel_id: Int = 0,
)
