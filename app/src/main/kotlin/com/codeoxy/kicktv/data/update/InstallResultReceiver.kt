package com.codeoxy.kicktv.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log

private const val TAG = "InstallResultReceiver"

/**
 * Where [PackageInstaller] reports back after a session is committed.
 *
 * The step that matters is `STATUS_PENDING_USER_ACTION`: an app without
 * privileged install rights never installs anything by itself, it only gets
 * handed the system's own confirmation activity to launch. Nothing reaches
 * the package manager until the user accepts that prompt.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirmation = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirmation == null) {
                    Log.w(TAG, "Install is pending user action but carried no confirmation intent")
                    return
                }
                // Launched from a receiver, so it needs its own task.
                confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirmation) }
                    .onFailure { Log.w(TAG, "Could not show the install confirmation", it) }
            }

            PackageInstaller.STATUS_SUCCESS ->
                Log.i(TAG, "Update installed")

            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Log.w(TAG, "Install did not complete (status $status): $message")
            }
        }
    }
}
