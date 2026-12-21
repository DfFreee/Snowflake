package com.rcmiku.ncmapi.api.recognize

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMatchParsingTest {

    @Test
    fun parsesLegacyArtistsAlbumShapeAndSortsByScore() {
        val body = """
            {
              "code": 200,
              "data": {
                "result": [
                  {
                    "startTime": 45000,
                    "score": 60,
                    "song": {
                      "id": 1001,
                      "name": "Low Score",
                      "duration": 210000,
                      "artists": [{"id": 1, "name": "Artist A"}],
                      "album": {"id": 10, "name": "Album A", "picUrl": "https://img/a.jpg"}
                    }
                  },
                  {
                    "startTime": 12000,
                    "score": 95,
                    "song": {
                      "id": 2002,
                      "name": "Top Match",
                      "dt": 240000,
                      "ar": [{"id": 2, "name": "Artist B"}],
                      "al": {"id": 20, "name": "Album B", "picUrl": "https://img/b.jpg"}
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = RecognizeApi.parseAudioMatchResponse(body)
        assertEquals(200, parsed.code)
        assertEquals(2, parsed.candidates.size)
        assertEquals(2002L, parsed.candidates[0].song.id)
        assertEquals("Top Match", parsed.candidates[0].song.name)
        assertEquals(12000L, parsed.candidates[0].startTimeMs)
        assertEquals("https://img/b.jpg", parsed.candidates[0].song.al.picUrl)
        assertEquals(1001L, parsed.candidates[1].song.id)
        assertEquals("Artist A", parsed.candidates[1].song.ar.first().name)
        assertEquals("Album A", parsed.candidates[1].song.al.name)
    }

    @Test
    fun handlesEmptyResultAndNon200CodesGracefully() {
        val empty = RecognizeApi.parseAudioMatchResponse("""{"code":200,"data":{"result":[]}}""")
        assertEquals(200, empty.code)
        assertTrue(empty.candidates.isEmpty())

        val error = RecognizeApi.parseAudioMatchResponse("""{"code":400,"message":"bad request"}""")
        assertEquals(400, error.code)
        assertTrue(error.candidates.isEmpty())

        val garbage = RecognizeApi.parseAudioMatchResponse("not json")
        assertEquals(-1, garbage.code)
        assertTrue(garbage.candidates.isEmpty())
    }
}
