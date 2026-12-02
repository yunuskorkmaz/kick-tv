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
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.HttpDataSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.player.applyMaxVideoHeight
import com.codeoxy.kicktv.core.player.buildKickPlayer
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
// The overlay is hidden most of the time, so most of what this poll fetches
// is never looked at. What matters is that the numbers are right the moment
// someone summons it — which is handled separately, by refreshing on open.
// This is only the slow drip underneath, for an overlay left up.
private const val LIVE_INFO_POLL_INTERVAL_MS = 3 * 60_000L

// Two presses in a row should not mean two requests. Anything fresher than
// this is close enough to now.
private const val LIVE_INFO_MIN_AGE_MS = 20_000L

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
    val polledCategory by viewModel.liveCategoryName.collectAsState()
    val chatEnabledByDefault by playerViewModel.chatEnabledByDefault.collectAsState()
    val chatDisplayMode by playerViewModel.chatDisplayModeDefault.collectAsState()
    val chatMessages by playerViewModel.messages.collectAsState()
    val emoteUrlsByName by playerViewModel.emoteUrlsByName.collectAsState()
    val chatAvailable by playerViewModel.chatAvailable.collectAsState()
    val maxVideoHeight by playerViewModel.maxVideoHeight.collectAsState()
    val sleep by playerViewModel.sleep.collectAsState()

    LaunchedEffect(slug) { viewModel.loadForPlayback(slug) }
    // Both of these drift under the viewer: people arrive and leave, and a
    // broadcaster changes game without restarting the stream.
    LaunchedEffect(slug) {
        while (true) {
            delay(LIVE_INFO_POLL_INTERVAL_MS)
            viewModel.refreshLiveInfo(slug)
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
                        httpDataSourceFactory = playerViewModel.httpDataSourceFactory,
                        viewerCount = polledViewerCount ?: detail.liveViewerCount,
                        categoryName = polledCategory ?: detail.liveCategoryName,
                        chatEnabledByDefault = chatEnabledByDefault ?: false,
                        chatDisplayModeDefault = chatDisplayMode ?: ChatDisplayMode.OVERLAY,
                        chatMessages = chatMessages,
                        emoteUrlsByName = emoteUrlsByName,
                        chatAvailable = chatAvailable,
                        maxVideoHeight = maxVideoHeight,
                        sleep = sleep,
                        onSetSleepDuration = playerViewModel::setSleepDuration,
                        // Asking at the moment the overlay opens is what
                        // makes the numbers right when anyone actually reads
                        // them; the poll above is only for an overlay left up.
                        onOverlayShown = { viewModel.refreshLiveInfo(slug, minAgeMs = LIVE_INFO_MIN_AGE_MS) },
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
    httpDataSourceFactory: HttpDataSource.Factory,
    viewerCount: Int,
    categoryName: String?,
    chatEnabledByDefault: Boolean,
    chatDisplayModeDefault: ChatDisplayMode,
    chatMessages: List<ChatMessage>,
    emoteUrlsByName: Map<String, String>,
    chatAvailable: Boolean?,
    maxVideoHeight: Int?,
    sleep: SleepTimerState,
    onSetSleepDuration: (SleepDuration) -> Unit,
    onOverlayShown: () -> Unit,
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
    var qualityOptions by remember { mutableStateOf<List<QualityOption>>(emptyList()) }
    // Covers the picture between asking for a different rendition and the
    // decoder actually producing one. The switch re-buffers either way, and
    // whatever the surface still holds until then is the previous rendition
    // — on some decoders drawn at the wrong scale, which reads as two
    // pictures on top of each other.
    var switchingRendition by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }
    // Starts from the Ayarlar ceiling; the overlay can change it for this
    // session without writing the choice back, the same way chat mode works.
    var sessionMaxHeight by remember(maxVideoHeight) { mutableStateOf(maxVideoHeight) }
    // Integration point for the chat overlay task: state + a place on
    // screen. No Pusher connection or message list yet — this is UI
    // scaffolding only, filled in when chat lands.
    var isChatVisible by remember(chatEnabledByDefault) { mutableStateOf(chatEnabledByDefault) }
    // Starts from the Ayarlar default; the overlay can switch it for this
    // session without writing the choice back.
    var chatMode by remember(chatDisplayModeDefault) { mutableStateOf(chatDisplayModeDefault) }
    val isTheatre = isChatVisible && chatMode == ChatDisplayMode.THEATRE

    // Bumped when the viewer picks a quality, which builds a new player.
    //
    // Reconfiguring the decoder of a running stream is what breaks: measured
    // on the emulator, a mid-stream switch to a smaller rendition comes out
    // drawn twice and offset, and re-preparing the same player does not
    // clear it — while opening the stream with that ceiling from the start
    // is perfect. So a deliberate change starts over the way opening a
    // stream does. It costs the buffering any player shows when you change
    // quality, and it is masked.
    var playerGeneration by remember { mutableIntStateOf(0) }

    val player = remember(playerGeneration) {
        buildKickPlayer(context, httpDataSourceFactory).apply {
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
            // What this stream actually carries. Kick hands some channels
            // five renditions and others their source alone, and the top of
            // the list is not always 1080p — so the menu is built from this
            // rather than from a list written down here.
            override fun onTracksChanged(tracks: Tracks) {
                qualityOptions = tracks.toQualityOptions()
            }

            // The decoder reporting a new size is the switch having landed.
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                switchingRendition = false
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) reconnectAttempt = 0
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Re-applied rather than set once: changing the ceiling — in Ayarlar or
    // from the overlay — takes effect on the stream already playing.
    LaunchedEffect(player, sessionMaxHeight) {
        player.applyMaxVideoHeight(sessionMaxHeight)
    }

    // Cleared by onVideoSizeChanged when the new rendition arrives, and by
    // this timeout when it does not — a ceiling the stream is already under
    // changes nothing, and a cover with no end would be worse than the
    // artefact it hides.
    LaunchedEffect(playerGeneration) {
        if (playerGeneration == 0) return@LaunchedEffect
        switchingRendition = true
        delay(RENDITION_SWITCH_TIMEOUT_MS)
        switchingRendition = false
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
    // input, so nothing else keeps the display awake. Once the sleep timer
    // has stopped the picture, the flag has to drop or the timer did nothing.
    KeepScreenOn(enabled = isPlaying && !hasError && !sleep.elapsed)

    // Read at event time. The observer outlives the composition that
    // registered it, and a captured `false` would start the stream again
    // the moment the viewer came back to a timer that had already elapsed.
    val sleepElapsedNow = rememberUpdatedState(sleep.elapsed)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_START -> if (!sleepElapsedNow.value) player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    // Overlay: any key summons it, 5s of quiet dismisses it, Back closes it
    // before it ever exits the screen.
    LaunchedEffect(overlayVisible, overlayInteraction, showQualityMenu, showSleepMenu) {
        // An open menu is the user in the middle of something; the overlay
        // waits for them rather than sliding out from under it.
        if (overlayVisible && !showQualityMenu && !showSleepMenu) {
            delay(OVERLAY_HIDE_DELAY_MS)
            overlayVisible = false
            showSleepMenu = false
        }
    }
    // Back closes whichever menu is open first, then the chat panel, then
    // the info overlay, before it ever exits the screen.
    BackHandler(enabled = showSleepMenu) { showSleepMenu = false }
    BackHandler(enabled = showQualityMenu) { showQualityMenu = false }
    BackHandler(enabled = isChatVisible && !showQualityMenu && !showSleepMenu) { isChatVisible = false }
    BackHandler(enabled = overlayVisible && !isChatVisible && !showQualityMenu && !showSleepMenu) {
        overlayVisible = false
    }

    val profileFocusRequester = remember { FocusRequester() }
    val screenFocusRequester = remember { FocusRequester() }
    LaunchedEffect(overlayVisible) {
        if (overlayVisible) onOverlayShown()
    }
    LaunchedEffect(overlayVisible, sleep.elapsed) {
        if (sleep.elapsed) return@LaunchedEffect
        if (overlayVisible) {
            runCatching { profileFocusRequester.requestFocus() }
        } else {
            runCatching { screenFocusRequester.requestFocus() }
        }
    }
    val sleepButtonFocusRequester = remember { FocusRequester() }
    val sleepContinueFocusRequester = remember { FocusRequester() }
    // Closing the menu removes the only focused item. Put focus back on the
    // button that opened it, unless the timer just elapsed and the continue
    // button is the thing that has to be focused instead.
    DisposableEffect(showSleepMenu) {
        onDispose {
            if (showSleepMenu && !sleepElapsedNow.value) {
                runCatching { sleepButtonFocusRequester.requestFocus() }
            }
        }
    }
    LaunchedEffect(sleep.elapsed) {
        if (sleep.elapsed) {
            overlayVisible = false
            showQualityMenu = false
            showSleepMenu = false
            player.pause()
            runCatching { sleepContinueFocusRequester.requestFocus() }
        }
    }

    val retryFocusRequester = remember { FocusRequester() }
    LaunchedEffect(hasError, sleep.elapsed) {
        if (sleep.elapsed) return@LaunchedEffect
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
                if (event.type != KeyEventType.KeyDown || hasError || sleep.elapsed) {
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
                    if (!hasError && !sleep.elapsed) overlayVisible = true
                }
            },
    ) {
        if (hasError && !sleep.elapsed) {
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
                // The view outlives the player: picking a quality builds a new
                // one, and without this the surface keeps pointing at the
                // released instance and the picture simply stops.
                update = { view ->
                    if (view.player !== player) view.player = player
                },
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
            if (overlayVisible && !sleep.elapsed) {
                // The controls used to sit on a gradient alone, and over a
                // bright stream that read as part of the picture rather than
                // something that had just opened. Dimming the whole frame is
                // what every TV player does for the same reason: the state
                // change has to be felt, not looked for.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = OVERLAY_SCRIM_ALPHA)),
                )
            }
            if (switchingRendition) {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }
            if (isBuffering || reconnectAttempt > 0 || switchingRendition) {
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
            if (overlayVisible && showSleepMenu && !sleep.elapsed) {
                SleepMenu(
                    selected = sleep.duration,
                    onSelect = {
                        onSetSleepDuration(it)
                        showSleepMenu = false
                    },
                    onDismiss = { showSleepMenu = false },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = if (isChatVisible) CHAT_PANEL_WIDTH + 32.dp else 32.dp)
                        .padding(bottom = 150.dp),
                )
            }
            if (overlayVisible && showQualityMenu && !sleep.elapsed) {
                QualityMenu(
                    options = qualityOptions,
                    selected = sessionMaxHeight,
                    onSelect = {
                        if (it != sessionMaxHeight) {
                            sessionMaxHeight = it
                            playerGeneration++
                        }
                        showQualityMenu = false
                    },
                    onDismiss = { showQualityMenu = false },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = if (isChatVisible) CHAT_PANEL_WIDTH + 32.dp else 32.dp)
                        .padding(bottom = 150.dp),
                )
            }
            if (overlayVisible && !sleep.elapsed) {
                // YouTube-style bottom sheet: avatar (select → profile) next to
                // channel info, rising out of a bottom gradient.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            // Deeper and longer than before: the channel name
                            // and the buttons have to hold against whatever
                            // the stream happens to be showing.
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.75f),
                                    Color.Black.copy(alpha = 0.95f),
                                ),
                            ),
                        )
                        // Leave room for the chat panel so the toggle button
                        // (and the rest of this row) isn't drawn underneath it.
                        .padding(end = if (isChatVisible) CHAT_PANEL_WIDTH else 0.dp)
                        .padding(horizontal = 32.dp)
                        .padding(top = 72.dp, bottom = 26.dp),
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
                            // White, not accent: focus has to be one thing and
                            // one thing only here — accent already means live,
                            // category, and switched-on elsewhere on this bar.
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(
                                    border = BorderStroke(3.dp, KickColors.TextPrimary),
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
                        Box(
                            modifier = Modifier.padding(top = 5.dp).height(OVERLAY_LABEL_HEIGHT),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (avatarFocused) {
                                Text(
                                    "Profil",
                                    color = KickColors.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "● $viewerCount izleyici",
                                color = KickColors.Live,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            categoryName?.let {
                                // Accent, like the category on a grid card.
                                // Nothing here is focusable, so it cannot be
                                // confused with the focus indicator.
                                Text(
                                    it,
                                    color = KickColors.Accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    // Only offered while chat is on screen — switching the
                    // layout of a hidden panel would do nothing visible.
                    if (isChatVisible) {
                        val isTheatre = chatMode == ChatDisplayMode.THEATRE
                        OverlayIconButton(
                            icon = if (isTheatre) LayoutTheatreIcon else LayoutOverlayIcon,
                            label = if (isTheatre) "Tiyatro" else "Üstte",
                            isActive = isTheatre,
                            onClick = {
                                chatMode = if (isTheatre) ChatDisplayMode.OVERLAY else ChatDisplayMode.THEATRE
                            },
                        )
                    }
                    OverlayIconButton(
                        icon = ChatBubbleIcon,
                        label = "Sohbet",
                        isActive = isChatVisible,
                        onClick = { isChatVisible = !isChatVisible },
                    )
                    OverlayIconButton(
                        icon = SleepIcon,
                        label = "Uyku",
                        isActive = sleep.isArmed,
                        onClick = {
                            showQualityMenu = false
                            showSleepMenu = !showSleepMenu
                        },
                        modifier = Modifier.focusRequester(sleepButtonFocusRequester),
                    )
                    // Only offered when there is something to choose between:
                    // a channel served at source alone has one rendition and
                    // a menu listing it would be furniture.
                    if (qualityOptions.size > 1) {
                        OverlayIconButton(
                            icon = QualityIcon,
                            label = "Kalite",
                            isActive = sessionMaxHeight != null,
                            onClick = {
                                showSleepMenu = false
                                showQualityMenu = !showQualityMenu
                            },
                        )
                    }
                }
            }
        }
        if (sleep.isArmed && !overlayVisible) {
            Text(
                formatSleepMinutes(sleep.remainingMs),
                color = KickColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        top = 20.dp,
                        end = if (isChatVisible) CHAT_PANEL_WIDTH + 20.dp else 20.dp,
                    )
                    .background(KickColors.SurfaceElevated, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        if (sleep.elapsed) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(KickColors.Background.copy(alpha = 0.78f)),
            )
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    "Uyku zamanı doldu",
                    color = KickColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                SleepContinueButton(
                    onClick = {
                        onSetSleepDuration(SleepDuration.OFF)
                        hasError = false
                        reconnectAttempt = 0
                        // A live buffer from half an hour ago is behind the
                        // window. Preparing again rejoins the edge.
                        player.prepare()
                        player.play()
                    },
                    modifier = Modifier.focusRequester(sleepContinueFocusRequester),
                )
            }
        }
    }
}

