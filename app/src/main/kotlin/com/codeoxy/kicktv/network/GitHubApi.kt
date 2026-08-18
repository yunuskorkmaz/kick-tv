package com.codeoxy.kicktv.network

import com.codeoxy.kicktv.network.dto.GitHubReleaseDto
import retrofit2.http.GET
import retrofit2.http.Headers

/**
 * Release metadata for this app's own repository — the only non-Kick host we
 * talk to.
 *
 * The repo is private, so calls carry a fine-grained PAT injected at build
 * time (`BuildConfig.GITHUB_UPDATE_TOKEN`). The token is not in git. Without
 * it the check fail-softs. Rate limits for a PAT are well above one check
 * per launch plus on demand.
 */
interface GitHubApi {
    @Headers("Accept: application/vnd.github+json")
    @GET("repos/yunuskorkmaz/kick-tv/releases/latest")
    suspend fun getLatestRelease(): GitHubReleaseDto
}
