package com.codeoxy.kicktv.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "ApkInstaller"
private const val SESSION_FILE_NAME = "update.apk"
private const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
private const val DOWNLOAD_READ_TIMEOUT_MINUTES = 5L

sealed interface InstallOutcome {
    /** APK streamed in and committed; the system's confirmation prompt is next. */
    data object HandedToSystem : InstallOutcome

    /** The box won't let us install anything until the user allows it. */
    data object NeedsUnknownSourcesPermission : InstallOutcome

    data class Failed(val message: String) : InstallOutcome
}

/**
 * Downloads a release APK and hands it to the system installer.
 *
 * The bytes stream straight into a [PackageInstaller] session rather than
 * through a temp file: it avoids writing a second copy of the APK onto a TV
 * box that may be short on storage, needs no FileProvider, and because the
 * session is only committed after the whole stream lands, a download that
 * dies halfway can never reach the package manager.
 */
class ApkInstaller(
    private val context: Context,
    okHttpClient: OkHttpClient,
) {
    // The shared client's read timeout is tuned for small JSON calls; an APK
    // over a slow TV connection needs a longer one. Derived rather than new,
    // so the connection pool and dispatcher stay shared.
    private val downloadClient: OkHttpClient = okHttpClient.newBuilder()
        .readTimeout(DOWNLOAD_READ_TIMEOUT_MINUTES, TimeUnit.MINUTES)
        .build()

    /**
     * Whether the user has allowed this app to install packages. Below API 26
     * this is a single system-wide setting with no per-app query, so we report
     * true and let the system prompt be the gate.
     */
    fun canInstallPackages(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    /**
     * Sends the user to wherever this box lets them grant install permission.
     * Returns false when neither screen exists — which does happen on stripped
     * TV firmware, and is the one case the UI has to explain in words instead.
     */
    fun openUnknownSourcesSettings(): Boolean {
        val destinations = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            }
            // Plenty of TV boxes ship without the per-app screen; the security
            // page is the next best place to drop the user.
            add(Intent(Settings.ACTION_SECURITY_SETTINGS))
            add(Intent(Settings.ACTION_SETTINGS))
        }
        return destinations.any { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.isSuccess
        }
    }

    /**
     * [onProgress] reports 0f..1f, at most once per whole percent — a 64KB
     * buffer over a 30MB APK would otherwise emit hundreds of updates the UI
     * has no use for.
     */
    suspend fun downloadAndInstall(
        update: AvailableUpdate,
        onProgress: (Float) -> Unit,
    ): InstallOutcome = withContext(Dispatchers.IO) {
        if (!canInstallPackages()) return@withContext InstallOutcome.NeedsUnknownSourcesPermission

        val installer = context.packageManager.packageInstaller
        var sessionId = -1
        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(context.packageName)
            if (update.sizeBytes > 0) params.setSize(update.sizeBytes)
            sessionId = installer.createSession(params)

            installer.openSession(sessionId).use { session ->
                streamApkInto(session, update, onProgress)
                session.commit(installStatusSender(sessionId))
            }
            InstallOutcome.HandedToSystem
        } catch (e: CancellationException) {
            if (sessionId != -1) runCatching { installer.abandonSession(sessionId) }
            throw e
        } catch (e: Exception) {
            if (sessionId != -1) runCatching { installer.abandonSession(sessionId) }
            Log.w(TAG, "Update install failed", e)
            InstallOutcome.Failed(e.message ?: "Bilinmeyen hata")
        }
    }

    private fun streamApkInto(
        session: PackageInstaller.Session,
        update: AvailableUpdate,
        onProgress: (Float) -> Unit,
    ) {
        val request = Request.Builder()
            .url(update.downloadUrl)
            // The update server answers with a redirect to GitHub's own
            // storage, which OkHttp follows. Nothing is attached to the
            // request: the credential that reads the release lives on the
            // server now (see 0011).
            .header("Accept", "application/octet-stream")
            .build()
        downloadClient.newCall(request).execute().use { response ->
            val body = response.body
            if (!response.isSuccessful || body == null) {
                throw IOException("Download failed with HTTP ${response.code}")
            }
            // Content-Length beats the release metadata's size when both are
            // present; either can be absent, in which case progress is
            // unknown and stays at zero rather than being faked.
            val total = body.contentLength().takeIf { it > 0 } ?: update.sizeBytes

            session.openWrite(SESSION_FILE_NAME, 0, total).use { out ->
                val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                var written = 0L
                var lastPercent = -1
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            val percent = ((written * 100) / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent / 100f)
                            }
                        }
                    }
                }
                if (total > 0 && written < total) {
                    throw IOException("Download ended early at $written of $total bytes")
                }
                session.fsync(out)
            }
        }
    }

    private fun installStatusSender(sessionId: Int): IntentSender {
        val intent = Intent(context, InstallResultReceiver::class.java)
        // The package manager writes its status extras into this intent, so
        // it cannot be immutable.
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, sessionId, intent, flags).intentSender
    }
}
