package com.codeoxy.kicktv.feature.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState

// Stub — category grid + live-channels-in-category drill-down land in a
// later task. Kept as its own screen (not an inline placeholder string) so
// NavRail focus lands on a real destination rather than static text.
@Composable
fun CategoriesScreen() {
    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        EmptyState(
            "Kategoriler yakında",
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
