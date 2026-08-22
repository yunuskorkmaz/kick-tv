package com.codeoxy.kicktv.data.sync

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

private const val RFC_BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

private fun decodeRfcBase32(text: String): ByteArray {
    var buffer = 0
    var bits = 0
    val out = ArrayList<Byte>()
    for (char in text) {
        buffer = (buffer shl 5) or RFC_BASE32.indexOf(char)
        bits += 5
        if (bits >= 8) {
            bits -= 8
            out.add(((buffer shr bits) and 0xff).toByte())
        }
    }
    return out.toByteArray()
}

private fun fixedSecret(fill: Byte = 7) = ByteArray(32) { fill }

class SpaceCryptoTest {

    @Test
    fun `the same secret always names the same space`() {
        assertEquals(SpaceCrypto(fixedSecret()).syncId, SpaceCrypto(fixedSecret()).syncId)
        assertNotEquals(SpaceCrypto(fixedSecret(1)).syncId, SpaceCrypto(fixedSecret(2)).syncId)
    }

    @Test
    fun `the space id is the public key the server will check signatures with`() {
        val crypto = SpaceCrypto(fixedSecret())
        val body = "blob".toByteArray()
        val signature = crypto.signWrite("\"3\"", body)

        val message = "${crypto.syncId}\n\"3\"\n".toByteArray() + body
        val verifier = Ed25519Signer().apply {
            init(false, Ed25519PublicKeyParameters(decodeRfcBase32(crypto.syncId), 0))
            update(message, 0, message.size)
        }

        assertTrue(verifier.verifySignature(signature))
    }

    @Test
    fun `a signature does not carry over to another version`() {
        val crypto = SpaceCrypto(fixedSecret())
        val body = "blob".toByteArray()
        val signature = crypto.signWrite("\"3\"", body)

        // Same bytes, replayed once the space has moved on.
        val message = "${crypto.syncId}\n\"4\"\n".toByteArray() + body
        val verifier = Ed25519Signer().apply {
            init(false, Ed25519PublicKeyParameters(decodeRfcBase32(crypto.syncId), 0))
            update(message, 0, message.size)
        }

        assertEquals(false, verifier.verifySignature(signature))
    }

    @Test
    fun `Ed25519 here is the Ed25519 the server verifies with`() {
        // RFC 8032, section 7.1, test vector 1. If this ever fails the
        // library underneath has changed to something the Worker will
        // reject.
        val seed = "9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60".hexBytes()
        val expectedPublic = "d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a"
        val expectedSignature = "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e06522490155" +
            "5fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"

        val key = Ed25519PrivateKeyParameters(seed, 0)
        assertEquals(expectedPublic, key.generatePublicKey().encoded.hex())

        val signature = Ed25519Signer().run {
            init(true, key)
            update(ByteArray(0), 0, 0)
            generateSignature()
        }
        assertEquals(expectedSignature, signature.hex())
    }

    @Test
    fun `a blob comes back out of the crypto it went into`() {
        val crypto = SpaceCrypto(fixedSecret())
        val plaintext = """{"favorites":[]}""".toByteArray()

        assertArrayEquals(plaintext, crypto.decrypt(crypto.encrypt(plaintext)))
    }

    @Test
    fun `the same plaintext does not encrypt to the same bytes twice`() {
        val crypto = SpaceCrypto(fixedSecret())
        val plaintext = "same".toByteArray()

        assertNotEquals(crypto.encrypt(plaintext).hex(), crypto.encrypt(plaintext).hex())
    }

    @Test
    fun `another space cannot read this one's blob`() {
        val blob = SpaceCrypto(fixedSecret(1)).encrypt("private".toByteArray())

        val opened = runCatching { SpaceCrypto(fixedSecret(2)).decrypt(blob) }
        assertEquals(true, opened.isFailure)
    }

    @Test
    fun `pairing hands the secret over to the TV that has the code`() {
        val living = SpaceCrypto.random(SecureRandom())
        val code = newPairingCode()

        val kitchen = SpaceCrypto.openPairing(code, living.sealForPairing(code))

        assertEquals(living.syncId, kitchen?.syncId)
    }

    @Test
    fun `the wrong code opens nothing`() {
        val living = SpaceCrypto.random(SecureRandom())
        val sealed = living.sealForPairing("K7M29XQF")

        assertNull(SpaceCrypto.openPairing("K7M29XQG", sealed))
    }

    @Test
    fun `the server is only ever told the hash of a code`() {
        val hash = SpaceCrypto.codeHash("K7M29XQF")

        assertEquals(64, hash.length)
        assertTrue(hash.all { it in "0123456789abcdef" })
        // How it was typed cannot change which row it lands on.
        assertEquals(hash, SpaceCrypto.codeHash("k7m2-9xqf"))
    }
}

private fun String.hexBytes(): ByteArray =
    chunked(2).map { it.toInt(16).toByte() }.toByteArray()

private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }
