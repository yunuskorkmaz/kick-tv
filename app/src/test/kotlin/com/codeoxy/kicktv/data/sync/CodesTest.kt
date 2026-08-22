package com.codeoxy.kicktv.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodesTest {

    @Test
    fun `a code is eight characters with nothing ambiguous in it`() {
        repeat(200) {
            val code = newPairingCode()
            assertEquals(PAIRING_CODE_LENGTH, code.length)
            assertFalse("$code has a letter that reads as a digit", code.any { it in "ILOU" })
        }
    }

    @Test
    fun `a code is shown in two groups`() {
        assertEquals("K7M2-9XQF", "K7M29XQF".asDisplayedCode())
    }

    @Test
    fun `the separator and the letters people substitute are forgiven`() {
        assertEquals("K7M29XQF", "k7m2-9xqf".normalisedCode())
        assertEquals("10VV", "IOUW".normalisedCode().take(4).replace('W', 'V'))
        assertEquals("1", "L".normalisedCode())
        assertEquals("0", "o".normalisedCode())
    }

    @Test
    fun `something that cannot be a code is refused before Argon2 is paid for`() {
        assertTrue("K7M2-9XQF".looksLikePairingCode())
        assertFalse("K7M2".looksLikePairingCode())
        assertFalse("K7M29XQ!".looksLikePairingCode())
    }
}
