package com.codeoxy.kicktv.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.data.chat.ChatMessage
import com.codeoxy.kicktv.data.chat.MessagePart
import com.codeoxy.kicktv.data.chat.splitIntoParts

val CHAT_PANEL_WIDTH = 280.dp

/**
 * Read-only chat overlay. Not focusable: it's a passive feed, and making it
 * D-pad focusable would only add a dead stop between the video and the
 * player overlay's controls.
 */
@Composable
fun ChatPanel(
    isVisible: Boolean,
    messages: List<ChatMessage>,
    emoteUrlsByName: Map<String, String>,
    // Null while the chatroom lookup is still in flight.
    isChatAvailable: Boolean?,
    modifier: Modifier = Modifier,
) {
    if (!isVisible) return

    val listState = rememberLazyListState()
    // Keyed on the newest message's identity, not the list size: once the
    // list hits its cap the size stops changing, and a size-keyed effect
    // would stop firing and leave the panel frozen mid-history. Plain
    // scrollToItem rather than animated — on a busy channel each new
    // message would cancel the previous animation anyway, and the
    // animation frames aren't free on a low-RAM box.
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(CHAT_PANEL_WIDTH)
            .background(Color.Black.copy(alpha = 0.75f)),
    ) {
        if (messages.isEmpty()) {
            Text(
                // Two different silences: a channel whose chat is switched
                // off will never have messages, and saying "connecting" about
                // it is just wrong.
                if (isChatAvailable == false) "Bu kanalda sohbet kapalı" else "Sohbete bağlanılıyor...",
                color = KickColors.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    ChatMessageRow(message = message, emoteUrlsByName = emoteUrlsByName)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatMessageRow(message: ChatMessage, emoteUrlsByName: Map<String, String>) {
    // A message's text never changes, so the regex scan belongs to the id,
    // not to the recomposition. Without this every visible row re-parses
    // itself each time the panel publishes a new batch.
    val parts = remember(message.id, emoteUrlsByName) {
        splitIntoParts(message.content, emoteUrlsByName)
    }
    // Emotes render as images, so the message can't be a single Text —
    // FlowRow keeps words and emotes on the same wrapped lines.
    FlowRow(verticalArrangement = Arrangement.Center) {
        Text(
            "${message.username}: ",
            color = message.senderColor(),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        parts.forEach { part ->
            when (part) {
                is MessagePart.Text -> Text(
                    part.text,
                    color = KickColors.TextPrimary,
                    fontSize = 13.sp,
                )
                is MessagePart.Emote -> AsyncImage(
                    model = part.imageUrl,
                    contentDescription = part.name,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private fun ChatMessage.senderColor(): Color =
    colorHex?.let { hex ->
        runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull()
    } ?: KickColors.Accent
