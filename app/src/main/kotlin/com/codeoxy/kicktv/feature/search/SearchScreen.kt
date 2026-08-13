package com.codeoxy.kicktv.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState

// Stub — D-pad on-screen keyboard (A-Z + space/delete/confirm) + result grid
// lands in a later task; KickWebApi.search() is already wired.
@Composable
fun SearchScreen() {
    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        EmptyState(
            "Arama yakında",
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
