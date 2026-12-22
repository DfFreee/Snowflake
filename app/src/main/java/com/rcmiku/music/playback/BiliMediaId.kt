package com.rcmiku.music.playback

/**
 * Identifier helper for native Bilibili audio items (`bili:<bvid>`).
 * Strictly disjoint from `LocalMediaId` (`local:<id>`) and numeric Netease song IDs.
 */
object BiliMediaId {
    const val PREFIX = "bili:"
    const val URI_SCHEME = "bili"

    fun fromBvid(bvid: String): String = "$PREFIX${bvid.trim()}"

    fun fromUri(bvid: String): String = "$URI_SCHEME://${bvid.trim()}"

    fun isBili(mediaId: String?): Boolean =
        mediaId != null && mediaId.startsWith(PREFIX, ignoreCase = true)

    fun parseBvid(mediaId: String?): String? {
        if (!isBili(mediaId)) return null
        return mediaId!!.substring(PREFIX.length).trim().takeIf { it.isNotEmpty() }
    }
}
