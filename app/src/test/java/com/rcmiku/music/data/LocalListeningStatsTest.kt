package com.rcmiku.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalListeningStatsTest {

    @Test
    fun accumulatesTotalsDailySourcesTracksAndCountsOnlyNewSessions() {
        var stats = LocalListeningStats()
        stats = LocalListeningStatsStore.recordListeningTick(
            stats = stats,
            dateKey = "2026-12-22",
            mediaId = "bili:BV1test",
            title = "夜曲 (B站版)",
            artist = "UP主",
            coverUrl = "https://i0.hdslb.com/cov.jpg",
            sourceType = "BILIBILI",
            deltaSec = 10L,
            isNewSession = false,
            nowMs = 1_000L
        )
        stats = LocalListeningStatsStore.recordListeningTick(
            stats = stats,
            dateKey = "2026-12-22",
            mediaId = "bili:BV1test",
            title = "夜曲 (B站版)",
            artist = "UP主",
            coverUrl = "https://i0.hdslb.com/cov.jpg",
            sourceType = "BILIBILI",
            deltaSec = 5L,
            isNewSession = true,
            nowMs = 2_000L
        )
        stats = LocalListeningStatsStore.recordListeningTick(
            stats = stats,
            dateKey = "2026-12-21",
            mediaId = "1001",
            title = "晴天",
            artist = "歌手",
            coverUrl = "",
            sourceType = "NETEASE",
            deltaSec = 60L,
            isNewSession = true,
            nowMs = 500L
        )

        assertEquals(75L, stats.totalSeconds)
        assertEquals(2, stats.totalPlays)
        assertEquals(15L, stats.dailySeconds["2026-12-22"])
        assertEquals(60L, stats.dailySeconds["2026-12-21"])
        assertEquals(15L, stats.sourceSeconds[LocalListeningStatsStore.SOURCE_BILIBILI])
        assertEquals(60L, stats.sourceSeconds[LocalListeningStatsStore.SOURCE_NETEASE])
        assertEquals(15L, stats.tracks["bili:BV1test"]?.totalSeconds)
        assertEquals(1, stats.tracks["bili:BV1test"]?.playCount)
    }

    @Test
    fun builds7DaySeriesAcrossMonthBoundaryAndFormatsChineseDurations() {
        val stats = LocalListeningStats(
            dailySeconds = mapOf(
                "2026-12-01" to 120L,
                "2026-11-28" to 300L
            )
        )
        val series = LocalListeningStatsStore.last7DaysSeries(stats, todayDateKey = "2026-12-01")
        assertEquals(7, series.size)
        assertEquals("2026-11-25" to 0L, series.first())
        assertEquals("2026-11-28" to 300L, series[3])
        assertEquals("2026-12-01" to 120L, series.last())

        assertEquals("45秒", LocalListeningStatsStore.formatDurationZh(45))
        assertEquals("32分", LocalListeningStatsStore.formatDurationZh(32 * 60))
        assertEquals("2小时", LocalListeningStatsStore.formatDurationZh(2 * 3600))
        assertEquals("2小时18分", LocalListeningStatsStore.formatDurationZh(2 * 3600 + 18 * 60))
    }

    @Test
    fun trimsDailyHistoryTo90DaysAndTracksToTop200() {
        val daily = (1..120).associate { i ->
            val key = "2026-%02d-%02d".format(((i - 1) / 28) + 1, ((i - 1) % 28) + 1)
            key to i.toLong()
        }
        val tracks = (1..250).associate { i ->
            "$i" to ListeningTrackStat(
                mediaId = "$i",
                title = "T$i",
                artist = "A",
                totalSeconds = i.toLong()
            )
        }
        val trimmed = LocalListeningStatsStore.trimStats(
            LocalListeningStats(dailySeconds = daily, tracks = tracks)
        )
        assertEquals(90, trimmed.dailySeconds.size)
        assertEquals(200, trimmed.tracks.size)
        assertTrue(trimmed.tracks.containsKey("250"))
        assertTrue(!trimmed.tracks.containsKey("1"))
    }
}
