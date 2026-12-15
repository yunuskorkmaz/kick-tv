package com.codeoxy.kicktv.feature.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.core.ui.focusBorder
import com.codeoxy.kicktv.core.ui.rememberGridFocus
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.clips.Clip
import com.codeoxy.kicktv.data.videos.Video

private fun formatFollowers(count: Int): String = when {
    count >= 1_000_000 -> "%.1fM".format(count / 1_000_000f)
    count >= 1_000 -> "%.1fK".format(count / 1_000f)
    else -> count.toString()
}

/**
 * Order matters: the first available tab is the one that opens. Someone who
 * opens a channel is usually after the broadcast, not the highlights.
 */
private enum class ProfileTab(val label: String) {
    Videos("Geçmiş Yayınlar"),
    Clips("Clip'ler"),
}

// How often to pull resume positions from the other TVs while this profile
// stays open. Push on the far side is useless without a pull here; 60s is
// often enough to notice a pause on the other TV without hammering the Worker.
private const val PROFILE_SYNC_INTERVAL_MS = 60_000L

@Composable
fun ProfileScreen(
    slug: String,
    onWatchLive: (playbackUrl: String) -> Unit,
    onClipClick: (String) -> Unit = {},
    onVideoClick: (String) -> Unit = {},
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val isFavorite by viewModel.isFavorite.collectAsState()
    val clips by viewModel.clips.collectAsState()
    val videos by viewModel.videos.collectAsState()
    val watchedFractions by viewModel.watchedFractions.collectAsState()

    LaunchedEffect(slug) { viewModel.ensureLoaded(slug) }

    // While the profile is in front, keep pulling resume positions from the
    // other TVs. load() already syncs once on entry; this catches a pause that
    // happens on the other TV while this screen stays open.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, slug) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(PROFILE_SYNC_INTERVAL_MS)
                viewModel.pullSync()
            }
        }
    }

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when (val current = state) {
            is UiState.Loading -> Text("Yükleniyor...", color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> ErrorState(
                message = current.message,
                onRetry = { viewModel.load(slug) },
                modifier = Modifier.align(Alignment.Center),
            )
            is UiState.Success -> ProfileContent(
                detail = current.data,
                isFavorite = isFavorite,
                clips = clips,
                videos = videos,
                watchedFractions = watchedFractions,
                onWatchLive = onWatchLive,
                onToggleFavorite = { viewModel.toggleFavorite(current.data) },
                onClipClick = onClipClick,
                onVideoClick = onVideoClick,
            )
        }
    }
}

/**
 * The whole profile is one scrolling grid, banner included.
 *
 * Keeping the banner and the channel header outside the scroller pinned them
 * in place and left the media grid squeezed into whatever height was left —
 * on a 1080p TV that was barely more than one row. As full-width items they
 * scroll away with everything else, so the media list gets the whole screen
 * once the user moves down into it.
 */
@Composable
private fun ProfileContent(
    detail: ChannelDetail,
    isFavorite: Boolean,
    clips: List<Clip>?,
    videos: List<Video>?,
    watchedFractions: Map<String, Float>,
    onWatchLive: (playbackUrl: String) -> Unit,
    onToggleFavorite: () -> Unit,
    onClipClick: (String) -> Unit,
    onVideoClick: (String) -> Unit,
) {
    // A tab shows whenever its endpoint succeeded (list != null), even with
    // zero results — only a failed/undocumented-endpoint fetch (null) hides
    // it, per the design spec.
    val availableTabs = buildList {
        if (videos != null) add(ProfileTab.Videos)
        if (clips != null) add(ProfileTab.Clips)
    }
    // Saveable: the screen is torn down while a recording plays and must
    // come back on the tab the viewer left.
    var selectedTab by rememberSaveable(availableTabs) { mutableStateOf(availableTabs.firstOrNull()) }

    // Nothing is remembered until a card has had focus; the header takes it
    // then (see ProfileHeader) instead of the grid jumping to card 0.
    val gridFocus = rememberGridFocus(startsUnset = true)
    val returnedToCard = remember { gridFocus.hasRemembered }
    // If neither the remembered card nor the first one could take focus, the
    // header is the fallback: nothing focused would strand the remote.
    var headerTakesFocus by remember { mutableStateOf(!returnedToCard) }
    LaunchedEffect(Unit) {
        if (returnedToCard && !gridFocus.restore()) headerTakesFocus = true
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier.fillMaxSize(),
        // The horizontal inset applies to the banner too. On a TV that reads as
        // an intentional overscan-safe margin rather than a cropped edge.
        contentPadding = PaddingValues(start = 32.dp, end = 32.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            ProfileHeader(
                detail = detail,
                isFavorite = isFavorite,
                onWatchLive = onWatchLive,
                onToggleFavorite = onToggleFavorite,
                takeFocus = headerTakesFocus,
            )
        }

        if (availableTabs.size > 1) {
            item(key = "tabs", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    availableTabs.forEach { tab ->
                        TabChip(
                            label = tab.label,
                            isSelected = tab == selectedTab,
                            onClick = { selectedTab = tab },
                        )
                    }
                }
            }
        }

        when (selectedTab) {
            ProfileTab.Clips -> {
                val entries = clips.orEmpty()
                if (entries.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState("Henüz clip yok", modifier = Modifier.fillMaxWidth().padding(32.dp))
                    }
                } else {
                    itemsIndexed(entries, key = { _, clip -> clip.id }) { index, clip ->
                        ProfileMediaCard(
                            title = clip.title,
                            thumbnailUrl = clip.thumbnailUrl,
                            subtitle = formatDuration(clip.durationSeconds),
                            onClick = { onClipClick(clip.id) },
                            modifier = Modifier.fillMaxWidth()
                                .then(gridFocus.itemModifier(index, entries.size)),
                        )
                    }
                }
            }

            ProfileTab.Videos -> {
                val entries = videos.orEmpty()
                if (entries.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState("Henüz geçmiş yayın yok", modifier = Modifier.fillMaxWidth().padding(32.dp))
                    }
                } else {
                    itemsIndexed(entries, key = { _, video -> video.uuid }) { index, video ->
                        ProfileMediaCard(
                            title = video.title,
                            thumbnailUrl = video.thumbnailUrl,
                            subtitle = formatRecordingDuration(video.durationSeconds),
                            onClick = { onVideoClick(video.uuid) },
                            modifier = Modifier.fillMaxWidth()
                                .then(gridFocus.itemModifier(index, entries.size)),
                            watchedFraction = watchedFractions[video.uuid],
                        )
                    }
                }
            }

            null -> Unit
        }
    }
}

