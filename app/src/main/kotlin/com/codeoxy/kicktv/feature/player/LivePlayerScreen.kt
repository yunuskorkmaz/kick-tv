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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.codeoxy.kicktv.core.ui.TvTextButton
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.feature.profile.ProfileViewModel
import kotlinx.coroutines.delay

private const val OVERLAY_HIDE_DELAY_MS = 5_000L
private const val VIEWER_POLL_INTERVAL_MS = 30_000L

@Composable
fun LivePlayerScreen(
    slug: String,
    onOpenProfile: () -> Unit,
    // Same data need as the profile screen (channel detail by slug), so the
    // same ViewModel serves both; each nav entry gets its own instance.
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val polledViewerCount by viewModel.liveViewerCount.collectAsState()

    LaunchedEffect(slug) { viewModel.load(slug) }
    // Keep the overlay's viewer count current while the stream plays.
    LaunchedEffect(slug) {
        while (true) {
            delay(VIEWER_POLL_INTERVAL_MS)
            viewModel.refreshViewerCount(slug)
        }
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
                    LivePlayback(
                        detail = detail,
                        viewerCount = polledViewerCount ?: detail.liveViewerCount,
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
    onOpenProfile: () -> Unit,
) {
    val context = LocalContext.current
    var hasError by remember { mutableStateOf(false) }
    var overlayVisible by remember { mutableStateOf(false) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            // Dropping to Kick's tiny renditions makes the emulator's decoder
            // draw them at the old scale (spontaneous "zoom"), so ABR is
            // floored at 720p. A real quality picker is Phase 2.
            trackSelectionParameters = trackSelectionParameters
                .buildUpon()
                .setMinVideoSize(1280, 720)
                .build()
            setMediaItem(MediaItem.fromUri(detail.playbackUrl!!))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                hasError = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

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
    LaunchedEffect(overlayVisible) {
        if (overlayVisible) {
            delay(OVERLAY_HIDE_DELAY_MS)
            overlayVisible = false
        }
    }
    BackHandler(enabled = overlayVisible) { overlayVisible = false }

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
                if (!overlayVisible && !hasError && summons && event.type == KeyEventType.KeyDown) {
                    overlayVisible = true
                    true
                } else {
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
                        player.prepare()
                        player.play()
                    },
                    modifier = Modifier.focusRequester(retryFocusRequester),
                )
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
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
                }
            }
        }
    }
}
