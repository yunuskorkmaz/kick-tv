package com.codeoxy.kicktv.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState

// Stub — local DataStore-backed favorites list (live-on-top grouping) lands
// in a later task, once FavoritesRepository has a ViewModel consumer.
@Composable
fun FavoritesScreen() {
    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        EmptyState(
            "Henüz favori kanalınız yok",
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