@Composable
private fun ProfileHeader(
    detail: ChannelDetail,
    isFavorite: Boolean,
    onWatchLive: (playbackUrl: String) -> Unit,
    onToggleFavorite: () -> Unit,
    takeFocus: Boolean,
) {
    val watchFocusRequester = remember { FocusRequester() }
    val favoriteFocusRequester = remember { FocusRequester() }
    val canWatchLive = detail.isLive && detail.playbackUrl != null

    // Landing here with nothing focused strands the remote: no arrow key has a
    // starting point to move from. Focus the live button when there is one,
    // else the favorite button — a channel can be offline and still have none.
    LaunchedEffect(detail.slug, canWatchLive, takeFocus) {
        // Coming back from a recording, focus belongs on the card the viewer
        // left, which the grid restores.
        if (!takeFocus) return@LaunchedEffect
        val target = if (canWatchLive) watchFocusRequester else favoriteFocusRequester
        runCatching { target.requestFocus() }
    }

    Column {
        AsyncImage(
            model = detail.bannerUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .background(KickColors.SurfaceElevated),
        )
        Row(
            modifier = Modifier.fillMaxWidth().offset(y = (-40).dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AsyncImage(
                model = detail.avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .border(3.dp, KickColors.Background, CircleShape),
            )
            Column(
                modifier = Modifier.padding(top = 40.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    detail.username,
                    color = KickColors.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "${formatFollowers(detail.followersCount)} takipçi",
                    color = KickColors.TextSecondary,
                    fontSize = 14.sp,
                )
            }
            if (canWatchLive) {
                val interactionSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { onWatchLive(detail.playbackUrl) },
                    scale = ButtonDefaults.scale(
                        scale = 1f,
                        focusedScale = 1f,
                        pressedScale = 1f,
                        disabledScale = 1f,
                        focusedDisabledScale = 1f,
                    ),
                    interactionSource = interactionSource,
                    modifier = Modifier
                        .padding(top = 40.dp)
                        .focusRequester(watchFocusRequester)
                        .focusBorder(interactionSource = interactionSource),
                ) {
                    Text("● Canlı İzle")
                }
            }
            FavoriteButton(
                isFavorite = isFavorite,
                onClick = onToggleFavorite,
                modifier = Modifier
                    .padding(top = 40.dp)
                    .focusRequester(favoriteFocusRequester),
            )
        }
        if (detail.isLive && detail.liveTitle != null) {
            Text(
                detail.liveTitle,
                color = KickColors.TextPrimary,
                fontSize = 16.sp,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun FavoriteButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = ButtonDefaults.colors(
            containerColor = if (isFavorite) KickColors.Accent else KickColors.Surface,
            contentColor = if (isFavorite) KickColors.AccentText else KickColors.TextPrimary,
            focusedContainerColor = if (isFavorite) KickColors.Accent else KickColors.SurfaceElevated,
            focusedContentColor = if (isFavorite) KickColors.AccentText else KickColors.TextPrimary,
        ),
        scale = ButtonDefaults.scale(
            scale = 1f,
            focusedScale = 1f,
            pressedScale = 1f,
            disabledScale = 1f,
            focusedDisabledScale = 1f,
        ),
        modifier = modifier.focusBorder(
            interactionSource = interactionSource,
            onAccent = isFavorite,
        ),
    ) {
        Text(if (isFavorite) "★ Favorilerden Çıkar" else "☆ Favorilere Ekle")
    }
}

@Composable
private fun TabChip(label: String, isSelected: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) KickColors.Accent else KickColors.Surface,
            focusedContainerColor = if (isSelected) KickColors.Accent else KickColors.SurfaceElevated,
            pressedContainerColor = if (isSelected) KickColors.Accent else KickColors.SurfaceElevated,
        ),
        scale = ClickableSurfaceDefaults.scale(
            scale = 1f,
            focusedScale = 1f,
            pressedScale = 1f,
            disabledScale = 1f,
            focusedDisabledScale = 1f,
        ),
        border = ClickableSurfaceDefaults.border(
            // A selected chip is already an accent fill, so an accent focus
            // border would vanish into it — flip to the contrasting colour.
            focusedBorder = Border(
                border = BorderStroke(
                    if (isSelected) 3.dp else 2.dp,
                    if (isSelected) KickColors.TextPrimary else KickColors.Accent,
                ),
                shape = RoundedCornerShape(20.dp),
            ),
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(20.dp)),
    ) {
        Text(
            label,
            color = if (isSelected) KickColors.AccentText else KickColors.TextPrimary,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
