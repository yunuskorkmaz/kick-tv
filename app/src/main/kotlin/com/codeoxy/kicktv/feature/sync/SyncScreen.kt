package com.codeoxy.kicktv.feature.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.LoadingState
import com.codeoxy.kicktv.core.ui.TvTextButton
import com.codeoxy.kicktv.data.sync.JoinMode
import com.codeoxy.kicktv.data.sync.PAIRING_CODE_LENGTH
import com.codeoxy.kicktv.data.sync.SyncOutcome
import com.codeoxy.kicktv.data.sync.asDisplayedCode
import com.codeoxy.kicktv.data.sync.looksLikePairingCode
import com.codeoxy.kicktv.feature.search.OnScreenKeyboard
import com.codeoxy.kicktv.feature.search.PAIRING_CODE_ROWS
import com.codeoxy.kicktv.feature.settings.ServerAddressEditor

/**
 * Everything about the space this TV is in, on one screen.
 *
 * Sync is off until someone comes here: with no space, not a byte leaves the
 * device. That is why there is no separate switch — being in a space is the
 * switch.
 */
@Composable
fun SyncScreen(viewModel: SyncViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KickColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("Senkron", color = KickColors.TextPrimary, style = MaterialTheme.typography.headlineMedium)

        when (val step = state.step) {
            is SyncStep.Working -> LoadingState(step.message)

            is SyncStep.Failed -> FailedStep(step.message, onBack = viewModel::back)

            is SyncStep.ShowingCode -> ShowingCodeStep(step.code, onDone = viewModel::back)

            SyncStep.ChoosingJoinMode -> ChoosingJoinModeStep(viewModel::chooseJoinMode)

            is SyncStep.EnteringCode -> EnteringCodeStep(
                onSubmit = { code -> viewModel.submitCode(code, step.mode) },
                onCancel = viewModel::back,
            )

            is SyncStep.EditingServer -> EditingServerStep(
                initial = step.draft,
                onSave = viewModel::setServerUrl,
                onCancel = viewModel::back,
            )

            SyncStep.Overview -> OverviewStep(state, viewModel)
        }
    }
}

@Composable
private fun OverviewStep(state: SyncUiState, viewModel: SyncViewModel) {
    val firstAction = remember { FocusRequester() }
    LaunchedEffect(state.joined) {
        runCatching { firstAction.requestFocus() }
    }

    Explanation(
        if (state.joined) {
            "Bu televizyon bir alanda. Favoriler ve kaldığın yerler, aynı alandaki " +
                "diğer televizyonlarla paylaşılıyor. Kalite gibi ayarlar bu cihaza özel kalır."
        } else {
            "Favorilerini ve kaldığın yerleri kendi televizyonların arasında paylaş. " +
                "Hesap yok: ilk televizyonda bir alan oluşturuyorsun, diğerlerine sekiz " +
                "karakterlik bir kodla katılıyorsun. Sunucu ne izlediğini göremez."
        },
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.joined) {
            TvTextButton(
                text = "Cihaz ekle",
                onClick = viewModel::addDevice,
                modifier = Modifier.focusRequester(firstAction),
            )
            TvTextButton(text = "Şimdi senkronla", onClick = viewModel::syncNow)
            TvTextButton(text = "Bu televizyonu alandan çıkar", onClick = viewModel::leaveSpace)
        } else {
            TvTextButton(
                text = "Yeni alan oluştur",
                onClick = viewModel::createSpace,
                modifier = Modifier.focusRequester(firstAction),
            )
            TvTextButton(text = "Var olan alana katıl", onClick = viewModel::startJoin)
        }
    }

    if (state.joined) {
        Detail("Durum", state.outcome.label())
        // Enough of the id to tell two spaces apart when something looks
        // wrong, and not so much that it invites being read aloud.
        state.syncId?.let { Detail("Alan", it.take(8)) }
    }

    ServerUrlRow(state.serverUrl, viewModel::editServerUrl)
}

