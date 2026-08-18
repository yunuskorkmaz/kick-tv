package com.codeoxy.kicktv.data.update

import com.codeoxy.kicktv.network.GitHubApi
import com.codeoxy.kicktv.network.dto.GitHubAssetDto
import com.codeoxy.kicktv.network.dto.GitHubReleaseDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

private class FakeGitHubApi(
    private val release: GitHubReleaseDto? = null,
    private val throwOnCall: Boolean = false,
) : GitHubApi {
    override suspend fun getLatestRelease(): GitHubReleaseDto {
        if (throwOnCall) throw IOException("boom")
        return release!!
    }
}

private fun release(
    tag: String?,
    assetName: String? = "kick-tv-release.apk",
    downloadUrl: String? = "https://github.com/yunuskorkmaz/kick-tv/releases/download/x/app.apk",
    size: Long = 12_582_912,
    body: String? = "Yeni: otomatik güncelleme",
    draft: Boolean = false,
    prerelease: Boolean = false,
) = GitHubReleaseDto(
    tag_name = tag,
    body = body,
    draft = draft,
    prerelease = prerelease,
    assets = listOf(GitHubAssetDto(name = assetName, browser_download_url = downloadUrl, size = size)),
)

class UpdateRepositoryTest {

    @Test
    fun `offers the release when it is newer than what is installed`() = runTest {
        val repo = UpdateRepository(FakeGitHubApi(release("v1.1.0")), installedVersionName = "1.0.0")

        val update = repo.checkForUpdate()

        assertEquals("1.1.0", update?.versionName)
        assertEquals("Yeni: otomatik güncelleme", update?.releaseNotes)
        assertEquals(12_582_912L, update?.sizeBytes)
    }

    @Test
    fun `offers nothing when the release matches the installed version`() = runTest {
        val repo = UpdateRepository(FakeGitHubApi(release("v1.0.0")), installedVersionName = "1.0.0")

        assertNull(repo.checkForUpdate())
    }

    @Test
    fun `offers nothing when the release is older than what is installed`() = runTest {
        val repo = UpdateRepository(FakeGitHubApi(release("v0.9.0")), installedVersionName = "1.0.0")

        assertNull(repo.checkForUpdate())
    }

    @Test
    fun `compares numerically so 1_10_0 beats 1_9_0`() = runTest {
        val repo = UpdateRepository(FakeGitHubApi(release("v1.10.0")), installedVersionName = "1.9.0")

        assertEquals("1.10.0", repo.checkForUpdate()?.versionName)
    }

    @Test
    fun `returns null instead of throwing when the endpoint fails`() = runTest {
        val repo = UpdateRepository(FakeGitHubApi(throwOnCall = true), installedVersionName = "1.0.0")

        assertNull(repo.checkForUpdate())
    }

    @Test
    fun `skips a newer release that has no APK attached`() = runTest {
        val repo = UpdateRepository(
            FakeGitHubApi(release("v2.0.0", assetName = "mapping.txt")),
            installedVersionName = "1.0.0",
        )

        assertNull(repo.checkForUpdate())
    }

    @Test
    fun `skips an APK asset with no download url`() = runTest {
        val repo = UpdateRepository(
            FakeGitHubApi(release("v2.0.0", downloadUrl = null)),
            installedVersionName = "1.0.0",
        )

        assertNull(repo.checkForUpdate())
    }

    @Test
    fun `skips drafts and prereleases`() = runTest {
        val draft = UpdateRepository(FakeGitHubApi(release("v2.0.0", draft = true)), "1.0.0")
        val prerelease = UpdateRepository(FakeGitHubApi(release("v2.0.0", prerelease = true)), "1.0.0")

        assertNull(draft.checkForUpdate())
        assertNull(prerelease.checkForUpdate())
    }

    @Test
    fun `skips a release whose tag cannot be ordered`() = runTest {
        val repo = UpdateRepository(FakeGitHubApi(release("nightly")), installedVersionName = "1.0.0")

        assertNull(repo.checkForUpdate())
    }

    @Test
    fun `skips the check when the installed version cannot be read`() = runTest {
        val repo = UpdateRepository(FakeGitHubApi(release("v9.9.9")), installedVersionName = "")

        assertNull(repo.checkForUpdate())
    }

    @Test
    fun `drops release notes that are only whitespace`() = runTest {
        val repo = UpdateRepository(FakeGitHubApi(release("v1.1.0", body = "   ")), "1.0.0")

        assertNull(repo.checkForUpdate()?.releaseNotes)
    }
}
