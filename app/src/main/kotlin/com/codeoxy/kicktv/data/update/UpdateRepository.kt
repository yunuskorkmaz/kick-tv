package com.codeoxy.kicktv.data.update

import android.util.Log
import com.codeoxy.kicktv.BuildConfig
import com.codeoxy.kicktv.data.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

private const val TAG = "UpdateRepository"

/**
 * What a check came back with. "Nothing to install" and "the check did not
 * work" are different answers, and reporting the second as the first told
 * users they were up to date when they were not (see #53).
 */
sealed interface UpdateCheck {
    data class Available(val update: AvailableUpdate) : UpdateCheck
    data object UpToDate : UpdateCheck
    data object Failed : UpdateCheck

    /**
     * This build cannot install a release even if one exists, so it does not
     * ask. A debug APK is signed with the debug key and Android refuses to
     * replace it with anything signed differently — offering the update
     * would be inviting a failure that was certain from the start.
     */
    data object NotForThisBuild : UpdateCheck
}

data class AvailableUpdate(
    val versionName: String,
    val releaseNotes: String?,
    val downloadUrl: String,
    val sizeBytes: Long,
)

class UpdateRepository(
    private val api: UpdateApi,
    private val settings: SettingsRepository,
    /** `versionName` of the APK actually running, read from the package manager. */
    val installedVersionName: String,
    /** False for a debug build, which no release can be installed over. */
    val updatesSupported: Boolean = !BuildConfig.DEBUG,
) {
    /**
     * Optional content per the fail-soft rule: a broken update check logs and
     * stays off screen on launch. It never puts an error in front of someone
     * who opened the app to watch a stream — but it no longer claims the app
     * is current either, because someone who asked by hand deserves the
     * truth.
     */
    suspend fun checkForUpdate(): UpdateCheck = if (!updatesSupported) {
        UpdateCheck.NotForThisBuild
    } else try {
        resolveUpdate()?.let(UpdateCheck::Available) ?: UpdateCheck.UpToDate
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Update check failed", e)
        UpdateCheck.Failed
    }

    private suspend fun resolveUpdate(): AvailableUpdate? {
        val installed = AppVersion.parse(installedVersionName)
        if (installed == null) {
            Log.w(TAG, "Installed version '$installedVersionName' is not comparable, skipping check")
            return null
        }

        val baseUrl = settings.settings.first().updateServerUrl
        val release = api.latest(baseUrl)

        // Comparing here and only here. The server could have done it, but
        // then two languages would have to agree on what 1.10.0 > 1.9.0
        // means, and one of them would eventually be wrong.
        val candidate = AppVersion.parse(release.version)
        if (candidate == null) {
            Log.w(TAG, "Release tag '${release.version}' is not comparable, skipping")
            return null
        }
        if (candidate <= installed) return null

        return AvailableUpdate(
            versionName = candidate.toString(),
            releaseNotes = release.notes?.trim()?.takeIf { it.isNotEmpty() },
            // Absolute here so the installer does not need to know where the
            // update server is.
            downloadUrl = "${baseUrl.trimEnd('/')}/${release.downloadUrl.trimStart('/')}",
            sizeBytes = release.sizeBytes,
        )
    }
}
