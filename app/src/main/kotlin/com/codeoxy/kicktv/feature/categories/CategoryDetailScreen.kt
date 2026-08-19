package com.codeoxy.kicktv.feature.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.data.channels.LiveChannel
import com.codeoxy.kicktv.core.ui.ConfirmDialog
import com.codeoxy.kicktv.core.ui.EmptyState
import com.codeoxy.kicktv.core.ui.AppendErrorRow
import com.codeoxy.kicktv.core.ui.AppendLoadingRow
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.LoadingState
import com.codeoxy.kicktv.core.ui.rememberGridFocus
import com.codeoxy.kicktv.feature.home.LiveChannelCard
import com.codeoxy.kicktv.feature.home.LiveChannelGridCells

// Reuses the Home card component per the design spec — a category's live
// grid is the same card, just filtered by subcategory slug.
@Composable
fun CategoryDetailScreen(
    slug: String,
    categoryName: String,
    onChannelClick: (String) -> Unit,
    viewModel: CategoryDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(slug) { viewModel.load(slug) }

    val channels = viewModel.liveChannels.collectAsLazyPagingItems()
    val favoriteSlugs by viewModel.favoriteSlugs.collectAsState()

    // Held down on a card. Asked rather than done, the same way dropping one
    // from the favourites list is asked — a held button should never be
    // enough to change what is saved.
    var pendingFavorite by remember { mutableStateOf<LiveChannel?>(null) }
    val refreshState = channels.loadState.refresh

    val gridFocus = rememberGridFocus()
    val hasItems = channels.itemCount > 0
    val showsError = refreshState is LoadState.Error
    // Keyed on the dialog closing too: answering it leaves nothing focused,
    // and focus then falls to the rail — the very thing the grid's focus
    // memory exists to prevent.
    LaunchedEffect(hasItems, showsError, pendingFavorite == null) {
        if (hasItems && !showsError && pendingFavorite == null) gridFocus.restore()
    }

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when {
            refreshState is LoadState.Error -> {
                ErrorState(
                    message = "Yayınlar yüklenemedi",
                    onRetry = { channels.retry() },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            refreshState is LoadState.Loading && channels.itemCount == 0 -> {
                LoadingState(
                    "Yayınlar yükleniyor",
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            refreshState is LoadState.NotLoading && channels.itemCount == 0 -> {
                EmptyState(
                    "Bu kategoride canlı yayın yok",
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            else -> {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    // Plain Text, never focusable — the first card has to stay
                    // the D-pad entry point for this screen.
                    Text(
                        text = categoryName,
                        style = MaterialTheme.typography.titleLarge,
                        color = KickColors.TextPrimary,
                        modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
                    )
                    LazyVerticalGrid(
                        columns = LiveChannelGridCells,
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(count = channels.itemCount, key = channels.itemKey { it.slug }) { index ->
                            val channel = channels[index]
                            if (channel != null) {
                                LiveChannelCard(
                                    channel = channel,
                                    onClick = { onChannelClick(channel.slug) },
                                    onLongClick = { pendingFavorite = channel },
                                    isFavorite = channel.slug in favoriteSlugs,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(gridFocus.itemModifier(index, channels.itemCount)),
                                )
                            }
                        }

                        // The next page's state, as a row at the end of the
                        // grid. Without it a failed append just stops the grid
                        // growing with nothing said and no way to ask again.
                        when (channels.loadState.append) {
                            is LoadState.Loading -> item(
                                key = "append_loading",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                AppendLoadingRow()
                            }
                            is LoadState.Error -> item(
                                key = "append_error",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                AppendErrorRow(onRetry = { channels.retry() })
                            }
                            else -> Unit
                        }
                    }

                }
            }
        }

        pendingFavorite?.let { channel ->
            val isFavorite = channel.slug in favoriteSlugs
            ConfirmDialog(
                title = channel.broadcasterName,
                message = if (isFavorite) "Favorilerden çıkarılsın mı?" else "Favorilere eklensin mi?",
                confirmLabel = if (isFavorite) "Favorilerden Çıkar" else "Favorilere Ekle",
                onConfirm = {
                    viewModel.toggleFavorite(channel)
                    pendingFavorite = null
                },
                onDismiss = { pendingFavorite = null },
            )
        }
    }
}
