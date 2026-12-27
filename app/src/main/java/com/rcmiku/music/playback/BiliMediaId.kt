package com.rcmiku.music.playback

data class BiliTrackRef(
    val bvid: String,
    val cid: Long? = null
)

/**
 * Identifier helper for native Bilibili audio items.
 * - Legacy single-part format: `bili:<bvid>` (plays P1, 100% backwards compatible)
 * - Multi-part format: `bili:<bvid>:<cid>` (plays and favorites the exact part)
 * Strictly disjoint from `LocalMediaId` (`local:<id>`) and numeric Netease song IDs.
 */
object BiliMediaId {
    const val PREFIX = "bili:"
    const val URI_SCHEME = "bili"

    fun fromBvid(bvid: String): String = "$PREFIX${bvid.trim()}"

    fun fromBvidAndCid(bvid: String, cid: Long?): String {
        val cleanBvid = bvid.trim()
        return if (cid != null && cid > 0L) "$PREFIX$cleanBvid:$cid" else "$PREFIX$cleanBvid"
    }

    fun fromUri(bvid: String, cid: Long? = null): String {
        val cleanBvid = bvid.trim()
        return if (cid != null && cid > 0L) {
            "$URI_SCHEME://$cleanBvid/$cid"
        } else {
            "$URI_SCHEME://$cleanBvid"
        }
    }

    fun isBili(mediaId: String?): Boolean =
        mediaId != null && mediaId.startsWith(PREFIX, ignoreCase = true)

    fun parseRef(mediaId: String?): BiliTrackRef? {
        if (!isBili(mediaId)) return null
        val payload = mediaId!!.substring(PREFIX.length).trim()
        if (payload.isEmpty()) return null
        val sepIdx = payload.indexOf(':')
        return if (sepIdx < 0) {
            BiliTrackRef(bvid = payload, cid = null)
        } else {
            val bvid = payload.substring(0, sepIdx).trim()
            if (bvid.isEmpty()) return null
            val rawCid = payload.substring(sepIdx + 1).trim()
            val cid = rawCid.toLongOrNull()?.takeIf { it > 0L }
            BiliTrackRef(bvid = bvid, cid = cid)
        }
    }

    fun parseUriRef(uriHost: String?, uriPath: String?): BiliTrackRef? {
        val host = uriHost?.trim().orEmpty()
        val path = uriPath?.trim('/')?.trim().orEmpty()
        return if (host.isNotEmpty()) {
            val cid = path.substringBefore('/').toLongOrNull()?.takeIf { it > 0L }
            BiliTrackRef(bvid = host, cid = cid)
        } else if (path.isNotEmpty()) {
            val bvid = path.substringBefore('/').trim()
            if (bvid.isEmpty()) return null
            val cid = path.substringAfter('/', missingDelimiterValue = "")
                .toLongOrNull()?.takeIf { it > 0L }
            BiliTrackRef(bvid = bvid, cid = cid)
        } else {
            null
        }
    }

    fun parseBvid(mediaId: String?): String? = parseRef(mediaId)?.bvid

    fun parseCid(mediaId: String?): Long? = parseRef(mediaId)?.cid

    fun favoriteKey(bvid: String, cid: Long? = null): String {
        val clean = bvid.trim().lowercase()
        return if (cid != null && cid > 0L) "$clean:$cid" else clean
    }

    fun cacheKey(bvid: String, cid: Long? = null): String {
        val clean = bvid.trim().lowercase()
        return if (cid != null && cid > 0L) "bili#$clean#$cid#v4" else "bili#$clean#v4"
    }
}
