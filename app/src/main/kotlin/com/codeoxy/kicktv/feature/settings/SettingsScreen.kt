package com.codeoxy.kicktv.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState

// Stub — app settings (playback/quality defaults, about) land in a later task.
@Composable
fun SettingsScreen() {
    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        EmptyState(
            "Ayarlar yakında",
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
