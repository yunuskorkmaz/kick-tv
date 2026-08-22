package com.codeoxy.kicktv.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.data.settings.ChatDisplayMode
import com.codeoxy.kicktv.data.settings.FavoritesSortOrder
import com.codeoxy.kicktv.data.settings.MaxVideoQuality
import com.codeoxy.kicktv.feature.update.UpdateUiState
import com.codeoxy.kicktv.feature.update.UpdateViewModel
import com.codeoxy.kicktv.feature.sync.SyncViewModel
import com.codeoxy.kicktv.feature.update.activityUpdateViewModel

@Composable
fun SettingsScreen(
    onOpenSync: () -> Unit,
    onOpenUpdateServer: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    // Activity-scoped on purpose: a check started here has to reach the same
    // state the update prompt reads.
    updateViewModel: UpdateViewModel = activityUpdateViewModel(),
    syncViewModel: SyncViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsState()
    val syncState by syncViewModel.state.collectAsState()
    val updateState by updateViewModel.state.collectAsState()

    // Without this the remote lands on the rail with nothing selected here,
    // so arrow keys have nowhere to travel and the screen feels frozen.
    val firstRowFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstRowFocusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KickColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(
            "Ayarlar",
            color = KickColors.TextPrimary,
            style = MaterialTheme.typography.headlineMedium,
        )

        SettingSection(title = "Sohbet") {
            SettingRow(
                label = "Canlı yayında sohbeti otomatik aç",
                value = if (settings.chatEnabledByDefault) "Açık" else "Kapalı",
                onClick = { viewModel.toggleChatEnabledByDefault() },
                modifier = Modifier.focusRequester(firstRowFocusRequester),
            )
            ChatDisplayMode.entries.forEach { mode ->
                val isSelected = settings.chatDisplayMode == mode
                SettingRow(
                    label = mode.label(),
                    value = if (isSelected) "● Seçili" else "○",
                    isSelected = isSelected,
                    onClick = { viewModel.setChatDisplayMode(mode) },
                )
            }
        }

        SettingSection(title = "Görüntü") {
            MaxVideoQuality.entries.forEach { quality ->
                val isSelected = settings.maxVideoQuality == quality
                SettingRow(
                    label = quality.label(),
                    value = if (isSelected) "● Seçili" else "○",
                    isSelected = isSelected,
                    onClick = { viewModel.setMaxVideoQuality(quality) },
                )
            }
        }

        SettingSection(title = "Favoriler") {
            FavoritesSortOrder.entries.forEach { order ->
                val isSelected = settings.favoritesSortOrder == order
                SettingRow(
                    // Unselected rows still show a marker, so it reads as a
                    // pick-one group rather than a lone highlighted row.
                    label = order.label(),
                    value = if (isSelected) "● Seçili" else "○",
                    isSelected = isSelected,
                    onClick = { viewModel.setFavoritesSortOrder(order) },
                )
            }
        }

        SettingSection(title = "Senkron") {
            SettingRow(
                label = "Televizyonlar arası senkron",
                value = if (syncState.joined) "Açık" else "Kapalı",
                onClick = onOpenSync,
            )
        }

        SettingSection(title = "Uygulama") {
            SettingRow(
                label = "Sürüm ${updateViewModel.installedVersionName}",
                value = updateState.checkLabel(),
                onClick = { updateViewModel.checkNow() },
            )
            SettingRow(
                label = "Güncelleme sunucusu",
                value = "Değiştir",
                onClick = onOpenUpdateServer,
            )
        }
    }
}

/**
 * What the check row reports. The prompt itself handles everything from
 * "update found" onwards, so those states just leave the row idle.
 */
private fun UpdateUiState.checkLabel(): String = when (this) {
    UpdateUiState.Checking -> "Denetleniyor..."
    UpdateUiState.UpToDate -> "Güncel"
    UpdateUiState.CheckFailed -> "Denetlenemedi"
    UpdateUiState.NotForThisBuild -> "Debug sürüm — güncellenmez"
    is UpdateUiState.Available -> "Sürüm ${update.versionName} hazır"
    else -> "Güncellemeleri kontrol et"
}

private fun MaxVideoQuality.label(): String = when (this) {
    MaxVideoQuality.AUTO -> "Kaliteyi otomatik seç"
    MaxVideoQuality.P1080 -> "En fazla 1080p"
    MaxVideoQuality.P720 -> "En fazla 720p"
    MaxVideoQuality.P480 -> "En fazla 480p"
}

private fun ChatDisplayMode.label(): String = when (this) {
    ChatDisplayMode.OVERLAY -> "Sohbet yayının üstünde"
    ChatDisplayMode.THEATRE -> "Sohbet yanda (tiyatro modu)"
}

private fun FavoritesSortOrder.label(): String = when (this) {
    FavoritesSortOrder.LIVE_FIRST -> "Önce canlı olanlar"
    FavoritesSortOrder.ALPHABETICAL -> "Alfabetik"
}

@Composable
private fun SettingSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            color = KickColors.TextSecondary,
            style = MaterialTheme.typography.labelMedium,
        )
        content()
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused = interactionSource.collectIsFocusedAsState().value
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = KickColors.Surface,
            focusedContainerColor = KickColors.SurfaceElevated,
            pressedContainerColor = KickColors.SurfaceElevated,
        ),
        // No scale on focus — border + glow only, per the low-RAM performance constraint.
        scale = ClickableSurfaceDefaults.scale(
            scale = 1f,
            focusedScale = 1f,
            pressedScale = 1f,
            disabledScale = 1f,
            focusedDisabledScale = 1f,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, KickColors.Accent),
                shape = RoundedCornerShape(8.dp),
            ),
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        modifier = modifier
            .widthIn(max = 620.dp)
            .fillMaxWidth()
            .drawBehind {
                if (isFocused) {
                    drawRoundRect(
                        color = KickColors.Accent.copy(alpha = 0.25f),
                        cornerRadius = CornerRadius(12.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            },
    ) {
        Row(
            modifier = Modifier
                // tv-material swallows touch, so the tap handler sits on the
                // content, which sees the pointer first — keeps mouse clicks
                // working on emulator.
                .pointerInput(Unit) { detectTapGestures { onClick() } }
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                color = KickColors.TextPrimary,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (value.isNotEmpty()) {
                Text(
                    value,
                    color = if (isSelected) KickColors.Accent else KickColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
