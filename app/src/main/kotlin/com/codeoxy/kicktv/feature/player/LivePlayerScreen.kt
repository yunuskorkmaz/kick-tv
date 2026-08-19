package com.codeoxy.kicktv.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.BufferingIndicator
import com.codeoxy.kicktv.core.ui.KeepScreenOn
import com.codeoxy.kicktv.core.ui.TvTextButton
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.chat.ChatMessage
import com.codeoxy.kicktv.data.settings.ChatDisplayMode
import com.codeoxy.kicktv.feature.profile.ProfileViewModel
import kotlinx.coroutines.delay

private const val OVERLAY_HIDE_DELAY_MS = 5_000L
private const val VIEWER_POLL_INTERVAL_MS = 30_000L

// A live stream drops for reasons that pass on their own — a wobbling
// connection, a CDN edge changing under us. Two quiet attempts before the
// user is asked to do anything; past that it is not a blip any more.
private val RECONNECT_DELAYS_MS = longArrayOf(1_000L, 4_000L)

@Composable
fun LivePlayerScreen(
    slug: String,
    onOpenProfile: () -> Unit,
    // Same data need as the profile screen (channel detail by slug), so the
    // same ViewModel serves both; each nav entry gets its own instance.
    viewModel: ProfileViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val polledViewerCount by viewModel.liveViewerCount.collectAsState()
    val chatEnabledByDefault by playerViewModel.chatEnabledByDefault.collectAsState()
    val chatDisplayMode by playerViewModel.chatDisplayModeDefault.collectAsState()
    val chatMessages by playerViewModel.messages.collectAsState()
    val emoteUrlsByName by playerViewModel.emoteUrlsByName.collectAsState()
    val chatAvailable by playerViewModel.chatAvailable.collectAsState()

    LaunchedEffect(slug) { viewModel.loadForPlayback(slug) }
    // Keep the overlay's viewer count current while the stream plays.
    LaunchedEffect(slug) {
        while (true) {
            delay(VIEWER_POLL_INTERVAL_MS)
            viewModel.refreshViewerCount(slug)
        }
    }
    // The chat socket lives exactly as long as this screen does, per the
    // design spec — opened here, closed when the screen leaves composition.
    DisposableEffect(slug) {
        playerViewModel.connectChat(slug)
        onDispose { playerViewModel.disconnectChat() }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (val current = state) {
            is UiState.Loading -> Text(
                "Yükleniyor...",
                color = KickColors.TextSecondary,
                modifier = Modifier.align(Alignment.Center),
            )
            is UiState.Error -> Text(
                current.message,
                color = KickColors.TextSecondary,
                modifier = Modifier.align(Alignment.Center),
            )
            is UiState.Success -> {
                val detail = current.data
                if (detail.playbackUrl != null) {
                    // null while the setting is still loading — default the
                    // panel closed rather than flashing it open then shut.
                    LivePlayback(
                        detail = detail,
                        viewerCount = polledViewerCount ?: detail.liveViewerCount,
                        chatEnabledByDefault = chatEnabledByDefault ?: false,
                        chatDisplayModeDefault = chatDisplayMode ?: ChatDisplayMode.OVERLAY,
                        chatMessages = chatMessages,
                        emoteUrlsByName = emoteUrlsByName,
                        chatAvailable = chatAvailable,
                        onOpenProfile = onOpenProfile,
                    )
                } else {
                    Text(
                        "Bu kanal şu anda yayında değil",
                        color = KickColors.TextSecondary,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
        }
    }
}

@Composable
private fun LivePlayback(
    detail: ChannelDetail,
    viewerCount: Int,
    chatEnabledByDefault: Boolean,
    chatDisplayModeDefault: ChatDisplayMode,
    chatMessages: List<ChatMessage>,
    emoteUrlsByName: Map<String, String>,
    chatAvailable: Boolean?,
    onOpenProfile: () -> Unit,
) {
    val context = LocalContext.current
    var hasError by remember { mutableStateOf(false) }
    var overlayVisible by remember { mutableStateOf(false) }
    // Bumped by every press while the overlay is up, so the hide timer starts
    // over. Without it the overlay walks out from under the user halfway to
    // the chat button.
    var overlayInteraction by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }
    // 0 while playback is healthy; otherwise which automatic attempt is in
    // flight. Reset once playback comes back, so a stream that drops again
    // an hour later still gets its own attempts.
    var reconnectAttempt by remember { mutableIntStateOf(0) }
    // Integration point for the chat overlay task: state + a place on
    // screen. No Pusher connection or message list yet — this is UI
    // scaffolding only, filled in when chat lands.
    var isChatVisible by remember(chatEnabledByDefault) { mutableStateOf(chatEnabledByDefault) }
    // Starts from the Ayarlar default; the overlay can switch it for this
    // session without writing the choice back.
    var chatMode by remember(chatDisplayModeDefault) { mutableStateOf(chatDisplayModeDefault) }
    val isTheatre = isChatVisible && chatMode == ChatDisplayMode.THEATRE

    val player = remember {
        // No minimum video size: flooring ABR at 720p stopped the emulator
        // from redrawing Kick's tiny renditions at the right scale, but on a
        // real TV box it takes away the player's only way to cope with a slow
        // network or a struggling decoder — it rebuffers and drops frames
        // instead of stepping down. A real quality picker is Phase 2.
        ExoPlayer.Builder(context).build().apply {
            // Other apps and the TV's assistant share this speaker: without
            // asking for audio focus we would talk over them and they over
            // us. Media3 pauses and resumes us as focus moves.
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            // Unplugging headphones or losing the audio route pauses rather
            // than carrying on out loud.
            setHandleAudioBecomingNoisy(true)
            setMediaItem(MediaItem.fromUri(detail.playbackUrl!!))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (reconnectAttempt < RECONNECT_DELAYS_MS.size) {
                    reconnectAttempt++
                } else {
                    hasError = true
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            // A stalled stream is otherwise indistinguishable from a frozen
            // app: the picture stops and nothing on screen says why.
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) reconnectAttempt = 0
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Quiet reconnect. Chat already does this; the video had nothing but a
    // button, which is a lot to ask for a two-second network hiccup.
    LaunchedEffect(reconnectAttempt) {
        if (reconnectAttempt in 1..RECONNECT_DELAYS_MS.size) {
            delay(RECONNECT_DELAYS_MS[reconnectAttempt - 1])
            player.prepare()
            player.play()
        }
    }

    // A TV screensaver would otherwise cut in mid-stream: playback isn't
    // input, so nothing else keeps the display awake.
    KeepScreenOn(enabled = isPlaying && !hasError)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_START -> player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    // Overlay: any key summons it, 5s of quiet dismisses it, Back closes it
    // before it ever exits the screen.
    LaunchedEffect(overlayVisible, overlayInteraction) {
        if (overlayVisible) {
            delay(OVERLAY_HIDE_DELAY_MS)
            overlayVisible = false
        }
    }
    // Back closes the chat panel first (if open), then the info overlay,
    // before it ever exits the screen.
    BackHandler(enabled = isChatVisible) { isChatVisible = false }
    BackHandler(enabled = overlayVisible && !isChatVisible) { overlayVisible = false }

    val profileFocusRequester = remember { FocusRequester() }
    val screenFocusRequester = remember { FocusRequester() }
    LaunchedEffect(overlayVisible) {
        if (overlayVisible) {
            runCatching { profileFocusRequester.requestFocus() }
        } else {
            runCatching { screenFocusRequester.requestFocus() }
        }
    }

    val retryFocusRequester = remember { FocusRequester() }
    LaunchedEffect(hasError) {
        if (hasError) {
            runCatching { retryFocusRequester.requestFocus() }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(screenFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                // Only arrows/OK summon the hidden overlay. Back must fall
                // through untouched so it exits the player instead of getting
                // eaten here.
                val summons = event.key in setOf(
                    Key.DirectionUp, Key.DirectionDown,
                    Key.DirectionLeft, Key.DirectionRight,
                    Key.DirectionCenter, Key.Enter,
                )
                if (event.type != KeyEventType.KeyDown || hasError) {
                    false
                } else if (!overlayVisible) {
                    if (summons) {
                        overlayVisible = true
                        true
                    } else {
                        false
                    }
                } else {
                    // Overlay already up: the press belongs to whatever has
                    // focus, it just also keeps the overlay alive.
                    overlayInteraction++
                    false
                }
            }
            // Mouse/touch tap (emulator testing) also reveals the overlay.
            .pointerInput(hasError) {
                detectTapGestures {
                    if (!hasError) overlayVisible = true
                }
            },
    ) {
        if (hasError) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Yayın oynatılamadı", color = KickColors.TextSecondary)
                TvTextButton(
                    text = "Yeniden Dene",
                    onClick = {
                        hasError = false
                        // A press by hand earns a fresh set of quiet attempts.
                        reconnectAttempt = 0
                        player.prepare()
                        player.play()
                    },
                    modifier = Modifier.focusRequester(retryFocusRequester),
                )
            }
        } else {
            AndroidView(
                // In theatre mode the video gives up the chat column's width
                // instead of running underneath it, so nothing of the stream
                // is hidden behind the messages. RESIZE_MODE_FIT letterboxes
                // whatever is left, so the picture stays undistorted.
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = if (isTheatre) CHAT_PANEL_WIDTH else 0.dp),
                factory = {
                    PlayerView(context).apply {
                        this.player = player
                        // The overlay is ours; the built-in controller would
                        // fight it for D-pad focus.
                        useController = false
                        isFocusable = false
                        // Letterbox rather than crop: streams are not always 16:9 and
                        // zooming to fill cuts off the corners of the broadcast.
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
            )
            if (isBuffering || reconnectAttempt > 0) {
                BufferingIndicator(Modifier.align(Alignment.Center))
            }
            // Composed before the overlay Row so the chat panel's own
            // Surface sits behind it in z-order — the overlay (and its chat
            // toggle button) must stay on top and reachable, not hidden
            // under the panel.
            ChatPanel(
                isVisible = isChatVisible,
                messages = chatMessages,
                emoteUrlsByName = emoteUrlsByName,
                isChatAvailable = chatAvailable,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
            if (overlayVisible) {
                // YouTube-style bottom sheet: avatar (select → profile) next to
                // channel info, rising out of a bottom gradient.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)),
                            ),
                        )
                        // Leave room for the chat panel so the toggle button
                        // (and the rest of this row) isn't drawn underneath it.
                        .padding(end = if (isChatVisible) CHAT_PANEL_WIDTH else 0.dp)
                        .padding(horizontal = 32.dp)
                        .padding(top = 48.dp, bottom = 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val avatarInteraction = remember { MutableInteractionSource() }
                    val avatarFocused = avatarInteraction.collectIsFocusedAsState().value
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            onClick = onOpenProfile,
                            interactionSource = avatarInteraction,
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = KickColors.SurfaceElevated,
                                focusedContainerColor = KickColors.SurfaceElevated,
                                pressedContainerColor = KickColors.SurfaceElevated,
                            ),
                            scale = ClickableSurfaceDefaults.scale(
                                scale = 1f,
                                focusedScale = 1f,
                                pressedScale = 1f,
                                disabledScale = 1f,
                                focusedDisabledScale = 1f,
                            ),
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(
                                    border = BorderStroke(3.dp, KickColors.Accent),
                                    shape = CircleShape,
                                ),
                            ),
                            shape = ClickableSurfaceDefaults.shape(CircleShape),
                            modifier = Modifier.focusRequester(profileFocusRequester),
                        ) {
                            AsyncImage(
                                model = detail.avatarUrl,
                                contentDescription = "Profile git",
                                contentScale = ContentScale.Crop,
                                // tv-material swallows touch; tap on the content
                                // keeps mouse clicks working on the emulator.
                                modifier = Modifier
                                    .pointerInput(Unit) {
                                        detectTapGestures { onOpenProfile() }
                                    }
                                    .size(56.dp)
                                    .clip(CircleShape),
                            )
                        }
                        // Tooltip-style hint so it's obvious the avatar is the
                        // way into the profile; lights up while focused.
                        Text(
                            "Profile git",
                            color = if (avatarFocused) KickColors.Accent else KickColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (avatarFocused) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(top = 5.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier
                                    .background(KickColors.Accent, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text("CANLI", color = KickColors.AccentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                detail.username,
                                color = KickColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        detail.liveTitle?.let {
                            Text(
                                it,
                                color = KickColors.TextPrimary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            "● $viewerCount izleyici",
                            color = KickColors.Live,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    // Only offered while chat is on screen — switching the
                    // layout of a hidden panel would do nothing visible.
                    if (isChatVisible) {
                        ChatModeButton(
                            isTheatre = chatMode == ChatDisplayMode.THEATRE,
                            onClick = {
                                chatMode = if (chatMode == ChatDisplayMode.THEATRE) {
                                    ChatDisplayMode.OVERLAY
                                } else {
                                    ChatDisplayMode.THEATRE
                                }
                            },
                        )
                    }
                    ChatToggleButton(
                        isChatVisible = isChatVisible,
                        onClick = { isChatVisible = !isChatVisible },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatModeButton(isTheatre: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isTheatre) KickColors.Accent else KickColors.SurfaceElevated,
            focusedContainerColor = if (isTheatre) KickColors.Accent else KickColors.SurfaceElevated,
            pressedContainerColor = if (isTheatre) KickColors.Accent else KickColors.SurfaceElevated,
        ),
        scale = ClickableSurfaceDefaults.scale(
            scale = 1f,
            focusedScale = 1f,
            pressedScale = 1f,
            disabledScale = 1f,
            focusedDisabledScale = 1f,
        ),
        border = ClickableSurfaceDefaults.border(
            // Active state's container is already Accent — an Accent focus
            // border on top of it would be invisible, so focus uses the
            // opposite-contrast color and a thicker stroke there.
            focusedBorder = Border(
                border = BorderStroke(
                    if (isTheatre) 3.dp else 2.dp,
                    if (isTheatre) KickColors.TextPrimary else KickColors.Accent,
                ),
                shape = RoundedCornerShape(8.dp),
            ),
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        modifier = Modifier.pointerInput(Unit) { detectTapGestures { onClick() } },
    ) {
        Text(
            if (isTheatre) "Tiyatro" else "Üstte",
            color = if (isTheatre) KickColors.AccentText else KickColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun ChatToggleButton(isChatVisible: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isChatVisible) KickColors.Accent else KickColors.SurfaceElevated,
            focusedContainerColor = if (isChatVisible) KickColors.Accent else KickColors.SurfaceElevated,
            pressedContainerColor = if (isChatVisible) KickColors.Accent else KickColors.SurfaceElevated,
        ),
        scale = ClickableSurfaceDefaults.scale(
            scale = 1f,
            focusedScale = 1f,
            pressedScale = 1f,
            disabledScale = 1f,
            focusedDisabledScale = 1f,
        ),
        border = ClickableSurfaceDefaults.border(
            // Active state's container is already Accent — an Accent focus
            // border on top of it would be invisible, so focus uses the
            // opposite-contrast color there instead.
            focusedBorder = Border(
                border = BorderStroke(
                    if (isChatVisible) 3.dp else 2.dp,
                    if (isChatVisible) KickColors.TextPrimary else KickColors.Accent,
                ),
                shape = RoundedCornerShape(8.dp),
            ),
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        modifier = Modifier.pointerInput(Unit) { detectTapGestures { onClick() } },
    ) {
        Text(
            "Chat",
            color = if (isChatVisible) KickColors.AccentText else KickColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

