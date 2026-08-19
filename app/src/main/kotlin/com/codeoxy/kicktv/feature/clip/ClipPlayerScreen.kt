package com.codeoxy.kicktv.feature.clip

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.player.applyMaxVideoHeight
import com.codeoxy.kicktv.core.player.buildKickPlayer
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.BufferingIndicator
import com.codeoxy.kicktv.core.ui.KeepScreenOn
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.clips.Clip
import kotlinx.coroutines.delay

private const val OVERLAY_HIDE_DELAY_MS = 4_000L

@Composable
fun ClipPlayerScreen(
    clipId: String,
    viewModel: ClipPlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val maxVideoHeight by viewModel.maxVideoHeight.collectAsState()

    LaunchedEffect(clipId) { viewModel.load(clipId) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (val current = state) {
            is UiState.Loading -> Text(
                "Yükleniyor...",
                color = KickColors.TextSecondary,
                modifier = Modifier.align(Alignment.Center),
            )
            is UiState.Error -> ErrorState(
                message = current.message,
                onRetry = { viewModel.load(clipId) },
                modifier = Modifier.align(Alignment.Center),
            )
            is UiState.Success -> {
                // The ViewModel only emits Success with a playable url, so
                // this branch is the one place that has to prove it.
                val videoUrl = current.data.videoUrl
                if (videoUrl != null) {
                    ClipPlayback(
                        clip = current.data,
                        videoUrl = videoUrl,
                        httpDataSourceFactory = viewModel.httpDataSourceFactory,
                        maxVideoHeight = maxVideoHeight,
                    )
                } else {
                    Text(
                        "Clip oynatılamıyor",
                        color = KickColors.TextSecondary,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipPlayback(
    clip: Clip,
    videoUrl: String,
    httpDataSourceFactory: HttpDataSource.Factory,
    maxVideoHeight: Int?,
) {
    val context = LocalContext.current
    var hasError by remember { mutableStateOf(false) }
    var overlayVisible by remember { mutableStateOf(true) }
    // Bumped by every press while the controls are up, so the hide timer
    // starts over rather than running out mid-use.
    var overlayInteraction by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }

    val player = remember(videoUrl) {
        buildKickPlayer(context, httpDataSourceFactory).apply {
            setMediaItem(MediaItem.fromUri(videoUrl))
            // Clips are short — looping saves the user a trip back to the
            // grid just to watch it again.
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                hasError = true
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            // A stalled stream is otherwise indistinguishable from a frozen
            // app: the picture stops and nothing on screen says why.
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, maxVideoHeight) {
        player.applyMaxVideoHeight(maxVideoHeight)
    }

    // A TV screensaver would otherwise cut in mid-playback: video isn't
    // input, so nothing else keeps the display awake.
    KeepScreenOn(enabled = isPlaying && !hasError)

    LaunchedEffect(overlayVisible, isPlaying, overlayInteraction) {
        // Keep the controls up while paused — that's when the user is most
        // likely reading them.
        if (overlayVisible && isPlaying) {
            delay(OVERLAY_HIDE_DELAY_MS)
            overlayVisible = false
        }
    }

    // Not armed during an error: the overlay isn't rendered then, and a
    // Back press that only flipped an invisible flag would look ignored.
    BackHandler(enabled = overlayVisible && !hasError) { overlayVisible = false }

    // ErrorState focuses its own retry button while an error is showing, so
    // this only has to cover the non-error case — including the moment the
    // error clears and the retry button leaves composition.
    val screenFocusRequester = remember { FocusRequester() }
    LaunchedEffect(hasError) {
        if (!hasError) {
            runCatching { screenFocusRequester.requestFocus() }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(screenFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (hasError || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter, Key.Spacebar -> {
                        if (player.isPlaying) player.pause() else player.play()
                        overlayVisible = true
                        overlayInteraction++
                        true
                    }
                    // Clips are seconds long, so there's no seek ladder here
                    // (unlike the VOD player) — arrows just summon the info.
                    Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight -> {
                        overlayVisible = true
                        overlayInteraction++
                        true
                    }
                    else -> false
                }
            }
            // Mouse/touch tap (emulator testing) also reveals the overlay.
            .pointerInput(hasError) {
                detectTapGestures { if (!hasError) overlayVisible = true }
            },
    ) {
        if (hasError) {
            ErrorState(
                message = "Clip oynatılamadı",
                onRetry = {
                    hasError = false
                    player.prepare()
                    player.play()
                },
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                // The view outlives the player when the source changes: without
                // this the surface keeps pointing at the released instance.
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
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
            )
            if (isBuffering) {
                BufferingIndicator(Modifier.align(Alignment.Center))
            }
            if (overlayVisible) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))),
                        )
                        .padding(horizontal = 32.dp)
                        .padding(top = 48.dp, bottom = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        clip.title.ifBlank { "Clip" },
                        color = KickColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (isPlaying) "❚❚ Duraklat (OK)" else "▶ Oynat (OK)",
                        color = KickColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}
