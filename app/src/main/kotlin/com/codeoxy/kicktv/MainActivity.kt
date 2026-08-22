package com.codeoxy.kicktv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.codeoxy.kicktv.core.theme.KickTheme
import com.codeoxy.kicktv.feature.update.UpdateOverlay
import com.codeoxy.kicktv.feature.update.activityUpdateViewModel
import com.codeoxy.kicktv.navigation.KickNavHost
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.codeoxy.kicktv.data.sync.SyncScheduler
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var syncScheduler: SyncScheduler

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KickTheme {
                // Hosted above the nav host so the prompt can appear over any
                // screen, and held at the Activity so the manual check in
                // Settings drives the same state.
                val updateViewModel = activityUpdateViewModel()
                LaunchedEffect(Unit) { updateViewModel.checkOnLaunch() }

                // Coming to the front is the moment to find out what the
                // other TVs did while this one was off. With no space
                // joined this is a no-op that never touches the network.
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    syncScheduler.start()
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_START) syncScheduler.syncNow()
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                Box(Modifier.fillMaxSize()) {
                    KickNavHost()
                    UpdateOverlay(updateViewModel)
                }
            }
        }
    }
}
