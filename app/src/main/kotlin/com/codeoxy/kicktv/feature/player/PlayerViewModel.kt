package com.codeoxy.kicktv.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.data.chat.ChatMessage
import com.codeoxy.kicktv.data.chat.ChatRepository
import com.codeoxy.kicktv.data.settings.ChatDisplayMode
import com.codeoxy.kicktv.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// Trimmed so a long session can't grow the list without bound on a low-RAM
// TV box; the overlay only ever shows the newest handful anyway.
private const val MAX_CHAT_MESSAGES = 150

@HiltViewModel
class PlayerViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    private val chatRepository: ChatRepository,
) : ViewModel() {

    // Chat overlay defaults to whatever the user set in Ayarlar; null while
    // the DataStore read is still in flight so the screen doesn't flash
    // "closed" before the real preference loads.
    val chatEnabledByDefault: StateFlow<Boolean?> = settingsRepository.settings
        .map { it.chatEnabledByDefault }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Starting mode for the chat panel; the player can switch modes from its
    // overlay without writing the change back to settings.
    val chatDisplayModeDefault: StateFlow<ChatDisplayMode?> = settingsRepository.settings
        .map { it.chatDisplayMode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _emoteUrlsByName = MutableStateFlow<Map<String, String>>(emptyMap())
    val emoteUrlsByName: StateFlow<Map<String, String>> = _emoteUrlsByName

    private var chatJob: Job? = null
    private var connectedSlug: String? = null

    /**
     * Opens the chat socket for this channel. Safe to call repeatedly for
     * the same slug — the existing connection is reused. A different slug
     * replaces the connection rather than leaving the old channel's chat
     * running.
     */
    fun connectChat(slug: String) {
        if (chatJob?.isActive == true && connectedSlug == slug) return
        disconnectChat()
        connectedSlug = slug
        chatJob = viewModelScope.launch {
            _emoteUrlsByName.value = chatRepository.getEmotes(slug)
            // No chatroom id means chat is unavailable for this channel —
            // the overlay just stays empty rather than erroring.
            val chatroomId = chatRepository.getChatroomId(slug) ?: return@launch
            chatRepository.messages(chatroomId)
                .onEach { message ->
                    _messages.value = (_messages.value + message).takeLast(MAX_CHAT_MESSAGES)
                }
                .launchIn(this)
        }
    }

    /** Closes the chat socket — called when the player screen goes away. */
    fun disconnectChat() {
        chatJob?.cancel()
        chatJob = null
        connectedSlug = null
        _messages.value = emptyList()
    }

    override fun onCleared() {
        super.onCleared()
        disconnectChat()
    }
}