/**
 * The way back into the stream after the sleep timer has stopped it.
 * White fill is focus, same as the overlay buttons: accent on this screen
 * already means live, category, and switched-on.
 */
@Composable
private fun SleepContinueButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused = interactionSource.collectIsFocusedAsState().value
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = KickColors.SurfaceElevated,
            focusedContainerColor = KickColors.TextPrimary,
            pressedContainerColor = KickColors.TextPrimary,
        ),
        scale = ClickableSurfaceDefaults.scale(
            scale = 1f,
            focusedScale = 1f,
            pressedScale = 1f,
            disabledScale = 1f,
            focusedDisabledScale = 1f,
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        modifier = modifier,
    ) {
        Text(
            "İzlemeye devam",
            color = if (isFocused) KickColors.Background else KickColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .pointerInput(Unit) { detectTapGestures { onClick() } }
                .padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

/**
 * A round icon button for the player overlay.
 *
 * Focus and state are told apart on purpose. Everywhere else in this app the
 * accent green means several things at once — live, category, active,
 * focused — and on the overlay that made "what am I about to press" a guess.
 * Here focus is the only thing that fills the button white, the way TV
 * launchers signal it, and green is left to mean "this is switched on".
 *
 * The label appears only under the focused button: five words across the
 * bottom of a stream is clutter, and the one word the viewer needs is the
 * one they are pointing at.
 */
@Composable
private fun OverlayIconButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused = interactionSource.collectIsFocusedAsState().value

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Black.copy(alpha = 0.55f),
                focusedContainerColor = KickColors.TextPrimary,
                pressedContainerColor = KickColors.TextPrimary,
            ),
            // No scale on focus — the fill is the signal, per the low-RAM
            // performance constraint.
            scale = ClickableSurfaceDefaults.scale(
                scale = 1f,
                focusedScale = 1f,
                pressedScale = 1f,
                disabledScale = 1f,
                focusedDisabledScale = 1f,
            ),
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            modifier = modifier.size(OVERLAY_BUTTON_SIZE),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // tv-material swallows touch; the tap handler on the
                    // content keeps mouse clicks working on the emulator.
                    .pointerInput(Unit) { detectTapGestures { onClick() } },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = when {
                        isFocused -> KickColors.Background
                        isActive -> KickColors.Accent
                        else -> KickColors.TextPrimary
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        // Height is held whether or not the label shows, so focusing a
        // button does not shift the row it sits in.
        Box(modifier = Modifier.height(OVERLAY_LABEL_HEIGHT), contentAlignment = Alignment.Center) {
            if (isFocused) {
                Text(
                    label,
                    color = KickColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// Enough to separate the controls from the picture without hiding what is
// being watched.
private const val OVERLAY_SCRIM_ALPHA = 0.35f

// Long enough for a decoder to come back with the new rendition, short
// enough that a switch which changes nothing is not felt.
private const val RENDITION_SWITCH_TIMEOUT_MS = 4_000L

private val OVERLAY_BUTTON_SIZE = 46.dp
private val OVERLAY_LABEL_HEIGHT = 16.dp

/**
 * The stream's video renditions as menu options, tallest first, with
 * "Otomatik" at the top. Frame rate is only spelled out when it is above the
 * ordinary — "720p60" is worth distinguishing from "720p", "480p30" is not.
 */
private fun Tracks.toQualityOptions(): List<QualityOption> {
    val heights = groups
        .filter { it.type == C.TRACK_TYPE_VIDEO }
        .flatMap { group -> (0 until group.length).map { group.getTrackFormat(it) } }
        .filter { it.height > 0 }
        .groupBy { it.height }
        .mapValues { (_, formats) -> formats.maxOf { it.frameRate } }

    if (heights.size < 2) return emptyList()

    return listOf(QualityOption(maxHeight = null, label = "Otomatik")) +
        heights.entries.sortedByDescending { it.key }.map { (height, frameRate) ->
            val suffix = if (frameRate > HIGH_FRAME_RATE_THRESHOLD) frameRate.toInt().toString() else ""
            QualityOption(maxHeight = height, label = "${height}p$suffix")
        }
}

private const val HIGH_FRAME_RATE_THRESHOLD = 31f
