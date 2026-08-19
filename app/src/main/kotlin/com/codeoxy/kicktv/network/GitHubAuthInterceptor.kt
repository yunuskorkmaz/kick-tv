package com.codeoxy.kicktv.network

import okhttp3.Interceptor
import okhttp3.Response

private const val HTTP_UNAUTHORIZED = 401

/**
 * Attaches this app's read token to its own repository's requests, and
 * nothing else — Kick never sees a credential.
 *
 * If the token is refused, the request is sent again without it. A token
 * that has expired or been revoked is *worse* than no token: GitHub answers
 * 401 rather than serving what is public, so a dead token takes the update
 * chain down even for a repository anyone could read. Measured 2026-08-19,
 * with the repo public: anonymous 200, same request with the dead token 401.
 *
 * That is the difference between an update chain that can be restored by
 * making the repository public for a minute and one that needs someone to
 * carry a USB stick to the television — every installed copy has its token
 * baked in and cannot be told to stop sending it.
 */
internal fun gitHubAuthInterceptor(
    token: String,
    // Overridable so the retry can be tested against a local server; in the
    // app it is only ever GitHub.
    hosts: Set<String> = GITHUB_HOSTS,
) = Interceptor { chain ->
    val request = chain.request()
    if (request.url.host !in hosts) {
        return@Interceptor chain.proceed(request)
    }

    val authorized = request.newBuilder()
        .header("Authorization", "Bearer $token")
        .build()
    val response = chain.proceed(authorized)
    if (response.code != HTTP_UNAUTHORIZED) {
        return@Interceptor response
    }

    response.close()
    chain.proceed(request)
}

private val GITHUB_HOSTS = setOf("api.github.com", "github.com")
