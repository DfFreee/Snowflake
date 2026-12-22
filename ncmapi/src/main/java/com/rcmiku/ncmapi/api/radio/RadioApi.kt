package com.rcmiku.ncmapi.api.radio

import com.rcmiku.ncmapi.api.apiGet
import com.rcmiku.ncmapi.model.DjSubResponse
import com.rcmiku.ncmapi.model.DjSublistResponse
import com.rcmiku.ncmapi.model.ProgramRadioResponse
import com.rcmiku.ncmapi.model.RadioInfoResponse
import com.rcmiku.ncmapi.model.UserCreatedRadiosResponse

object RadioApi {
    suspend fun radioInfo(radioId: Long): Result<RadioInfoResponse> =
        apiGet("/dj/detail", mapOf("rid" to radioId))

    suspend fun programRadio(
        radioId: Long,
        limit: Int,
        offset: Int,
        asc: Boolean = false
    ): Result<ProgramRadioResponse> =
        apiGet(
            "/dj/program",
            mapOf("rid" to radioId, "limit" to limit, "offset" to offset, "asc" to asc)
        )

    suspend fun djSublist(limit: Int = 100, offset: Int = 0): Result<DjSublistResponse> =
        apiGet("/dj/sublist", mapOf("limit" to limit, "offset" to offset))

    suspend fun userCreatedRadios(uid: Long): Result<UserCreatedRadiosResponse> =
        apiGet("/user/audio", mapOf("uid" to uid))

    suspend fun djSubscribe(radioId: Long, subscribe: Boolean): Result<DjSubResponse> =
        apiGet("/dj/sub", mapOf("rid" to radioId, "t" to if (subscribe) 1 else 0))
}
