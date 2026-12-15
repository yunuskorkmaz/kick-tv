package com.codeoxy.kicktv.feature.vod

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.codeoxy.kicktv.data.videos.VideoSource
import kotlinx.coroutines.delay

private const val OVERLAY_HIDE_DELAY_MS = 4_000L
private const val PROGRESS_TICK_MS = 500L
private const val POSITION_SAVE_INTERVAL_MS = 5_000L

// A coarse push while a recording keeps playing, so the other TVs learn where
// this one got to even if the OS kills the app mid-playback (no onDispose runs
// then). Deliberately far longer than the local save tick — 0010 forbids
// uploading every 5s write, not a five-minute checkpoint. ~12 pushes/hour/TV
// is a rounding error against the Worker's daily budget.
private const val IN_PLAY_PUSH_INTERVAL_MS = 5 * 60_000L

@Composable
fun VodPlayerScreen(
    uuid: String,
    viewModel: VodPlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val resumePositionMs by viewModel.resumePositionMs.collectAsState()
    val maxVideoHeight by viewModel.maxVideoHeight.collectAsState()

    LaunchedEffect(uuid) { viewModel.load(uuid) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (val current = state) {
            is UiState.Loading -> Text(
                "Yükleniyor...",
                color = KickColors.TextSecondary,
                modifier = Modifier.align(Alignment.Center),
            )
            is UiState.Error -> ErrorState(
                message = current.message,
                onRetry = { viewModel.load(uuid) },
                modifier = Modifier.align(Alignment.Center),
            )
            is UiState.Success -> VodPlayback(
                source = current.data,
                uuid = uuid,
                httpDataSourceFactory = viewModel.httpDataSourceFactory,
                maxVideoHeight = maxVideoHeight,
                resumePositionMs = resumePositionMs,
                onProgress = { positionMs, durationMs ->
                    viewModel.rememberPosition(uuid, positionMs, durationMs)
                },
                onSyncNow = { positionMs, durationMs ->
                    viewModel.syncPositionNow(uuid, positionMs, durationMs)
                },
                onFinished = { viewModel.forgetPosition(uuid) },
                onSourceExpired = { positionMs -> viewModel.refreshExpiredSource(uuid, positionMs) },
                onReload = { viewModel.load(uuid) },
            )
        }
    }
}

