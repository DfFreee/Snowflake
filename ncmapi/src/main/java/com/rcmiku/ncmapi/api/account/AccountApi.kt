package com.rcmiku.ncmapi.api.account

import com.rcmiku.ncmapi.api.apiGet
import com.rcmiku.ncmapi.api.apiPost
import com.rcmiku.ncmapi.api.ensurePcAnonymousToken
import com.rcmiku.ncmapi.api.player.SongLevel
import com.rcmiku.ncmapi.api.requestNeteaseWithCookies
import com.rcmiku.ncmapi.model.*
import com.rcmiku.ncmapi.utils.formatCookieHeader
import com.rcmiku.ncmapi.utils.json
import com.rcmiku.ncmapi.utils.parseCookieString
import com.rcmiku.ncmapi.utils.parseSetCookieHeaders
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

object AccountApi {
    const val DEFAULT_QR_LOGIN_TYPE = 3

    suspend fun qrKey(type: Int = DEFAULT_QR_LOGIN_TYPE): Result<QrKeyResponse> {
        // Best-effort anonymous PC device registration to acquire official MUSIC_A & server NMTID
        ensurePcAnonymousToken()
        return apiGet("/login/qr/key", mapOf("type" to type))
    }

    suspend fun qrCheck(key: String, type: Int = DEFAULT_QR_LOGIN_TYPE): Result<QrCheckResult> = runCatching {
        val raw = requestNeteaseWithCookies(
            "/login/qr/check",
            mapOf("key" to key, "type" to type)
        )
        parseQrCheckResult(raw.body, raw.setCookies)
    }

    fun parseQrCheckResult(body: String, setCookieHeaders: List<String> = emptyList()): QrCheckResult {
        val response = json.decodeFromString<QrCheckResponse>(body)
        val mergedCookies = linkedMapOf<String, String>()
        response.cookie?.takeIf { it.isNotBlank() }?.let {
            mergedCookies.putAll(parseCookieString(it))
        }
        if (setCookieHeaders.isNotEmpty()) {
            mergedCookies.putAll(parseSetCookieHeaders(setCookieHeaders))
        }
        val cookieString = if (mergedCookies.isNotEmpty()) formatCookieHeader(mergedCookies) else ""
        return QrCheckResult(
            response = response,
            cookieMap = mergedCookies,
            cookieString = cookieString
        )
    }

    suspend fun account(): Result<UserInfoBatch> {
        val result = apiGet<UserInfoBatch>("/user/account")
        return result.map { fixAccountProfile(it) }
    }

    suspend fun accountInfo(): Result<UserInfoBatch> {
        val result = apiGet<UserInfoBatch>("/user/account")
        return result.map { fixAccountProfile(it) }
    }

    private fun fixAccountProfile(batch: UserInfoBatch): UserInfoBatch {
        return batch.copy(account = batch.account.copy(profile = batch.profile))
    }

    suspend fun favoriteSong(uid: Long): Result<FavoriteSongResponse> =
        apiGet("/likelist", mapOf("uid" to uid))

    suspend fun favoriteSongIds(): Result<FavoriteSongResponse> =
        apiGet("/likelist")

    suspend fun favoriteSongLikeChange(): Result<ApiCodeResponse> =
        Result.success(ApiCodeResponse(code = 200))

    suspend fun songLike(like: Boolean, songId: Long, userId: Long): Result<ApiCodeResponse> {
        if (userId <= 0) {
            return Result.failure(IllegalStateException("未登录或用户 ID 无效"))
        }

        return apiPost<ApiCodeResponse>(
            "/song/like",
            mapOf("id" to songId, "uid" to userId, "like" to like)
        ).mapCatching {
            if (it.code == 200) {
                it
            } else {
                val reason = it.message?.takeIf(String::isNotBlank)
                    ?: it.msg?.takeIf(String::isNotBlank)
                    ?: "服务端返回业务码 ${it.code}"
                throw IllegalStateException(reason)
            }
        }
    }

