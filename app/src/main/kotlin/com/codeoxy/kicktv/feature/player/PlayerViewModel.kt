package com.codeoxy.kicktv.feature.player

import androidx.lifecycle.ViewModel
import androidx.media3.datasource.HttpDataSource
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.data.chat.ChatMessage
import com.codeoxy.kicktv.data.chat.ChatRepository
import com.codeoxy.kicktv.data.settings.ChatDisplayMode
import com.codeoxy.kicktv.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// The panel shows around twenty lines, and every publish copies the whole
// window. A window many times the visible height buys nothing but copying:
// this is a live chat, not a transcript to scroll back through.
private const val MAX_CHAT_MESSAGES = 60

// A busy channel produces messages faster than the screen redraws, and every
// publish costs a copy of the whole window plus a recomposition of the panel —
// all while the video decoder is working. Publishing on a cadence instead of
// per message keeps that off the critical path without dropping anything.
private const val CHAT_PUBLISH_INTERVAL_MS = 250L

// The chip reads in whole minutes, so a faster tick would only repaint the
// same word. One update a minute is the whole resolution the viewer can see.
internal const val SLEEP_TICK_MS = 60_000L

@HiltViewModel
class PlayerViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    private val chatRepository: ChatRepository,
    // Handed to the player so video goes through the same CDN client as
    // everything else — see buildKickPlayer.
    val httpDataSourceFactory: HttpDataSource.Factory,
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

    /** Resolution ceiling from Ayarlar; null means "let the player choose". */
    val maxVideoHeight: StateFlow<Int?> = settingsRepository.settings
        .map { it.maxVideoQuality.maxHeight }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _emoteUrlsByName = MutableStateFlow<Map<String, String>>(emptyMap())
    val emoteUrlsByName: StateFlow<Map<String, String>> = _emoteUrlsByName

    /**
     * Whether this channel has a chat at all — null while we are still
     * finding out. A channel with chat switched off has no chatroom id, and
     * without this the panel sat on "connecting..." forever, which reads as a
     * broken connection rather than a closed chat.
     */
    private val _chatAvailable = MutableStateFlow<Boolean?>(null)
    val chatAvailable: StateFlow<Boolean?> = _chatAvailable

    private var chatJob: Job? = null
    private var connectedSlug: String? = null

    private val _sleep = MutableStateFlow(SleepTimerState())
    val sleep: StateFlow<SleepTimerState> = _sleep
    private var sleepJob: Job? = null

    /**
     * Starts, replaces, or clears the sleep countdown. Picking the duration
     * that is already counting does nothing — confirming "30 dk" from the
     * menu must not give the viewer another half hour.
     */
    fun setSleepDuration(duration: SleepDuration) {
        val current = _sleep.value
        if (duration == current.duration && current.isArmed) return
        sleepJob?.cancel()
        sleepJob = null
        if (duration == SleepDuration.OFF) {
            _sleep.value = SleepTimerState()
            return
        }
        _sleep.value = SleepTimerState(duration = duration, remainingMs = duration.millis)
        sleepJob = viewModelScope.launch {
            var left = duration.millis
            while (left > 0L) {
                val step = minOf(SLEEP_TICK_MS, left)
                delay(step)
                left -= step
                _sleep.value = if (left <= 0L) {
                    SleepTimerState(duration = duration, remainingMs = 0L, elapsed = true)
                } else {
                    SleepTimerState(duration = duration, remainingMs = left)
                }
            }
        }
    }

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
            // No chatroom id means chat is unavailable for this channel — the
            // panel says so and stays empty rather than erroring.
            val chatroomId = chatRepository.getChatroomId(slug)
            if (chatroomId == null) {
                _chatAvailable.value = false
                return@launch
            }
            _chatAvailable.value = true

            // Both coroutines below are children of this one and so share its
            // main-thread dispatcher; the window needs no synchronisation.
            val window = ArrayDeque<ChatMessage>()
            var hasUnpublished = false

            chatRepository.messages(chatroomId)
                .onEach { message ->
                    window.addLast(message)
                    if (window.size > MAX_CHAT_MESSAGES) window.removeFirst()
                    hasUnpublished = true
                }
                .launchIn(this)

            while (true) {
                delay(CHAT_PUBLISH_INTERVAL_MS)
                if (hasUnpublished) {
                    hasUnpublished = false
                    _messages.value = window.toList()
                }
            }
        }
    }

    /** Closes the chat socket — called when the player screen goes away. */
    fun disconnectChat() {
        chatJob?.cancel()
        chatJob = null
        connectedSlug = null
        _messages.value = emptyList()
        _chatAvailable.value = null
    }

    override fun onCleared() {
        super.onCleared()
        disconnectChat()
    }
}