@Composable
private fun ShowingCodeStep(code: String, onDone: () -> Unit) {
    val done = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { done.requestFocus() } }

    Explanation(
        "Diğer televizyonda Ayarlar → Senkron → \"Var olan alana katıl\" de ve bu kodu gir. " +
            "Kod beş dakika geçerli ve bir kez kullanılıyor. Bu televizyonu kapatabilirsin; " +
            "kod zaten bırakıldı.",
    )
    Text(
        code.asDisplayedCode(),
        color = KickColors.Accent,
        fontSize = 64.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
    )
    TvTextButton(text = "Tamam", onClick = onDone, modifier = Modifier.focusRequester(done))
}

@Composable
private fun ChoosingJoinModeStep(onChoose: (JoinMode) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Explanation(
        "Bu televizyonda zaten favoriler var. Alana katılırken onlara ne olsun?",
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TvTextButton(
            text = "Birleştir — ikisi de kalsın",
            onClick = { onChoose(JoinMode.MERGE) },
            modifier = Modifier.focusRequester(first),
        )
        TvTextButton(
            text = "Alandakini indir — bu televizyondaki silinsin",
            onClick = { onChoose(JoinMode.REPLACE) },
        )
    }
}

@Composable
private fun EnteringCodeStep(onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val firstKey = remember { FocusRequester() }
    // Nothing else on this step takes focus, so without this the screen
    // composes with the remote pointing at nothing.
    LaunchedEffect(Unit) { runCatching { firstKey.requestFocus() } }

    Explanation("Diğer televizyondaki kodu gir. Sil tuşu son karakteri geri alır.")
    PairingCodeDisplay(code)
    Text(
        if (code.length < PAIRING_CODE_LENGTH) {
            "${PAIRING_CODE_LENGTH - code.length} karakter kaldı"
        } else {
            "Katıl'a bas"
        },
        color = KickColors.TextSecondary,
        fontSize = 13.sp,
    )
    OnScreenKeyboard(
        // Full is full: a ninth press is nothing, not a silently dropped
        // character that leaves the viewer wondering what they typed.
        onCharPress = { if (code.length < PAIRING_CODE_LENGTH) code += it },
        onSpacePress = {},
        onBackspacePress = { code = code.dropLast(1) },
        onConfirmPress = { if (code.looksLikePairingCode()) onSubmit(code) },
        firstKeyFocusRequester = firstKey,
        rows = PAIRING_CODE_ROWS,
        confirmLabel = "Katıl",
        showSpace = false,
        confirmEnabled = code.looksLikePairingCode(),
    )
    TvTextButton(text = "Vazgeç", onClick = onCancel)
}

@Composable
private fun FailedStep(message: String, onBack: () -> Unit) {
    val back = remember { FocusRequester() }
    // The retry button leaving composition with focus on it is how a screen
    // ends up with nothing focused at all — so the replacement asks for it.
    LaunchedEffect(Unit) { runCatching { back.requestFocus() } }

    Text(message, color = KickColors.TextPrimary, fontSize = 16.sp)
    TvTextButton(text = "Geri", onClick = onBack, modifier = Modifier.focusRequester(back))
}

@Composable
private fun ServerUrlRow(url: String, onEdit: () -> Unit) {
    Detail("Sunucu", url)
    TvTextButton(text = "Sunucu adresini değiştir", onClick = onEdit)
}

@Composable
private fun EditingServerStep(initial: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    ServerAddressEditor(
        explanation = "Kendi Worker'ını çalıştırıyorsan adresini buraya yaz. Güncelleme " +
            "sunucusundan ayrı bir ayar. Boş bırakırsan varsayılana döner.",
        initial = initial,
        onSave = onSave,
        onCancel = onCancel,
    )
}

@Composable
private fun Explanation(text: String) {
    Text(
        text,
        color = KickColors.TextSecondary,
        fontSize = 15.sp,
        modifier = Modifier.widthIn(max = 720.dp),
    )
}

@Composable
private fun Detail(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = KickColors.TextSecondary, fontSize = 14.sp)
        Text(value, color = KickColors.TextPrimary, fontSize = 14.sp)
    }
}

private fun SyncOutcome.label(): String = when (this) {
    SyncOutcome.OFF -> "Kapalı"
    SyncOutcome.UP_TO_DATE -> "Güncel"
    SyncOutcome.SYNCED -> "Senkronlandı"
    SyncOutcome.FAILED -> "Senkronlanamadı"
}
