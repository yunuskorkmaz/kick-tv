package com.codeoxy.kicktv.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.TvTextButton
import com.codeoxy.kicktv.feature.search.OnScreenKeyboard
import com.codeoxy.kicktv.feature.search.URL_ROWS

/**
 * Typing a server address with a remote control.
 *
 * Shared by the two addresses this app has, which are deliberately separate
 * settings: someone who moves sync to their own Worker for privacy must not
 * lose the ability to update by doing it
 * (`docs/decisions/0011-guncelleme-worker-uzerinden.md`).
 */
@Composable
fun ServerAddressEditor(
    explanation: String,
    initial: String,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var draft by rememberSaveable(initial) { mutableStateOf(initial) }
    val firstKey = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstKey.requestFocus() } }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            explanation,
            color = KickColors.TextSecondary,
            fontSize = 15.sp,
            modifier = Modifier.widthIn(max = 720.dp),
        )
        Text(
            draft.ifBlank { "(varsayılan)" },
            color = KickColors.TextPrimary,
            fontSize = 20.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.widthIn(max = 720.dp),
        )
        OnScreenKeyboard(
            onCharPress = { draft += it },
            onSpacePress = {},
            onBackspacePress = { draft = draft.dropLast(1) },
            onConfirmPress = { onSave(draft) },
            firstKeyFocusRequester = firstKey,
            rows = URL_ROWS,
            confirmLabel = "Kaydet",
            showSpace = false,
        )
        TvTextButton(text = "Vazgeç", onClick = onCancel)
    }
}
