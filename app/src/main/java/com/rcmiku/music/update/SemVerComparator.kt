package com.rcmiku.music.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
data class GitHubReleaseInfo(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

/**
 * Pure Kotlin semantic version comparator & release asset selector.
 */
object SemVerComparator {

    private val numberRegex = Regex("\\d+")

    fun parseNumericParts(rawVersion: String?): List<Int>? {
        val trimmed = rawVersion?.trim()?.removePrefix("v")?.removePrefix("V").orEmpty()
        if (trimmed.isEmpty()) return null
        val core = trimmed.substringBefore("-").substringBefore("+")
        val rawSegments = core.split(".")
        if (rawSegments.isEmpty()) return null
        val parts = rawSegments.mapNotNull { seg ->
            if (seg.isEmpty() || !seg.all { it.isDigit() }) {
                numberRegex.find(seg)?.value?.toIntOrNull()
            } else {
                seg.toIntOrNull()
            }
        }
        return if (parts.isEmpty() || parts.size != rawSegments.size) null else parts
    }

    /**
     * Returns > 0 if [a] > [b], < 0 if [a] < [b], 0 if equal or unparseable.
     */
    fun compare(a: String?, b: String?): Int {
        val pa = parseNumericParts(a) ?: return 0
        val pb = parseNumericParts(b) ?: return 0
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun isNewer(remoteTag: String?, currentVersion: String?): Boolean {
        if (parseNumericParts(remoteTag) == null || parseNumericParts(currentVersion) == null) {
            return false
        }
        return compare(remoteTag, currentVersion) > 0
    }

    fun pickApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        val apkAssets = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        }
        return apkAssets.firstOrNull { it.name.contains("release", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
    }

    fun buildDownloadUrl(rawUrl: String, mirrorPrefix: String?): String {
        val prefix = mirrorPrefix?.trim().orEmpty()
        if (prefix.isEmpty()) return rawUrl
        val normalized = if (prefix.endsWith("/")) prefix else "$prefix/"
        return "$normalized$rawUrl"
    }
}
