package com.codeoxy.kicktv.data.update

import android.util.Log
import com.codeoxy.kicktv.network.GitHubApi
import kotlinx.coroutines.CancellationException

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
}

data class AvailableUpdate(
    val versionName: String,
    val releaseNotes: String?,
    val downloadUrl: String,
    val sizeBytes: Long,
)

class UpdateRepository(
    private val gitHubApi: GitHubApi,
    /** `versionName` of the APK actually running, read from the package manager. */
    val installedVersionName: String,
) {
    /**
     * Optional content per the fail-soft rule: a broken update check logs and
     * stays off screen on launch. It never puts an error in front of someone
     * who opened the app to watch a stream — but it no longer claims the app
     * is current either, because someone who asked by hand deserves the
     * truth.
     */
    suspend fun checkForUpdate(): UpdateCheck = try {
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

        val release = gitHubApi.getLatestRelease()
        if (release.draft || release.prerelease) return null

        val candidate = AppVersion.parse(release.tag_name)
        if (candidate == null) {
            Log.w(TAG, "Release tag '${release.tag_name}' is not comparable, skipping")
            return null
        }
        if (candidate <= installed) return null

        val apk = release.assets.firstOrNull { it.name?.endsWith(".apk", ignoreCase = true) == true }
        if (apk == null) {
            Log.w(TAG, "Release ${release.tag_name} has no APK asset, skipping")
            return null
        }
        val downloadUrl = apk.url?.takeIf { it.isNotBlank() }
            ?: apk.browser_download_url?.takeIf { it.isNotBlank() }
        if (downloadUrl == null) {
            Log.w(TAG, "Release ${release.tag_name} has no APK download URL, skipping")
            return null
        }

        return AvailableUpdate(
            versionName = candidate.toString(),
            releaseNotes = release.body?.trim()?.takeIf { it.isNotEmpty() },
            downloadUrl = downloadUrl,
            sizeBytes = apk.size,
        )
    }
}
