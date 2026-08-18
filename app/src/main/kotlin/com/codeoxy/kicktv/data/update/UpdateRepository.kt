package com.codeoxy.kicktv.data.update

import android.util.Log
import com.codeoxy.kicktv.network.GitHubApi
import kotlinx.coroutines.CancellationException

private const val TAG = "UpdateRepository"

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
     * The newer release worth installing, or null when there is nothing to
     * offer — already current, no APK attached, or the check failed.
     *
     * Optional content per the fail-soft rule: a broken update check logs and
     * disappears. It never puts an error in front of someone who opened the
     * app to watch a stream.
     */
    suspend fun checkForUpdate(): AvailableUpdate? = try {
        resolveUpdate()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Update check failed", e)
        null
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