    suspend fun songDislike(songId: Long, userId: Long): Result<ApiCodeResponse> =
        songLike(false, songId, userId)

    suspend fun userPlaylist(
        userId: Long,
        userPlaylistType: UserPlaylistType,
        limit: Int = 1000
    ): Result<UserPlaylistResponse> {
        val result = apiGet<UserPlaylistRawResponse>(
            "/user/playlist",
            mapOf("uid" to userId, "limit" to limit)
        )
        return result.map { raw ->
            UserPlaylistResponse(data = UserPlaylistData(playlist = raw.playlist.map { it.toPlaylist() }))
        }
    }

    suspend fun userPlaylistV1(
        userId: Long,
        trackIds: List<Long>,
        limit: Int = 1000
    ): Result<UserPlaylistV1Response> {
        val raw = apiGet<UserPlaylistRawResponse>(
            "/user/playlist",
            mapOf("uid" to userId, "limit" to limit)
        ).getOrThrow()
        val idSet = trackIds.toSet()
        val playlistsV1 = raw.playlist.map { item ->
            PlaylistV1(
                id = item.id,
                name = item.name,
                coverImgUrl = item.coverImgUrl,
                trackCount = item.trackCount,
                containsTracks = idSet.isNotEmpty() && item.trackIds.any { entry ->
                    val id = when (entry) {
                        is JsonObject -> (entry["id"] as? JsonPrimitive)?.longOrNull
                        is JsonPrimitive -> entry.longOrNull
                        else -> null
                    }
                    id in idSet
                },
                playCount = item.playCount,
                creator = item.creator,
                description = item.description,
                specialType = item.specialType,
                subscribed = item.subscribed
            )
        }
        return Result.success(UserPlaylistV1Response(playlist = playlistsV1))
    }

