package com.codeoxy.kicktv.data.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** What a space looked like when it was read, or why it could not be. */
sealed interface SpaceRead {
    data class Blob(val version: String, val bytes: ByteArray) : SpaceRead {
        // Data class over a ByteArray: generated equals compares references,
        // which would quietly make two identical reads unequal.
        override fun equals(other: Any?): Boolean =
            this === other || (other is Blob && version == other.version && bytes.contentEquals(other.bytes))

        override fun hashCode(): Int = 31 * version.hashCode() + bytes.contentHashCode()
    }

    /** Nothing has been uploaded to this space yet. */
    data object Empty : SpaceRead

    /** The copy held locally is already the one on the server. */
    data object Unchanged : SpaceRead
}

/** How a write ended. Anything else throws, so the caller's catch sees it. */
sealed interface SpaceWrite {
    data class Stored(val version: String) : SpaceWrite

    /** Another TV wrote first. Pull, merge, write again. */
    data object Conflict : SpaceWrite
}

/**
 * The four endpoints, over plain OkHttp.
 *
 * Not Retrofit: three of the four are raw bytes with the interesting part in
 * the headers, which is most of what Retrofit exists to hide. What Retrofit
 * did do for free was move the call off the calling thread, so every method
 * here does it explicitly — `execute()` on the main thread is an immediate
 * NetworkOnMainThreadException, and a suspend function that only works from
 * certain callers is a trap.
 */
class SyncApi(private val client: OkHttpClient) {

    suspend fun read(
        baseUrl: String,
        syncId: String,
        knownVersion: String?,
    ): SpaceRead = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v1/space/$syncId")
            .apply { knownVersion?.let { header("If-None-Match", it) } }
            .build()

        client.newCall(request).execute().use { response ->
            when (response.code) {
                200 -> SpaceRead.Blob(
                    version = response.header("ETag").orEmpty(),
                    bytes = response.body?.bytes() ?: ByteArray(0),
                )
                304 -> SpaceRead.Unchanged
                404 -> SpaceRead.Empty
                else -> throw IOException("Space read failed: ${response.code}")
            }
        }
    }

    suspend fun write(
        baseUrl: String,
        crypto: SpaceCrypto,
        ifMatch: String,
        blob: ByteArray,
        proofOfWork: String? = null,
    ): SpaceWrite = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v1/space/${crypto.syncId}")
            .put(blob.toRequestBody(OCTET_STREAM))
            .header("If-Match", ifMatch)
            .header("X-Signature", base64Url(crypto.signWrite(ifMatch, blob)))
            .apply { proofOfWork?.let { header("X-Pow", it) } }
            .build()

        client.newCall(request).execute().use { response ->
            when (response.code) {
                200, 201 -> SpaceWrite.Stored(response.header("ETag").orEmpty())
                409 -> SpaceWrite.Conflict
                else -> throw IOException("Space write failed: ${response.code}")
            }
        }
    }

    /** Leaves the sealed secret for whoever types the code within five minutes. */
    suspend fun offerPairing(
        baseUrl: String,
        codeHash: String,
        sealed: ByteArray,
    ) = withContext(Dispatchers.IO) {
        val body = """{"codeHash":"$codeHash","package":"${base64Url(sealed)}"}"""
            .toRequestBody(JSON)
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v1/pair")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Pairing failed: ${response.code}")
        }
    }

    /** Collects it, once. Null means no such code, or five minutes went by. */
    suspend fun collectPairing(baseUrl: String, codeHash: String): ByteArray? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v1/pair/$codeHash")
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code == 404) return@withContext null
            if (!response.isSuccessful) throw IOException("Pairing collect failed: ${response.code}")
            val body = response.body?.string().orEmpty()
            val packaged = PACKAGE.find(body)?.groupValues?.get(1)
                ?: return@withContext null
            decodeBase64Url(packaged)
        }
    }

    private companion object {
        val OCTET_STREAM = "application/octet-stream".toMediaType()
        val JSON = "application/json".toMediaType()
        val PACKAGE = """"package"\s*:\s*"([A-Za-z0-9_-]+)"""".toRegex()

        fun base64Url(bytes: ByteArray): String = encodeBase64Url(bytes)
    }
}
