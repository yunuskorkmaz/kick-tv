package com.codeoxy.kicktv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.codeoxy.kicktv.core.theme.KickColors

@Composable
fun HomeScreen(
    onChannelClick: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val channels = viewModel.liveChannels.collectAsLazyPagingItems()

    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        modifier = Modifier.fillMaxSize().background(KickColors.Background).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(channels.itemCount) { index ->
            val channel = channels[index]
            if (channel != null) {
                LiveChannelCard(
                    channel = channel,
                    onClick = { onChannelClick(channel.slug) },
                    modifier = Modifier.aspectRatio(0.85f),
                )
            }
        }
    }
}
