package com.taki.getgo.v3.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Beta4 regression tests for the beta2 update-check bug
 * ("Could not check for updates", reported 2026-11-06).
 *
 * Root cause: the old checker asked the GitHub API for
 * takidz507/getgo-beta, a PRIVATE repo — unauthenticated calls
 * return 404, so the check could never succeed. Beta4 reads a
 * public beta.json manifest instead, and compares by versionCode
 * (every 3.0.0 beta shares the versionName "3.0.0", so a tag
 * comparison cannot tell beta3 from beta4).
 */
class BetaUpdateCheckerTest {

    private val manifestJson =
        """{"tag": "v3.0.0-beta4", "versionCode": 31, "url": "https://github.com/takidz507/getgo-beta/releases/tag/v3.0.0-beta4"}"""

    @Test
    fun parseManifest_validParsesAllFields() {
        val m = BetaUpdateChecker.parseManifest(manifestJson)
        assertEquals("v3.0.0-beta4", m?.tag)
        assertEquals(31, m?.versionCode)
        assertEquals(
            "https://github.com/takidz507/getgo-beta/releases/tag/v3.0.0-beta4",
            m?.url
        )
    }

    @Test
    fun parseManifest_keyOrderAndWhitespaceDoNotMatter() {
        val m = BetaUpdateChecker.parseManifest(
            """{ "url" : "https://example.com/r", "versionCode" : 42, "tag" : "v3.0.0-beta5" }"""
        )
        assertEquals("v3.0.0-beta5", m?.tag)
        assertEquals(42, m?.versionCode)
        assertEquals("https://example.com/r", m?.url)
    }

    @Test
    fun parseManifest_missingFieldReturnsNull() {
        assertNull(
            BetaUpdateChecker.parseManifest(
                """{"tag": "v3.0.0-beta4", "versionCode": 31}"""
            )
        )
        assertNull(
            BetaUpdateChecker.parseManifest(
                """{"tag": "v3.0.0-beta4", "url": "https://example.com/r"}"""
            )
        )
        assertNull(
            BetaUpdateChecker.parseManifest(
                """{"versionCode": 31, "url": "https://example.com/r"}"""
            )
        )
        assertNull(BetaUpdateChecker.parseManifest("not json at all"))
        assertNull(BetaUpdateChecker.parseManifest(""))
    }

    @Test
    fun decide_newerVersionCodeIsAvailable() {
        val m = BetaUpdateChecker.Manifest("v3.0.0-beta4", 31, "https://example.com/r")
        val result = BetaUpdateChecker.decide(m, 30)
        assertTrue(result is BetaUpdateChecker.Result.Available)
        assertEquals(
            "v3.0.0-beta4",
            (result as BetaUpdateChecker.Result.Available).tag
        )
        assertEquals(
            "https://example.com/r",
            (result as BetaUpdateChecker.Result.Available).url
        )
    }

    @Test
    fun decide_sameVersionCodeIsUpToDate() {
        val m = BetaUpdateChecker.Manifest("v3.0.0-beta4", 31, "https://example.com/r")
        assertTrue(BetaUpdateChecker.decide(m, 31) is BetaUpdateChecker.Result.UpToDate)
    }

    @Test
    fun decide_olderManifestIsUpToDate() {
        val m = BetaUpdateChecker.Manifest("v3.0.0-beta4", 31, "https://example.com/r")
        assertTrue(BetaUpdateChecker.decide(m, 32) is BetaUpdateChecker.Result.UpToDate)
    }
}
