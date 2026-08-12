package com.codeoxy.kicktv.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.core.ui.focusBorder

@Composable
fun ProfileScreen(
    slug: String,
    onWatchLive: (playbackUrl: String) -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(slug) { viewModel.load(slug) }

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when (val current = state) {
            is UiState.Loading -> Text("Yükleniyor...", color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> Text(current.message, color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
            is UiState.Success -> {
                val detail = current.data
                Column(Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = detail.bannerUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                    )
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = detail.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.aspectRatio(1f).height(64.dp).clip(CircleShape),
                        )
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(detail.username, color = KickColors.TextPrimary, fontSize = 20.sp)
                            Text("${detail.followersCount} takipçi", color = KickColors.TextSecondary, fontSize = 13.sp)
                        }
                        if (detail.isLive && detail.playbackUrl != null) {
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
                                    .padding(start = 24.dp)
                                    .focusBorder(interactionSource = interactionSource),
                            ) {
                                Text("Canlı İzle")
                            }
                        }
                    }
                }
            }
        }
    }
}
