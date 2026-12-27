package com.rcmiku.music.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import com.rcmiku.music.constants.MediaSessionConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioTrackInfoResolverTest {

    @Test
    fun mapsCommonAudioCodecsAccurately() {
        assertEquals("FLAC", AudioTrackInfoResolver.formatCodecLabel("audio/flac", null))
        assertEquals("MP3", AudioTrackInfoResolver.formatCodecLabel("audio/mpeg", null))
        assertEquals("AAC", AudioTrackInfoResolver.formatCodecLabel("audio/mp4a-latm", "mp4a.40.2"))
        assertEquals("Opus", AudioTrackInfoResolver.formatCodecLabel("audio/opus", "opus"))
        assertEquals("OGG", AudioTrackInfoResolver.formatCodecLabel("audio/vorbis", null))
        assertEquals("WAV", AudioTrackInfoResolver.formatCodecLabel("audio/raw", null))
        assertEquals("ALAC", AudioTrackInfoResolver.formatCodecLabel("audio/alac", "alac"))
        assertEquals("AAC", AudioTrackInfoResolver.formatCodecLabel("audio/mp4", "mp4a.40.2"))
        assertEquals("FLAC", AudioTrackInfoResolver.formatCodecLabel(null, null, fallbackHint = "flac"))
        assertEquals(AudioTrackInfoResolver.UNKNOWN, AudioTrackInfoResolver.formatCodecLabel(null, null))
    }

    @Test
    fun formatsSampleRateWithDecimalPrecisionAndRejectsInvalidValues() {
        assertEquals("44.1 kHz", AudioTrackInfoResolver.formatSampleRateHz(44100))
        assertEquals("48 kHz", AudioTrackInfoResolver.formatSampleRateHz(48000))
        assertEquals("96 kHz", AudioTrackInfoResolver.formatSampleRateHz(96000))
        assertEquals("22.05 kHz", AudioTrackInfoResolver.formatSampleRateHz(22050))
        assertEquals("11.025 kHz", AudioTrackInfoResolver.formatSampleRateHz(11025))
        assertEquals(AudioTrackInfoResolver.UNKNOWN, AudioTrackInfoResolver.formatSampleRateHz(Format.NO_VALUE))
        assertEquals(AudioTrackInfoResolver.UNKNOWN, AudioTrackInfoResolver.formatSampleRateHz(0))
        assertEquals(AudioTrackInfoResolver.UNKNOWN, AudioTrackInfoResolver.formatSampleRateHz(-48000))
    }

    @Test
    fun distinguishesAverageAndReferenceBitrateAndNeverOutputsZeroKbps() {
        assertEquals(
            "320 kbps（平均）",
            AudioTrackInfoResolver.formatBitrate(
                averageBitrateBps = 320_000,
                peakBitrateBps = 400_000,
                bitrateBps = 320_000
            )
        )
        assertEquals(
            "约 192 kbps（参考）",
            AudioTrackInfoResolver.formatBitrate(
                averageBitrateBps = Format.NO_VALUE,
                peakBitrateBps = 192_000,
                bitrateBps = 192_000
            )
        )
        assertEquals(
            "约 128 kbps（参考）",
            AudioTrackInfoResolver.formatBitrate(
                averageBitrateBps = Format.NO_VALUE,
                peakBitrateBps = Format.NO_VALUE,
                bitrateBps = 128_000
            )
        )
        assertEquals(
            AudioTrackInfoResolver.UNKNOWN,
            AudioTrackInfoResolver.formatBitrate(
                averageBitrateBps = Format.NO_VALUE,
                peakBitrateBps = 0,
                bitrateBps = -1
            )
        )
    }

    @Test
    fun formatsChannelsBitDepthAndDurationHonestly() {
        assertEquals("单声道", AudioTrackInfoResolver.formatChannelCount(1))
        assertEquals("双声道", AudioTrackInfoResolver.formatChannelCount(2))
        assertEquals("5.1 声道", AudioTrackInfoResolver.formatChannelCount(6))
        assertEquals("4 声道", AudioTrackInfoResolver.formatChannelCount(4))
        assertEquals(AudioTrackInfoResolver.UNKNOWN, AudioTrackInfoResolver.formatChannelCount(0))

        assertEquals("16-bit", AudioTrackInfoResolver.formatBitDepth(C.ENCODING_PCM_16BIT))
        assertEquals("24-bit", AudioTrackInfoResolver.formatBitDepth(C.ENCODING_PCM_24BIT))
        assertEquals("32-bit float", AudioTrackInfoResolver.formatBitDepth(C.ENCODING_PCM_FLOAT))
        assertNull(AudioTrackInfoResolver.formatBitDepth(Format.NO_VALUE))

        assertEquals("3:45", AudioTrackInfoResolver.formatDurationMs(225_000L))
        assertEquals("1:02:03", AudioTrackInfoResolver.formatDurationMs(3_723_000L))
        assertEquals(AudioTrackInfoResolver.UNKNOWN, AudioTrackInfoResolver.formatDurationMs(0L))
    }

    @Test
    fun ignoresStaleFormatSnapshotWhenTrackChangesAndResolvesSourceLabels() {
        val staleFlac = RawAudioFormatSnapshot(
            mediaId = "1001",
            sampleMimeType = "audio/flac",
            sampleRateHz = 96000,
            averageBitrateBps = 2_800_000,
            channelCount = 2,
            pcmEncoding = C.ENCODING_PCM_24BIT
        )
        val info = AudioTrackInfoResolver.resolve(
            mediaId = "1002",
            title = "新歌曲",
            artist = "歌手",
            sourceName = MediaSessionConstants.SOURCE_LIST,
            hasBiliOverride = false,
            durationMs = 200_000L,
            format = staleFlac
        )
        assertEquals("网易云", info.sourceLabel)
        assertEquals(AudioTrackInfoResolver.UNKNOWN, info.codecLabel)
        assertEquals(AudioTrackInfoResolver.UNKNOWN, info.sampleRateLabel)
        assertEquals(AudioTrackInfoResolver.UNKNOWN, info.bitrateLabel)
        assertEquals(AudioTrackInfoResolver.UNKNOWN, info.channelLabel)
        assertNull(info.bitDepthLabel)

        assertEquals("本地音乐", AudioTrackInfoResolver.resolveSourceLabel("local:42", null, false))
        assertEquals("B 站音源", AudioTrackInfoResolver.resolveSourceLabel("bili:BV1xx", null, false))
        assertEquals("B 站音源", AudioTrackInfoResolver.resolveSourceLabel("1234", null, true))
        assertEquals("云盘", AudioTrackInfoResolver.resolveSourceLabel("1234", MediaSessionConstants.SOURCE_CLOUD, false))
        assertEquals("播客", AudioTrackInfoResolver.resolveSourceLabel("1234", MediaSessionConstants.SOURCE_RADIO, false))
    }

    @Test
    fun usesLocalFallbackOnlyForMatchingTrackWhenFormatMissingBitrate() {
        val localInfo = AudioTrackInfoResolver.resolve(
            mediaId = "local:99",
            title = "本地无损",
            artist = "测试",
            sourceName = MediaSessionConstants.SOURCE_LOCAL,
            hasBiliOverride = false,
            durationMs = 180_000L,
            format = RawAudioFormatSnapshot(
                mediaId = "local:99",
                sampleMimeType = "audio/flac",
                sampleRateHz = 44100,
                averageBitrateBps = Format.NO_VALUE,
                peakBitrateBps = Format.NO_VALUE,
                bitrateBps = Format.NO_VALUE,
                channelCount = 2,
                pcmEncoding = C.ENCODING_PCM_16BIT
            ),
            localFallback = LocalAudioMetadataFallback(
                mediaId = "local:99",
                bitrateBps = 960_000,
                sampleRateHz = 44100,
                mimeType = "audio/flac"
            )
        )
        assertEquals("FLAC", localInfo.codecLabel)
        assertEquals("44.1 kHz", localInfo.sampleRateLabel)
        assertEquals("约 960 kbps（参考）", localInfo.bitrateLabel)
        assertEquals("16-bit", localInfo.bitDepthLabel)
    }
}
