package com.codeoxy.kicktv.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.UiState

@Composable
fun SearchScreen(
    onChannelClick: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsState()
    val state by viewModel.state.collectAsState()

    Row(Modifier.fillMaxSize().background(KickColors.Background).padding(16.dp)) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            QueryField(query = query)
            OnScreenKeyboard(
                onCharPress = viewModel::appendChar,
                onSpacePress = viewModel::appendSpace,
                onBackspacePress = viewModel::backspace,
                onConfirmPress = viewModel::submit,
            )
        }
        Box(
            modifier = Modifier.fillMaxSize().padding(start = 24.dp),
        ) {
            when (val current = state) {
                null -> EmptyState(
                    "Aramak için klavyeyi kullanın",
                    modifier = Modifier.align(Alignment.Center),
                )
                is UiState.Loading -> {
                    Text("Aranıyor...", color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
                }
                is UiState.Error -> {
                    ErrorState(
                        message = current.message,
                        onRetry = viewModel::submit,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                is UiState.Success -> {
                    if (current.data.isEmpty()) {
                        EmptyState(
                            "\"$query\" için sonuç bulunamadı",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(current.data, key = { it.slug }) { result ->
                                SearchResultRow(
                                    result = result,
                                    onClick = { onChannelClick(result.slug) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueryField(query: String) {
    Text(
        text = query.ifEmpty { "Kanal ara..." },
        color = if (query.isEmpty()) KickColors.TextSecondary else KickColors.TextPrimary,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .background(KickColors.Surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
