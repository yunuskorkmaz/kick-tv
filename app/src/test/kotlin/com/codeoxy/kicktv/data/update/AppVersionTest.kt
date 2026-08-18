package com.codeoxy.kicktv.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    @Test
    fun `parses a plain semver string`() {
        assertEquals(AppVersion(1, 2, 3), AppVersion.parse("1.2.3"))
    }

    @Test
    fun `parses a release tag with a v prefix`() {
        assertEquals(AppVersion(1, 2, 3), AppVersion.parse("v1.2.3"))
    }

    @Test
    fun `fills missing parts with zero`() {
        assertEquals(AppVersion(2, 0, 0), AppVersion.parse("2"))
        assertEquals(AppVersion(2, 1, 0), AppVersion.parse("2.1"))
    }

    @Test
    fun `ignores prerelease and build suffixes`() {
        assertEquals(AppVersion(1, 4, 0), AppVersion.parse("v1.4.0-beta1"))
        assertEquals(AppVersion(1, 4, 0), AppVersion.parse("1.4.0+ci42"))
    }

    @Test
    fun `returns null for versions it cannot order`() {
        assertNull(AppVersion.parse(null))
        assertNull(AppVersion.parse(""))
        assertNull(AppVersion.parse("nightly"))
        assertNull(AppVersion.parse("1.2.x"))
        assertNull(AppVersion.parse("1.2.3.4"))
    }

    @Test
    fun `orders by number rather than lexically`() {
        val ten = AppVersion.parse("v1.10.0")!!
        val nine = AppVersion.parse("v1.9.0")!!

        // The whole reason this type exists: "1.10.0" < "1.9.0" as strings.
        assertTrue(ten > nine)
    }

    @Test
    fun `treats equal versions as equal`() {
        assertEquals(0, AppVersion.parse("v1.0.0")!!.compareTo(AppVersion.parse("1.0.0")!!))
    }

    @Test
    fun `orders across all three parts`() {
        val versions = listOf("1.0.0", "1.0.9", "1.1.0", "2.0.0").map { AppVersion.parse(it)!! }

        assertEquals(versions, versions.shuffled().sorted())
    }
}
