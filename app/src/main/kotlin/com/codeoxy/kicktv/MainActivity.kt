package com.codeoxy.kicktv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.codeoxy.kicktv.core.theme.KickTheme
import com.codeoxy.kicktv.feature.update.UpdateOverlay
import com.codeoxy.kicktv.feature.update.activityUpdateViewModel
import com.codeoxy.kicktv.navigation.KickNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KickTheme {
                // Hosted above the nav host so the prompt can appear over any
                // screen, and held at the Activity so the manual check in
                // Settings drives the same state.
                val updateViewModel = activityUpdateViewModel()
                LaunchedEffect(Unit) { updateViewModel.checkOnLaunch() }

                Box(Modifier.fillMaxSize()) {
                    KickNavHost()
                    UpdateOverlay(updateViewModel)
                }
            }
        }
    }
}
