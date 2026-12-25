package com.rcmiku.music.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val digest: String? = null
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
 * Pure Kotlin semantic version comparator, release asset selector, and integrity validator.
 */
object SemVerComparator {

    private val numberRegex = Regex("\\d+")
    private val sha256HexRegex = Regex("\\b([0-9a-fA-F]{64})\\b")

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

    /**
     * Enforces HTTPS on both the release download URL and any optional user-supplied mirror prefix.
     */
    fun buildDownloadUrl(rawUrl: String, mirrorPrefix: String?): String {
        val safeRaw = rawUrl.trim()
        require(safeRaw.startsWith("https://", ignoreCase = true)) {
            "下载地址必须使用 HTTPS"
        }
        val prefix = mirrorPrefix?.trim().orEmpty()
        if (prefix.isEmpty()) return safeRaw
        require(prefix.startsWith("https://", ignoreCase = true)) {
            "加速镜像地址必须使用 HTTPS"
        }
        val normalized = if (prefix.endsWith("/")) prefix else "$prefix/"
        return "$normalized$safeRaw"
    }

    /**
     * Extracts a 64-char SHA-256 hex digest from GitHub asset.digest ("sha256:<hex>")
     * or falls back to scanning the release body (preferring a line matching [apkName]).
     */
    fun extractSha256FromRelease(
        assetDigest: String?,
        releaseBody: String?,
        apkName: String?
    ): String? {
        if (!assetDigest.isNullOrBlank()) {
            val cleaned = assetDigest.trim().removePrefix("sha256:").removePrefix("SHA256:").trim()
            if (cleaned.length == 64 && cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                return cleaned.lowercase()
            }
        }
        if (releaseBody.isNullOrBlank()) return null
        val lines = releaseBody.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (!apkName.isNullOrBlank()) {
            lines.firstOrNull { it.contains(apkName, ignoreCase = true) }?.let { line ->
                sha256HexRegex.find(line)?.groupValues?.getOrNull(1)?.let { return it.lowercase() }
            }
        }
        lines.firstOrNull {
            it.contains("sha256", ignoreCase = true) || it.contains("sha-256", ignoreCase = true)
        }?.let { line ->
            sha256HexRegex.find(line)?.groupValues?.getOrNull(1)?.let { return it.lowercase() }
        }
        return null
    }

    fun matchesExpectedSha256(actualSha256: String, expectedSha256: String?): Boolean {
        if (expectedSha256.isNullOrBlank()) return true
        return actualSha256.trim().equals(expectedSha256.trim(), ignoreCase = true)
    }

    fun isSigningCertSetTrusted(
        downloadedCerts: Set<String>,
        installedCerts: Set<String>
    ): Boolean {
        val normDown = downloadedCerts.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val normInst = installedCerts.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        if (normDown.isEmpty() || normInst.isEmpty()) return false
        return normDown == normInst
    }
}
