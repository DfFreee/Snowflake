package com.rcmiku.music.local

import android.media.MediaMuxer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VideoAudioExtractorSpecTest {

    @Test
    fun `aac and amr route to m4a mp4 container`() {
        val aac = VideoAudioExtractor.selectMuxerSpec("audio/mp4a-latm", apiLevel = 34)
        assertNotNull(aac)
        assertEquals(MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4, aac!!.muxerFormat)
        assertEquals("m4a", aac.extension)
        assertEquals("audio/mp4", aac.outputMime)

        val amr = VideoAudioExtractor.selectMuxerSpec("audio/amr-wb", apiLevel = 28)
        assertNotNull(amr)
        assertEquals("m4a", amr!!.extension)
    }

    @Test
    fun `opus adapts container by api level`() {
        val opusQ = VideoAudioExtractor.selectMuxerSpec("audio/opus", apiLevel = 29)
        assertNotNull(opusQ)
        assertEquals("ogg", opusQ!!.extension)
        assertEquals("audio/ogg", opusQ.outputMime)

        val opusP = VideoAudioExtractor.selectMuxerSpec("audio/opus", apiLevel = 28)
        assertNotNull(opusP)
        assertEquals("webm", opusP!!.extension)
        assertEquals("audio/webm", opusP.outputMime)
    }

    @Test
    fun `mp3 requires api 29 plus and vorbis uses webm`() {
        assertNotNull(VideoAudioExtractor.selectMuxerSpec("audio/mpeg", apiLevel = 29))
        assertNull(VideoAudioExtractor.selectMuxerSpec("audio/mpeg", apiLevel = 28))

        val vorbis = VideoAudioExtractor.selectMuxerSpec("audio/vorbis", apiLevel = 28)
        assertNotNull(vorbis)
        assertEquals("webm", vorbis!!.extension)
    }

    @Test
    fun `unsupported codecs return null safely`() {
        assertNull(VideoAudioExtractor.selectMuxerSpec("audio/ac3", apiLevel = 36))
        assertNull(VideoAudioExtractor.selectMuxerSpec("audio/vnd.dts", apiLevel = 36))
        assertNull(VideoAudioExtractor.selectMuxerSpec("audio/flac", apiLevel = 36))
        assertNull(VideoAudioExtractor.selectMuxerSpec("", apiLevel = 36))
    }

    @Test
    fun `sanitizeFileName removes illegal filesystem chars`() {
        assertEquals("Live_Concert_2026_10_01", VideoAudioExtractor.sanitizeFileName("Live/Concert:2026*10?01"))
        assertEquals("My_Track", VideoAudioExtractor.sanitizeFileName("  My_Track... "))
    }
}
