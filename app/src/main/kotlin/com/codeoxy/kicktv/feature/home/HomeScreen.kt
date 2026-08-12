package com.codeoxy.kicktv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.focusBorder

@Composable
fun HomeScreen(
    onChannelClick: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val channels = viewModel.liveChannels.collectAsLazyPagingItems()
    val refreshState = channels.loadState.refresh
    val isError = refreshState is LoadState.Error

    val retryFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isError) {
        if (isError) {
            runCatching { retryFocusRequester.requestFocus() }
        }
    }

    // Without this the remote lands on the rail with nothing selected in the
    // grid, so arrow keys have nowhere to travel and the app feels frozen.
    val firstCardFocusRequester = remember { FocusRequester() }
    val hasItems = channels.itemCount > 0
    LaunchedEffect(hasItems) {
        if (hasItems) {
            runCatching { firstCardFocusRequester.requestFocus() }
        }
    }

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when {
            refreshState is LoadState.Error -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Yayınlar yüklenemedi", color = KickColors.TextSecondary)
                    val interactionSource = remember { MutableInteractionSource() }
                    Text(
                        text = "Yeniden Dene",
                        color = KickColors.TextPrimary,
                        modifier = Modifier
                            .focusRequester(retryFocusRequester)
                            .clickable(interactionSource = interactionSource, indication = null) { channels.retry() }
                            .focusBorder(interactionSource = interactionSource)
                            .background(KickColors.Surface, RoundedCornerShape(8.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            refreshState is LoadState.NotLoading && channels.itemCount == 0 -> {
                Text(
                    "Şu anda yayın bulunamadı",
                    color = KickColors.TextSecondary,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(count = channels.itemCount, key = channels.itemKey { it.slug }) { index ->
                        val channel = channels[index]
                        if (channel != null) {
                            LiveChannelCard(
                                channel = channel,
                                onClick = { onChannelClick(channel.slug) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (index == 0) Modifier.focusRequester(firstCardFocusRequester)
                                        else Modifier,
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}
