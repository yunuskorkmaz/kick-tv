package com.codeoxy.kicktv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.codeoxy.kicktv.core.theme.KickTheme
import com.codeoxy.kicktv.navigation.KickNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KickTheme {
                KickNavHost()
            }
        }
    }
}
