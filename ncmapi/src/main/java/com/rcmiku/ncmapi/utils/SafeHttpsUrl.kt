package com.rcmiku.ncmapi.utils

import java.net.URI

/**
 * Pure JVM helper that transparently upgrades known NetEase / Bilibili HTTP media
 * and cover URLs to HTTPS so cleartext traffic can stay globally disabled without
 * breaking legacy tracks, VIP streams, or album artwork.
 */
object SafeHttpsUrl {

    private val upgradableRootDomains = listOf(
        "126.net",
        "127.net",
        "music.163.com",
        "bilivideo.com",
        "hdslb.com"
    )

    fun isKnownMediaHost(host: String?): Boolean {
        val h = host?.trim()?.lowercase()?.trimEnd('.').orEmpty()
        if (h.isEmpty()) return false
        return upgradableRootDomains.any { root ->
            h == root || h.endsWith(".$root")
        }
    }

    fun upgradeKnownMediaUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return rawUrl
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) {
            return rawUrl
        }
        val host = runCatching { URI(trimmed).host }.getOrNull()
        return if (isKnownMediaHost(host)) {
            "https://${trimmed.substring(7)}"
        } else {
            rawUrl
        }
    }
}
