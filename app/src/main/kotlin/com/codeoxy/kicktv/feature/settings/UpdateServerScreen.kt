package com.codeoxy.kicktv.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors

/**
 * Where the app looks for new versions of itself.
 *
 * Editable because the alternative is the trap the build-time token was: the
 * day the address in the APK stops answering, every installed television is
 * stuck on the version it has, with no way to be told otherwise.
 */
@Composable
fun UpdateServerScreen(
    onDone: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KickColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            "Güncelleme sunucusu",
            color = KickColors.TextPrimary,
            style = MaterialTheme.typography.headlineMedium,
        )
        ServerAddressEditor(
            explanation = "Uygulamanın yeni sürümü sorduğu adres. Senkron sunucusundan ayrı bir " +
                "ayar: birini değiştirmek diğerini etkilemez. Boş bırakırsan varsayılana döner.",
            initial = settings.updateServerUrl,
            onSave = {
                viewModel.setUpdateServerUrl(it)
                onDone()
            },
            onCancel = onDone,
        )
    }
}
