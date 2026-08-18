package com.codeoxy.kicktv.network

import com.codeoxy.kicktv.network.dto.GitHubReleaseDto
import retrofit2.http.GET
import retrofit2.http.Headers

/**
 * Release metadata for this app's own repository — the only non-Kick host we
 * talk to.
 *
 * The repo is public, so there is no token here and none is needed, which
 * keeps this inside the "no credentials in the codebase" constraint.
 * Unauthenticated calls are capped at 60/hour per IP; we check once per
 * launch plus on demand, so that ceiling is never in play.
 */
interface GitHubApi {
    @Headers("Accept: application/vnd.github+json")
    @GET("repos/yunuskorkmaz/kick-tv/releases/latest")
    suspend fun getLatestRelease(): GitHubReleaseDto
}
