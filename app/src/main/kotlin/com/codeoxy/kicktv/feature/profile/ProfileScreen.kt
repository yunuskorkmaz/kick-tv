package com.codeoxy.kicktv.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.core.ui.focusBorder

private fun formatFollowers(count: Int): String = when {
    count >= 1_000_000 -> "%.1fM".format(count / 1_000_000f)
    count >= 1_000 -> "%.1fK".format(count / 1_000f)
    else -> count.toString()
}

@Composable
fun ProfileScreen(
    slug: String,
    onWatchLive: (playbackUrl: String) -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val watchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(slug) { viewModel.load(slug) }

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when (val current = state) {
            is UiState.Loading -> Text("Yükleniyor...", color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> ErrorState(
                message = current.message,
                onRetry = { viewModel.load(slug) },
                modifier = Modifier.align(Alignment.Center),
            )
            is UiState.Success -> {
                val detail = current.data
                Column(Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = detail.bannerUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp)
                            .offset(y = (-40).dp),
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
                        if (detail.isLive && detail.playbackUrl != null) {
                            val interactionSource = remember { MutableInteractionSource() }
                            // Landing here with nothing focused strands the remote:
                            // no arrow key has a starting point to move from.
                            LaunchedEffect(detail.slug) {
                                runCatching { watchFocusRequester.requestFocus() }
                            }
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
                    }
                    if (detail.isLive && detail.liveTitle != null) {
                        Text(
                            detail.liveTitle,
                            color = KickColors.TextPrimary,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(horizontal = 32.dp),
                        )
                    }
                }
            }
        }
    }
}
