package com.codeoxy.kicktv.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** The newest release, as the update server reports it. */
@Serializable
data class LatestRelease(
    val version: String,
    val notes: String? = null,
    val sizeBytes: Long = 0,
    /** Relative to the update server, so moving servers moves the download too. */
    val downloadUrl: String,
)

/**
 * Where the app asks whether there is a newer version of itself.
 *
 * It asks our own Worker rather than GitHub, which is what lets the APK ship
 * without a credential in it. When the token behind this expires, one server
 * secret is replaced instead of every installed television being stranded —
 * that happened once already, see
 * `docs/decisions/0011-guncelleme-worker-uzerinden.md`.
 *
 * Plain OkHttp rather than Retrofit because the address is a setting that
 * can change at runtime, and Retrofit fixes its base URL when it is built.
 * What Retrofit did do for free was move the call off the calling thread;
 * this does it explicitly, because the check is started from a ViewModel and
 * `execute()` on the main thread throws.
 */
class UpdateApi(
    private val client: OkHttpClient,
    private val json: Json,
) {
    suspend fun latest(baseUrl: String): LatestRelease = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v1/update/latest")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Update check failed: ${response.code}")
            val body = response.body?.string().orEmpty()
            json.decodeFromString(LatestRelease.serializer(), body)
        }
    }
}

/**
 * The project's own Worker. A setting rather than a constant because the day
 * it goes away, a television with it hard-coded could never update again —
 * which is the same trap the build-time token was (`docs/constraints.md`).
 */
const val DEFAULT_UPDATE_SERVER_URL = "https://kick-tv-sync.codeoxy.workers.dev"
