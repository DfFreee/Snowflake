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
        assertEquals(15L, stats.tracks["bili:bv1test"]?.totalSeconds)
        assertEquals(1, stats.tracks["bili:bv1test"]?.playCount)
        assertEquals("bili:BV1test", stats.tracks["bili:bv1test"]?.rawMediaId)
    }

    @Test
    fun topTracksSortsByDurationAndPlayCountWithDeterministicTieBreakersAndMatchesTrimStats() {
        val tracks = mapOf(
            "m_b" to ListeningTrackStat("m_b", "B", "A", totalSeconds = 300L, playCount = 2, lastPlayedAtMs = 500L),
            "m_a" to ListeningTrackStat("m_a", "A", "A", totalSeconds = 300L, playCount = 2, lastPlayedAtMs = 500L),
            "m_newer" to ListeningTrackStat("m_newer", "N", "A", totalSeconds = 300L, playCount = 2, lastPlayedAtMs = 900L),
            "m_more_plays" to ListeningTrackStat("m_more_plays", "P", "A", totalSeconds = 300L, playCount = 5, lastPlayedAtMs = 100L),
            "m_longest" to ListeningTrackStat("m_longest", "L", "A", totalSeconds = 400L, playCount = 1, lastPlayedAtMs = 50L),
            "m_most_plays_short" to ListeningTrackStat("m_most_plays_short", "S", "A", totalSeconds = 120L, playCount = 9, lastPlayedAtMs = 10L)
        )
        val stats = LocalListeningStats(tracks = tracks)

        assertEquals(
            listOf("m_longest", "m_more_plays", "m_newer", "m_a", "m_b", "m_most_plays_short"),
            LocalListeningStatsStore.topTracks(stats, ListeningStatsSortBy.DURATION, limit = 20).map { it.mediaId }
        )
        assertEquals(
            listOf("m_most_plays_short", "m_more_plays", "m_newer", "m_a", "m_b", "m_longest"),
            LocalListeningStatsStore.topTracks(stats, ListeningStatsSortBy.PLAY_COUNT, limit = 20).map { it.mediaId }
        )

        // trimStats must reuse the exact same deterministic DURATION comparator
        val trimmed = LocalListeningStatsStore.trimStats(stats, keepTracks = 4)
        assertEquals(
            setOf("m_longest", "m_more_plays", "m_newer", "m_a"),
            trimmed.tracks.keys
        )
    }

    @Test
    fun formatTrackDurationZhShowsExactSeconds() {
        assertEquals("0秒", LocalListeningStatsStore.formatTrackDurationZh(-5))
        assertEquals("45秒", LocalListeningStatsStore.formatTrackDurationZh(45))
        assertEquals("5分0秒", LocalListeningStatsStore.formatTrackDurationZh(300))
        assertEquals("5分23秒", LocalListeningStatsStore.formatTrackDurationZh(323))
        assertEquals("1小时0分", LocalListeningStatsStore.formatTrackDurationZh(3600))
        assertEquals("1小时2分", LocalListeningStatsStore.formatTrackDurationZh(3720))
        assertEquals("1小时2分5秒", LocalListeningStatsStore.formatTrackDurationZh(3725))
    }

    @Test
    fun mergesBiliCaseVariantsAndPreservesDistinctCidsAndOriginalCaseForPlayback() {
        val legacy = LocalListeningStats(
            tracks = mapOf(
                "bili:BV1AbC" to ListeningTrackStat(
                    mediaId = "bili:BV1AbC",
                    title = "Old Title",
                    artist = "UP",
                    sourceType = "BILIBILI",
                    totalSeconds = 40L,
                    playCount = 1,
                    lastPlayedAtMs = 1_000L
                ),
                "bili:bv1abc" to ListeningTrackStat(
                    mediaId = "bili:bv1abc",
                    title = "New Title",
                    artist = "UP",
                    sourceType = "BILIBILI",
                    totalSeconds = 60L,
                    playCount = 2,
                    lastPlayedAtMs = 2_000L
                ),
                "bili:BV1AbC:111" to ListeningTrackStat(
                    mediaId = "bili:BV1AbC:111",
                    title = "Part 1",
                    artist = "UP",
                    sourceType = "BILIBILI",
                    totalSeconds = 20L,
                    playCount = 1,
                    lastPlayedAtMs = 1_500L
                ),
                "bili:bv1abc:222" to ListeningTrackStat(
                    mediaId = "bili:bv1abc:222",
                    title = "Part 2",
                    artist = "UP",
                    sourceType = "BILIBILI",
                    totalSeconds = 30L,
                    playCount = 1,
                    lastPlayedAtMs = 1_600L
                )
            )
        )

        val normalized = LocalListeningStatsStore.trimStats(legacy)
        assertEquals(3, normalized.tracks.size)
        val mergedSingle = normalized.tracks["bili:bv1abc"]!!
        assertEquals(100L, mergedSingle.totalSeconds)
        assertEquals(3, mergedSingle.playCount)
        assertEquals(2_000L, mergedSingle.lastPlayedAtMs)
        assertEquals("New Title", mergedSingle.title)
        assertEquals("bili:BV1AbC", mergedSingle.rawMediaId)
        assertTrue(normalized.tracks.containsKey("bili:bv1abc:111"))
        assertTrue(normalized.tracks.containsKey("bili:bv1abc:222"))
        assertEquals("bili:BV1AbC:111", normalized.tracks["bili:bv1abc:111"]?.rawMediaId)

        val updated = LocalListeningStatsStore.recordListeningTick(
            stats = normalized,
            dateKey = "2026-12-30",
            mediaId = "bili:BV1AbC",
            title = "Latest Title",
            artist = "UP",
            coverUrl = "",
            sourceType = "BILIBILI",
            deltaSec = 10L,
            isNewSession = false,
            nowMs = 3_000L
        )
        assertEquals(3, updated.tracks.size)
        assertEquals(110L, updated.tracks["bili:bv1abc"]?.totalSeconds)
        assertEquals("bili:BV1AbC", updated.tracks["bili:bv1abc"]?.rawMediaId)
    }

    @Test
    fun capsSingleTickDeltaAt300Seconds() {
        val updated = LocalListeningStatsStore.recordListeningTick(
            stats = LocalListeningStats(),
            dateKey = "2026-12-30",
            mediaId = "1001",
            title = "Song",
            artist = "Artist",
            coverUrl = "",
            sourceType = "NETEASE",
            deltaSec = 9999L,
            isNewSession = true,
            nowMs = 1_000L
        )
        assertEquals(300L, updated.totalSeconds)
        assertEquals(300L, updated.dailySeconds["2026-12-30"])
        assertEquals(300L, updated.sourceSeconds[LocalListeningStatsStore.SOURCE_NETEASE])
        assertEquals(300L, updated.tracks["1001"]?.totalSeconds)
        assertEquals(1, updated.tracks["1001"]?.playCount)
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
