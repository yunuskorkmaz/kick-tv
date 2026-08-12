package com.codeoxy.kicktv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.theme.KickTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KickTheme {
                Box(Modifier.fillMaxSize().background(KickColors.Background))
            }
        }
    }
}
