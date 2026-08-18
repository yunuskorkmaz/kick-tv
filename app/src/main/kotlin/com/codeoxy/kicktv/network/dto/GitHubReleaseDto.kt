package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class GitHubReleaseDto(
    val tag_name: String? = null,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
data class GitHubAssetDto(
    val name: String? = null,
    // Private repos: `url` (api.github.com/.../assets/{id}) with
    // Authorization + Accept: application/octet-stream. The browser
    // link needs a logged-in cookie and 404s from the TV.
    val url: String? = null,
    val browser_download_url: String? = null,
    val size: Long = 0,
)
