package com.rcmiku.ncmapi

import com.rcmiku.ncmapi.model.IntelligenceItem
import com.rcmiku.ncmapi.model.IntelligenceListResponse
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelligenceItemParsingTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesRecommendedTrueFalseAndMissingAsDefaultFalse() {
        val raw = """
            {
              "code": 200,
              "data": [
                {"id": 1, "type": "song", "recommended": true, "songInfo": {"id": 101, "name": "新歌"}},
                {"id": 2, "type": "song", "recommended": false, "songInfo": {"id": 102, "name": "老歌"}},
                {"id": 3, "type": "song", "songInfo": {"id": 103, "name": "缺省字段"}}
              ]
            }
        """.trimIndent()
        val parsed = json.decodeFromString<IntelligenceListResponse>(raw)
        assertEquals(200, parsed.code)
        assertEquals(3, parsed.data.size)
        assertTrue(parsed.data[0].recommended)
        assertFalse(parsed.data[1].recommended)
        assertFalse(parsed.data[2].recommended)
        assertEquals(IntelligenceItem(id = 3, type = "song", recommended = false, songInfo = parsed.data[2].songInfo), parsed.data[2])
    }
}
