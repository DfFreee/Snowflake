package com.rcmiku.music.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerComparatorTest {

    @Test
    fun comparesVersionTagsAccurately() {
        assertTrue(SemVerComparator.isNewer("v1.3.0", "1.2.8"))
        assertTrue(SemVerComparator.isNewer("1.10.0", "1.9.9"))
        assertTrue(SemVerComparator.isNewer("v2.0", "1.9.9"))
        assertFalse(SemVerComparator.isNewer("v1.3.0", "1.3.0"))
        assertFalse(SemVerComparator.isNewer("1.2.8", "1.3.0"))
        assertFalse(SemVerComparator.isNewer("invalid", "1.3.0"))
        assertFalse(SemVerComparator.isNewer("v1.3.0", ""))
        assertEquals(0, SemVerComparator.compare("v1.3.0", "1.3"))
    }

    @Test
    fun selectsApkAssetAndAppliesSafeHttpsMirrorPrefix() {
        val assets = listOf(
            GitHubReleaseAsset(name = "checksums.txt", browserDownloadUrl = "https://github.com/a/checksums.txt"),
            GitHubReleaseAsset(name = "Snowflake-v1.3.0-debug.apk", browserDownloadUrl = "https://github.com/a/debug.apk"),
            GitHubReleaseAsset(name = "Snowflake-v1.3.0-release.apk", size = 6_200_000L, browserDownloadUrl = "https://github.com/a/release.apk")
        )
        val picked = SemVerComparator.pickApkAsset(assets)
        assertEquals("Snowflake-v1.3.0-release.apk", picked?.name)
        assertNull(SemVerComparator.pickApkAsset(listOf(assets.first())))

        assertEquals(
            "https://github.com/a/release.apk",
            SemVerComparator.buildDownloadUrl("https://github.com/a/release.apk", "")
        )
        assertEquals(
            "https://mirror.example.com/https://github.com/a/release.apk",
            SemVerComparator.buildDownloadUrl("https://github.com/a/release.apk", "https://mirror.example.com")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInsecureHttpMirrorPrefix() {
        SemVerComparator.buildDownloadUrl("https://github.com/a/release.apk", "http://mirror.example.com")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInsecureHttpRawDownloadUrl() {
        SemVerComparator.buildDownloadUrl("http://github.com/a/release.apk", "")
    }

    @Test
    fun extractsSha256FromAssetDigestAndReleaseBody() {
        val hex = "7151a1cd8231d6a15fcf02cdd9162be102c324640dee9c84f3e86ed4c80c7071"
        assertEquals(
            hex,
            SemVerComparator.extractSha256FromRelease("sha256:${hex.uppercase()}", null, "Snowflake.apk")
        )

        val otherHex = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val body = """
            ## Checksums
            - debug.apk: $otherHex
            - Snowflake-v1.5.3-release.apk SHA-256: $hex
        """.trimIndent()
        assertEquals(
            hex,
            SemVerComparator.extractSha256FromRelease(null, body, "Snowflake-v1.5.3-release.apk")
        )
        assertNull(SemVerComparator.extractSha256FromRelease(null, "no checksum here", "Snowflake.apk"))
    }

    @Test
    fun verifiesSha256AndSigningCertSets() {
        val expected = "7151a1cd8231d6a15fcf02cdd9162be102c324640dee9c84f3e86ed4c80c7071"
        assertTrue(SemVerComparator.matchesExpectedSha256(expected.uppercase(), expected))
        assertFalse(SemVerComparator.matchesExpectedSha256("0".repeat(64), expected))
        assertTrue(SemVerComparator.matchesExpectedSha256("any", null))

        val certA = "cc62de96847a42cbba63fcdb966c15d97073d3a5bd87a523a93d795564054fbd"
        val certB = "1111111111111111111111111111111111111111111111111111111111111111"
        assertTrue(SemVerComparator.isSigningCertSetTrusted(setOf(certA.uppercase()), setOf(certA)))
        assertFalse(SemVerComparator.isSigningCertSetTrusted(setOf(certB), setOf(certA)))
        assertFalse(SemVerComparator.isSigningCertSetTrusted(emptySet(), setOf(certA)))
        assertFalse(SemVerComparator.isSigningCertSetTrusted(setOf(certA), emptySet()))
    }
}
