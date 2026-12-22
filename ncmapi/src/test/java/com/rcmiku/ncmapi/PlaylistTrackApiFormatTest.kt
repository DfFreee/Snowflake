package com.rcmiku.ncmapi

import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.buildPlaylistManipulateParams
import com.rcmiku.ncmapi.model.ApiCodeResponse
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PlaylistTrackApiFormatTest {

    private val parser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun buildsStandardManipulateAddAndDelParams() {
        val addParams = buildPlaylistManipulateParams(
            op = "add",
            pid = "123456",
            trackIds = listOf("1001", " 1002 ", "")
        )
        assertEquals("add", addParams["op"])
        assertEquals("123456", addParams["pid"])
        assertEquals("[1001,1002]", addParams["trackIds"])
        assertEquals("true", addParams["imme"])

        val delParams = buildPlaylistManipulateParams(
            op = "del",
            pid = "123456",
            trackIds = listOf("2001")
        )
        assertEquals("del", delParams["op"])
        assertEquals("123456", delParams["pid"])
        assertEquals("[2001]", delParams["trackIds"])
        assertEquals("true", delParams["imme"])
    }

    @Test
    fun mapsKnownPlaylistErrorCodesToFriendlyChinese() {
        assertEquals("歌曲已在歌单中", AccountApi.mapPlaylistManipulateError(502, "track exists"))
        assertEquals(
            "该歌单为系统只读歌单或无编辑权限",
            AccountApi.mapPlaylistManipulateError(1016, "无权限操作歌单")
        )
        assertEquals("自定义服务端提示", AccountApi.mapPlaylistManipulateError(400, "自定义服务端提示"))
        assertEquals("操作失败（code=500）", AccountApi.mapPlaylistManipulateError(500, null))
    }

    @Test
    fun parsesNestedBodyAndStatusFieldsInApiCodeResponse() {
        val raw = """
            {
              "status": 200,
              "body": { "code": 502, "message": "歌单内歌曲重复" }
            }
        """.trimIndent()
        val resp = parser.decodeFromString<ApiCodeResponse>(raw)
        assertEquals(200, resp.status)
        assertNotNull(resp.body)
        assertEquals(502, resp.body?.code)
        assertEquals("歌单内歌曲重复", resp.body?.message)
    }
}
