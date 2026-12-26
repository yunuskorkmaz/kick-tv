package com.codeoxy.kicktv.feature.update

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.TvTextButton
import java.util.Locale

/**
 * The update state is one thing for the whole app: the launch check, this
 * dialog and the manual check in Ayarlar all have to see the same instance.
 * Scoping to the Activity rather than to a nav entry is what makes that true.
 */
@Composable
fun activityUpdateViewModel(): UpdateViewModel =
    hiltViewModel(LocalContext.current.findActivity())

private tailrec fun Context.findActivity(): ComponentActivity = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> error("Update UI must be hosted in a ComponentActivity")
}

/**
 * Full-screen prompt shown over whatever the user was doing when an update
 * turns up. Silent states draw nothing — a failed or empty check must not
 * put anything on screen.
 */
@Composable
fun UpdateOverlay(viewModel: UpdateViewModel = activityUpdateViewModel()) {
    val state by viewModel.state.collectAsState()

    val current = state
    val isDismissible = current !is UpdateUiState.Downloading
    when (current) {
        UpdateUiState.Idle,
        UpdateUiState.Checking,
        UpdateUiState.UpToDate,
        UpdateUiState.CheckFailed,
        // Settings says so in its own row; a dialog over the stream would be
        // telling the viewer about a build decision they did not make.
        UpdateUiState.NotForThisBuild,
        -> return
        else -> Unit
    }

    // The prompt owns the remote while it is up. It is a window of its own
    // because an overlay in the same window loses focus to whatever the screen
    // behind asks for once it has loaded.
    Dialog(
        onDismissRequest = viewModel::dismiss,
        properties = DialogProperties(
            dismissOnBackPress = isDismissible,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        // Somewhere for focus to land — otherwise the D-pad has nothing to act on.
        val actionFocusRequester = remember { FocusRequester() }
        LaunchedEffect(current::class) {
            runCatching { actionFocusRequester.requestFocus() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.8f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .background(KickColors.SurfaceElevated, RoundedCornerShape(12.dp))
                    .padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (current) {
                    is UpdateUiState.Available -> AvailableContent(
                        state = current,
                        onUpdate = viewModel::startDownload,
                        onDismiss = viewModel::dismiss,
                        actionFocusRequester = actionFocusRequester,
                    )

                    is UpdateUiState.Downloading -> DownloadingContent(progress = current.progress)

                    UpdateUiState.AwaitingConfirmation -> MessageContent(
                        title = "Kuruluma hazır",
                        message = "Sistemin kurulum ekranını onayla. Kurulum bitince uygulama yeniden açılır.",
                        actionLabel = "Tamam",
                        onAction = viewModel::dismiss,
                        actionFocusRequester = actionFocusRequester,
                    )


                    is UpdateUiState.Failed -> MessageContent(
                        title = "Güncelleme başarısız",
                        message = current.message,
                        actionLabel = "Kapat",
                        onAction = viewModel::dismiss,
                        actionFocusRequester = actionFocusRequester,
                    )

                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun AvailableContent(
    state: UpdateUiState.Available,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
    actionFocusRequester: FocusRequester,
) {
    Text(
        "Yeni sürüm: ${state.update.versionName}",
        color = KickColors.TextPrimary,
        style = MaterialTheme.typography.titleLarge,
    )
    state.update.releaseNotes?.let { notes ->
        Text(
            notes,
            color = KickColors.TextSecondary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
        )
    }
    state.update.sizeBytes.takeIf { it > 0 }?.let { bytes ->
        Text(
            "İndirilecek boyut: ${bytes.asMegabytes()}",
            color = KickColors.TextSecondary,
            style = MaterialTheme.typography.labelMedium,
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TvTextButton(
            text = "Güncelle",
            onClick = onUpdate,
            modifier = Modifier.focusRequester(actionFocusRequester),
        )
        TvTextButton(text = "Şimdi değil", onClick = onDismiss)
    }
}

@Composable
private fun DownloadingContent(progress: Float) {
    Text(
        "İndiriliyor",
        color = KickColors.TextPrimary,
        style = MaterialTheme.typography.titleLarge,
    )
    Text(
        "%${(progress * 100).toInt()}",
        color = KickColors.TextSecondary,
        style = MaterialTheme.typography.bodyMedium,
    )
    // Hand-drawn rather than a progress component: two boxes cost nothing to
    // animate on a low-RAM box.
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(KickColors.Surface, RoundedCornerShape(3.dp)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(6.dp)
                .background(KickColors.Accent, RoundedCornerShape(3.dp)),
        )
    }
}

@Composable
private fun MessageContent(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    actionFocusRequester: FocusRequester,
    onDismiss: (() -> Unit)? = null,
) {
    Text(
        title,
        color = KickColors.TextPrimary,
        style = MaterialTheme.typography.titleLarge,
    )
    Text(
        message,
        color = KickColors.TextSecondary,
        style = MaterialTheme.typography.bodyMedium,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TvTextButton(
            text = actionLabel,
            onClick = onAction,
            modifier = Modifier.focusRequester(actionFocusRequester),
        )
        onDismiss?.let { TvTextButton(text = "Vazgeç", onClick = it) }
    }
}

private fun Long.asMegabytes(): String =
    String.format(Locale.US, "%.1f MB", this / 1024.0 / 1024.0)