@Composable
private fun VodPlayback(
    source: VideoSource,
    uuid: String,
    httpDataSourceFactory: HttpDataSource.Factory,
    maxVideoHeight: Int?,
    resumePositionMs: Long,
    onProgress: (positionMs: Long, durationMs: Long) -> Unit,
    // Persist and push to the other TVs immediately: pause, screen close, and
    // the periodic in-play checkpoint. Distinct from onProgress, which only
    // writes locally on the frequent tick.
    onSyncNow: (positionMs: Long, durationMs: Long) -> Unit,
    onFinished: () -> Unit,
    // The master playlist's token expired: fetch a fresh address and carry on
    // from the given position. Returns false once that one refresh is spent.
    onSourceExpired: (positionMs: Long) -> Boolean,
    // A full reload for the retry button: replaying the same prepared player
    // against a stale address would only be refused again.
    onReload: () -> Unit,
) {
    val context = LocalContext.current
    var hasError by remember { mutableStateOf(false) }
    var overlayVisible by remember { mutableStateOf(true) }
    // Bumped by every press while the controls are up, so the hide timer
    // starts over rather than running out mid-use.
    var overlayInteraction by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    // Shown briefly next to the scrubber so the accelerating step is
    // visible while the user holds down a direction.
    var lastSeekLabel by remember { mutableStateOf<String?>(null) }

    val player = remember(source.hlsUrl) {
        buildKickPlayer(context, httpDataSourceFactory).apply {
            setMediaItem(MediaItem.fromUri(source.hlsUrl))
            // Read once, at build time: a recording opened part-way through
            // carries on from there instead of restarting a three-hour
            // broadcast at zero.
            if (resumePositionMs > 0L) seekTo(resumePositionMs)
            prepare()
            playWhenReady = true
        }
    }

    val progressiveSeek = remember(source.hlsUrl) {
        ProgressiveSeek(nowMs = { System.currentTimeMillis() })
    }

    val onSyncNowState by rememberUpdatedState(onSyncNow)
    val onSourceExpiredState by rememberUpdatedState(onSourceExpired)
    val durationMsState by rememberUpdatedState(durationMs)
    val hasErrorState by rememberUpdatedState(hasError)

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // A refused playlist is usually an expired token: the first
                // time, swap in a fresh address instead of showing an error.
                if (error.isRefused() && onSourceExpiredState(player.currentPosition)) return
                hasError = true
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                // Any pause path (OK, media key, lost audio focus) should
                // push to the other TVs — not only the D-pad handler below.
                // playWhenReady distinguishes a real pause from buffering,
                // where playWhenReady stays true.
                if (
                    !playing &&
                    !player.playWhenReady &&
                    !hasErrorState &&
                    player.playbackState != Player.STATE_ENDED &&
                    player.currentPosition > 0
                ) {
                    onSyncNowState(
                        player.currentPosition,
                        effectiveDurationMs(player, durationMsState),
                    )
                }
            }

            // A stalled stream is otherwise indistinguishable from a frozen
            // app: the picture stops and nothing on screen says why.
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                // Watched to the end: the next visit starts at the beginning.
                if (playbackState == Player.STATE_ENDED) onFinished()
            }
        }
        player.addListener(listener)
        // Keyed on `player`, not Unit: a new source would build a new player,
        // and a Unit-keyed effect would keep holding — and later release —
        // the wrong one.
        onDispose {
            // Persist where the viewer stopped before the player is gone. The
            // periodic save can be a tick stale, and pausing then leaving
            // writes nothing for the tick to catch — so a recording left this
            // way would resume wrong (or not at all) on the other TV. Routed
            // through an app-scoped write + immediate push so it survives this
            // screen's ViewModel scope being cancelled. Skipped for an
            // errored or never-started player (position 0): there is nothing
            // resumable to push, and firing a sync round-trip for every
            // backed-out preview would blow past the human-frequency budget
            // 0010 assumes.
            if (!hasError && player.currentPosition > 0) {
                onSyncNow(
                    player.currentPosition,
                    effectiveDurationMs(player, durationMs),
                )
            }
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

    // Saved as it plays rather than on the way out: the screen's ViewModel
    // scope is cancelled when it closes, so a save started there may never
    // run. Every few seconds is close enough to where the viewer stopped.
    LaunchedEffect(player, uuid) {
        while (true) {
            delay(POSITION_SAVE_INTERVAL_MS)
            val duration = effectiveDurationMs(player, durationMs)
            if (duration > 0) durationMs = duration
            if (player.isPlaying) {
                onProgress(player.currentPosition, duration)
            }
        }
    }

    // A coarse checkpoint to the other TVs while a long recording plays on,
    // covering the one gap the pause/close pushes leave: the OS killing the
    // app mid-playback, when no onDispose runs. Far rarer than the local save,
    // so cheap on the sync Worker.
    LaunchedEffect(player, uuid) {
        while (true) {
            delay(IN_PLAY_PUSH_INTERVAL_MS)
            if (player.isPlaying) {
                onSyncNow(
                    player.currentPosition,
                    effectiveDurationMs(player, durationMs),
                )
            }
        }
    }

    // Poll rather than listen: Media3 has no per-frame position callback,
    // and twice a second is enough for a scrubber. Only runs while the
    // overlay is up — nothing reads the position otherwise.
    LaunchedEffect(player, overlayVisible) {
        while (overlayVisible) {
            positionMs = player.currentPosition
            durationMs = player.duration.coerceAtLeast(0L)
            delay(PROGRESS_TICK_MS)
        }
    }

    LaunchedEffect(overlayVisible, isPlaying, overlayInteraction) {
        // Keep the controls up while paused — that's when the user is most
        // likely reading them.
        if (overlayVisible && isPlaying) {
            delay(OVERLAY_HIDE_DELAY_MS)
            overlayVisible = false
        }
    }

    LaunchedEffect(lastSeekLabel) {
        if (lastSeekLabel != null) {
            delay(1_200)
            lastSeekLabel = null
        }
    }

    // Not armed during an error: the overlay isn't rendered then, and a
    // Back press that only flipped an invisible flag would look ignored.
    BackHandler(enabled = overlayVisible && !hasError) { overlayVisible = false }

    // ErrorState focuses its own retry button while an error is showing, so
    // this only has to cover the non-error case — including the moment the
    // error clears, when the retry button (the current focus owner) leaves
    // composition and would otherwise strand the remote with nothing focused.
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
                // Every KeyDown counts, including the OS-generated repeats of
                // a held D-pad direction — holding the key is meant to drive
                // the acceleration, same as tapping quickly.
                if (hasError || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> {
                        lastSeekLabel = player.seekBy(progressiveSeek, direction = 1)
                        overlayVisible = true
                        overlayInteraction++
                        true
                    }
                    Key.DirectionLeft -> {
                        lastSeekLabel = player.seekBy(progressiveSeek, direction = -1)
                        overlayVisible = true
                        overlayInteraction++
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.Spacebar -> {
                        if (player.isPlaying) player.pause() else player.play()
                        // A play/pause press ends the seek run, so the next
                        // arrow starts back at the smallest step.
                        progressiveSeek.reset()
                        overlayVisible = true
                        overlayInteraction++
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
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
                message = "Kayıt oynatılamadı",
                onRetry = onReload,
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
                VodControlsOverlay(
                    title = source.title,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    seekLabel = lastSeekLabel,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun VodControlsOverlay(
    title: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    seekLabel: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))),
            )
            .padding(horizontal = 32.dp)
            .padding(top = 48.dp, bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            title,
            color = KickColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ScrubberBar(positionMs = positionMs, durationMs = durationMs)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (isPlaying) "❚❚ Duraklat (OK)" else "▶ Oynat (OK)",
                color = KickColors.TextSecondary,
                fontSize = 12.sp,
            )
            Text(
                "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                color = KickColors.TextSecondary,
                fontSize = 12.sp,
            )
            seekLabel?.let {
                Text(it, color = KickColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ScrubberBar(positionMs: Long, durationMs: Long) {
    val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(KickColors.SurfaceElevated),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(KickColors.Accent),
        )
    }
}

/**
 * Applies the next accelerating step and returns the label to flash on
 * screen. Clamps to the media bounds: seeking past the end would otherwise
 * strand the player at a position it can't buffer.
 */
private fun Player.seekBy(progressiveSeek: ProgressiveSeek, direction: Int): String {
    val stepSeconds = progressiveSeek.nextSeekSeconds(direction)
    seekTo(clampSeekTarget(currentPosition + stepSeconds * 1000L, duration))
    val step = progressiveSeek.currentStepSeconds()
    return if (direction > 0) "+${step}sn" else "-${step}sn"
}

/** The server refused the request (403) somewhere down the cause chain. */
private fun PlaybackException.isRefused(): Boolean =
    generateSequence(cause) { it.cause }
        .any { it is HttpDataSource.InvalidResponseCodeException && it.responseCode == 403 }

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** HLS duration can be unset briefly; falling back avoids dropping a pause save. */
private fun effectiveDurationMs(player: Player, trackedDurationMs: Long): Long {
    val fromPlayer = player.duration
    return when {
        fromPlayer > 0 -> fromPlayer
        trackedDurationMs > 0 -> trackedDurationMs
        else -> 0L
    }
}
