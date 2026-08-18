package com.codeoxy.kicktv.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.UiState

/**
 * [onChannelClick] carries the live flag because the destination depends on
 * it: a channel that is broadcasting goes straight into the stream, while an
 * offline one has nothing to play and opens its profile instead.
 */
private const val FAVORITES_COLUMNS = 3

@Composable
fun FavoritesScreen(
    onChannelClick: (slug: String, isLive: Boolean) -> Unit,
    onBrowseLive: () -> Unit,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when (val current = state) {
            is UiState.Loading -> {
                Text("Yükleniyor...", color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
            }
            is UiState.Error -> {
                ErrorState(
                    message = current.message,
                    onRetry = { viewModel.retry() },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            is UiState.Success -> {
                val favorites = current.data
                if (favorites.isEmpty()) {
                    EmptyState(
                        message = "Henüz favori kanalınız yok",
                        actionLabel = "Canlı Yayınlara Göz At",
                        onAction = onBrowseLive,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    FavoritesList(favorites = favorites, onChannelClick = onChannelClick)
                }
            }
        }
    }
}

@Composable
private fun FavoritesList(
    favorites: List<FavoriteChannelStatus>,
    onChannelClick: (slug: String, isLive: Boolean) -> Unit,
) {
    val liveChannels = favorites.filter { it.isLive }
    val offlineChannels = favorites.filter { !it.isLive }
    val firstRowSlug = (liveChannels.firstOrNull() ?: offlineChannels.firstOrNull())?.slug

    // Without this the remote lands on the rail with nothing selected in the
    // list, so arrow keys have nowhere to travel and the app feels frozen.
    val firstRowFocusRequester = remember { FocusRequester() }
    LaunchedEffect(firstRowSlug) {
        if (firstRowSlug != null) {
            runCatching { firstRowFocusRequester.requestFocus() }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(FAVORITES_COLUMNS),
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (liveChannels.isNotEmpty()) {
            // Headers span the row so the live/offline grouping still reads as
            // two sections rather than two cells in a grid of channels.
            item(key = "header_live", span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader("Canlı")
            }
            items(liveChannels, key = { it.slug }) { status ->
                FavoriteChannelRow(
                    status = status,
                    onClick = { onChannelClick(status.slug, status.isLive) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (status.slug == firstRowSlug) Modifier.focusRequester(firstRowFocusRequester)
                            else Modifier,
                        ),
                )
            }
        }
        if (offlineChannels.isNotEmpty()) {
            item(key = "header_offline", span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader("Çevrimdışı")
            }
            items(offlineChannels, key = { it.slug }) { status ->
                FavoriteChannelRow(
                    status = status,
                    onClick = { onChannelClick(status.slug, status.isLive) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (status.slug == firstRowSlug) Modifier.focusRequester(firstRowFocusRequester)
                            else Modifier,
                        ),
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        color = KickColors.TextSecondary,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}
