package com.codeoxy.kicktv.data.sync

import java.security.SecureRandom

private const val RFC_BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

/** RFC 4648 base32, upper case and unpadded — what the server's URLs expect. */
internal fun encodeRfcBase32(bytes: ByteArray): String {
    val out = StringBuilder()
    var buffer = 0
    var bits = 0
    for (byte in bytes) {
        buffer = (buffer shl 8) or (byte.toInt() and 0xff)
        bits += 8
        while (bits >= 5) {
            bits -= 5
            out.append(RFC_BASE32[(buffer shr bits) and 31])
        }
    }
    if (bits > 0) out.append(RFC_BASE32[(buffer shl (5 - bits)) and 31])
    return out.toString()
}

/**
 * Crockford's base32 for the pairing code: no I, L, O or U, so nothing on
 * screen can be read back as something else, and no accidental words.
 */
private const val CODE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

/** Eight characters — forty bits, and every one of them typed on a D-pad. */
const val PAIRING_CODE_LENGTH = 8

fun newPairingCode(random: SecureRandom = SecureRandom()): String =
    (1..PAIRING_CODE_LENGTH)
        .map { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] }
        .joinToString("")

/** How a code is shown: two groups of four, which is what people read back. */
fun String.asDisplayedCode(): String =
    if (length == PAIRING_CODE_LENGTH) "${substring(0, 4)}-${substring(4)}" else this

/**
 * What a typed code means, before anything is derived from it.
 *
 * The separator is decoration, and the three letters Crockford leaves out
 * are the three someone is most likely to enter by hand for a digit — so
 * they are read as that digit rather than refused.
 */
internal fun String.normalisedCode(): String =
    uppercase()
        .filter { it != '-' && it != ' ' }
        .map {
            when (it) {
                'I', 'L' -> '1'
                'O' -> '0'
                'U' -> 'V'
                else -> it
            }
        }
        .joinToString("")

/** True when this could be a code at all — checked before Argon2 is paid for. */
fun String.looksLikePairingCode(): Boolean {
    val normalised = normalisedCode()
    return normalised.length == PAIRING_CODE_LENGTH && normalised.all { it in CODE_ALPHABET }
}

private const val BASE64URL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

/**
 * Unpadded base64url, by hand.
 *
 * `java.util.Base64` is API 26 and this app goes back to 23, and
 * `android.util.Base64` is a stub in unit tests — so neither can carry the
 * one encoding both the signature header and the pairing package are in.
 */
internal fun encodeBase64Url(bytes: ByteArray): String {
    val out = StringBuilder((bytes.size * 4 + 2) / 3)
    var i = 0
    while (i < bytes.size) {
        val b0 = bytes[i].toInt() and 0xff
        val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xff else 0
        val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xff else 0
        val chunk = (b0 shl 16) or (b1 shl 8) or b2
        val remaining = bytes.size - i

        out.append(BASE64URL[(chunk shr 18) and 63])
        out.append(BASE64URL[(chunk shr 12) and 63])
        if (remaining > 1) out.append(BASE64URL[(chunk shr 6) and 63])
        if (remaining > 2) out.append(BASE64URL[chunk and 63])
        i += 3
    }
    return out.toString()
}

/** Null rather than an exception: this decodes whatever a server sent. */
internal fun decodeBase64Url(text: String): ByteArray? {
    if (text.any { BASE64URL.indexOf(it) < 0 }) return null
    val out = ArrayList<Byte>(text.length * 3 / 4)
    var buffer = 0
    var bits = 0
    for (char in text) {
        buffer = (buffer shl 6) or BASE64URL.indexOf(char)
        bits += 6
        if (bits >= 8) {
            bits -= 8
            out.add(((buffer shr bits) and 0xff).toByte())
        }
    }
    return out.toByteArray()
}
