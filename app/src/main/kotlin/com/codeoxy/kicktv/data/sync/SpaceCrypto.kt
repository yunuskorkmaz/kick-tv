package com.codeoxy.kicktv.data.sync

import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Everything derived from the one secret a household's TVs share.
 *
 * The secret is generated on the first TV, carried to the others by a
 * pairing code, and never sent anywhere: what reaches the server is a public
 * key it did not issue and bytes it has no key for. See
 * `docs/decisions/0010-cihazlar-arasi-senkron.md`.
 *
 * Bouncy Castle's lightweight API rather than JCE, because minSdk 23 has
 * neither Ed25519 (API 33) nor Argon2 (never), and registering a provider
 * next to Android's own trimmed copy of Bouncy Castle is a known way to get
 * the wrong implementation.
 */
class SpaceCrypto(private val secret: ByteArray) {

    init {
        require(secret.size == SECRET_BYTES) { "A space secret is $SECRET_BYTES bytes" }
    }

    private val signingKey = Ed25519PrivateKeyParameters(derive("sign", 32), 0)
    private val encryptionKey = SecretKeySpec(derive("enc", 32), "AES")

    /**
     * What the server calls this household: the public half of the signing
     * key, in the base32 the URL uses.
     */
    val syncId: String = encodeRfcBase32(signingKey.generatePublicKey().encoded)

    /**
     * Signs a write. The space id and the version being replaced are inside
     * the signed message, so a captured write cannot be replayed once the
     * space has moved on, nor lifted onto another space.
     */
    fun signWrite(ifMatch: String, body: ByteArray): ByteArray {
        val prefix = "$syncId\n$ifMatch\n".toByteArray()
        val message = prefix + body
        return Ed25519Signer().run {
            init(true, signingKey)
            update(message, 0, message.size)
            generateSignature()
        }
    }

    /** Nonce ahead of ciphertext, so one blob is one byte array. */
    fun encrypt(plaintext: ByteArray): ByteArray = encryptWith(encryptionKey, plaintext)

    fun decrypt(blob: ByteArray): ByteArray = decryptWith(encryptionKey, blob)

    /**
     * The package left on the server during pairing: this secret, sealed
     * under a key derived from the code the viewer carries to the other TV.
     *
     * Argon2id rather than a plain hash because the code is only forty bits.
     * Five minutes and a single read make an online guess hopeless; this is
     * what makes an offline one expensive too, for whoever manages to grab
     * the package in that window.
     */
    fun sealForPairing(code: String): ByteArray = encryptWith(pairingKey(code), secret)

    /**
     * The raw secret, for the one caller that has to put it somewhere: the
     * local store. It never goes anywhere else — the pairing package is the
     * only other copy that leaves this class, and it is sealed.
     */
    internal fun secretForStorage(): ByteArray = secret.copyOf()

    private fun derive(info: String, length: Int): ByteArray {
        val out = ByteArray(length)
        HKDFBytesGenerator(SHA256Digest()).apply {
            init(HKDFParameters(secret, null, info.toByteArray()))
            generateBytes(out, 0, length)
        }
        return out
    }

    companion object {
        const val SECRET_BYTES = 32

        fun random(random: SecureRandom = SecureRandom()): SpaceCrypto =
            SpaceCrypto(ByteArray(SECRET_BYTES).also(random::nextBytes))

        /**
         * Opens a pairing package with the code that was read off the other
         * TV, or returns null when the code is wrong — which is
         * indistinguishable from a corrupted package, and says the same
         * thing to the viewer either way.
         */
        fun openPairing(code: String, sealed: ByteArray): SpaceCrypto? = runCatching {
            SpaceCrypto(decryptWith(pairingKey(code), sealed))
        }.getOrNull()

        /** What the server is told about a code: nothing that reveals it. */
        fun codeHash(code: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(code.normalisedCode().toByteArray())
                .joinToString("") { "%02x".format(it) }

        private fun pairingKey(code: String): SecretKeySpec {
            val normalised = code.normalisedCode().toByteArray()
            // The code is the only secret here, so the salt can only be
            // derived from it — the receiving TV has nothing else.
            val salt = MessageDigest.getInstance("SHA-256").digest(normalised).copyOf(16)
            val out = ByteArray(32)
            Argon2BytesGenerator().apply {
                init(
                    Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                        .withSalt(salt)
                        .withParallelism(1)
                        .withMemoryAsKB(ARGON2_MEMORY_KB)
                        .withIterations(ARGON2_ITERATIONS)
                        .build(),
                )
                generateBytes(normalised, out)
            }
            return SecretKeySpec(out, "AES")
        }

        private fun encryptWith(key: SecretKeySpec, plaintext: ByteArray): ByteArray {
            val nonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
            }
            return nonce + cipher.doFinal(plaintext)
        }

        private fun decryptWith(key: SecretKeySpec, blob: ByteArray): ByteArray {
            require(blob.size > NONCE_BYTES) { "Blob is too short to hold a nonce" }
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(
                    Cipher.DECRYPT_MODE,
                    key,
                    GCMParameterSpec(TAG_BITS, blob.copyOf(NONCE_BYTES)),
                )
            }
            return cipher.doFinal(blob, NONCE_BYTES, blob.size - NONCE_BYTES)
        }

        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val NONCE_BYTES = 12
        private const val TAG_BITS = 128

        // Enough to hurt a bulk guesser, low enough that a 2015 TV box does
        // not appear to hang while showing a pairing code.
        private const val ARGON2_MEMORY_KB = 32 * 1024
        private const val ARGON2_ITERATIONS = 3
    }
}
