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
    fun selectsApkAssetAndAppliesOptionalMirrorPrefix() {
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
}