    suspend fun playlistCreate(
        name: String,
        isPrivate: Boolean = false
    ): Result<PlaylistCreateResponse> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("歌单名称不能为空"))
        }
        return apiPost<PlaylistCreateResponse>(
            "/playlist/create",
            mapOf(
                "name" to trimmed,
                "privacy" to if (isPrivate) "10" else "0",
                "type" to "NORMAL"
            )
        ).mapCatching { response ->
            val createdId = response.id.takeIf { it > 0L } ?: response.playlist?.id ?: 0L
            if (response.code == 200 && createdId > 0L) {
                response.copy(id = createdId)
            } else {
                val reason = response.message?.takeIf(String::isNotBlank)
                    ?: response.msg?.takeIf(String::isNotBlank)
                    ?: "创建歌单失败（code=${response.code}）"
                throw IllegalStateException(reason)
            }
        }
    }

    suspend fun playlistDelete(
        playlistId: Long,
        isLikedPlaylist: Boolean = false
    ): Result<ApiCodeResponse> {
        if (isLikedPlaylist) {
            return Result.failure(IllegalStateException("「我喜欢的音乐」不支持删除"))
        }
        if (playlistId <= 0L) {
            return Result.failure(IllegalArgumentException("歌单 ID 无效"))
        }
        return apiPost<ApiCodeResponse>(
            "/playlist/delete",
            mapOf("id" to playlistId)
        ).mapCatching { response ->
            if (response.code == 200) {
                response
            } else {
                val reason = response.message?.takeIf(String::isNotBlank)
                    ?: response.msg?.takeIf(String::isNotBlank)
                    ?: "删除歌单失败（code=${response.code}）"
                throw IllegalStateException(reason)
            }
        }
    }

    fun mapPlaylistManipulateError(code: Int, rawMessage: String?): String = when (code) {
        502 -> "歌曲已在歌单中"
        1016 -> "该歌单为系统只读歌单或无编辑权限"
        else -> rawMessage?.takeIf { it.isNotBlank() } ?: "操作失败（code=$code）"
    }

    suspend fun playlistManipulate(
        playlistId: Long,
        songIds: List<Long>,
        manipulateType: PlayManipulateType = PlayManipulateType.ADD
    ): Result<ApiCodeResponse> {
        val validIds = songIds.filter { it > 0L }.distinct()
        if (validIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("未选择有效歌曲"))
        }
        val response = if (manipulateType == PlayManipulateType.ADD) {
            apiGet<ApiCodeResponse>("/playlist/track/add", mapOf(
                "op" to "add",
                "pid" to playlistId,
                "tracks" to validIds.joinToString(",")
            ))
        } else {
            apiGet<ApiCodeResponse>("/playlist/track/delete", mapOf(
                "op" to "del",
                "pid" to playlistId,
                "tracks" to validIds.joinToString(",")
            ))
        }
        return response.mapCatching {
            val effectiveCode = it.body?.code ?: it.code
            val effectiveStatus = it.status
            if (effectiveCode == 200 || (effectiveCode == 0 && effectiveStatus == 200)) {
                it
            } else {
                val rawReason = it.message?.takeIf(String::isNotBlank)
                    ?: it.msg?.takeIf(String::isNotBlank)
                    ?: it.body?.message?.takeIf(String::isNotBlank)
                throw IllegalStateException(mapPlaylistManipulateError(effectiveCode, rawReason))
            }
        }
    }

    suspend fun cloudSong(offset: Int, limit: Int): Result<CloudSongResponse> =
        apiGet("/user/cloud", mapOf("offset" to offset, "limit" to limit))

    suspend fun albumSublist(offset: Int, limit: Int): Result<AlbumSublistResponse> =
        apiGet("/album/sublist", mapOf("offset" to offset, "limit" to limit))

    suspend fun songRecord(uid: Long, type: SongRecordType): Result<RecordResponse> =
        apiGet("/user/record", mapOf("uid" to uid, "type" to type.type))

    suspend fun scrobble(
        songId: Long,
        time: Int,
        total: Int? = null,
        sourceId: Long? = null,
        sourceName: String? = null,
        songName: String? = null,
        artistName: String? = null,
        songLevel: SongLevel? = null
    ): Result<ApiCodeResponse> =
        apiGet(
            "/scrobble/v1",
            buildMap {
                put("id", songId)
                put("time", time.coerceAtLeast(1))
                total?.takeIf { it > 0 }?.let { put("total", it) }
                sourceId?.takeIf { it > 0 }?.let { put("sourceid", it) }
                sourceName?.takeIf { it.isNotBlank() }?.let { put("source", it) }
                songName?.takeIf { it.isNotBlank() }?.let { put("name", it) }
                artistName?.takeIf { it.isNotBlank() }?.let { put("artist", it) }
                songLevel?.let { put("level", it.value) }
                put("timestamp", System.currentTimeMillis())
            }
        )

    @kotlinx.serialization.Serializable
    data class UserPlaylistRawResponse(
        val playlist: List<PlaylistRawItem> = emptyList()
    )

    @kotlinx.serialization.Serializable
    data class PlaylistRawItem(
        val id: Long = 0,
        val name: String = "",
        @kotlinx.serialization.SerialName("coverImgUrl") val coverImgUrl: String = "",
        @kotlinx.serialization.SerialName("trackCount") val trackCount: Int = 0,
        @kotlinx.serialization.SerialName("trackIds") val trackIds: List<JsonElement> = emptyList(),
        @kotlinx.serialization.SerialName("playCount") val playCount: Double = 0.0,
        val creator: PlaylistCreator? = null,
        val description: String = "",
        @kotlinx.serialization.SerialName("specialType") val specialType: Int = 0,
        val subscribed: Boolean = false
    ) {
        fun toPlaylist() = Playlist(
            id = id,
            name = name,
            coverImgUrl = coverImgUrl,
            trackCount = trackCount,
            playCount = playCount,
            creator = creator,
            description = description,
            specialType = specialType,
            subscribed = subscribed
        )
    }
}
