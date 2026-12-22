package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Serializable
data class ListeningTrackStat(
    val mediaId: String,
    val title: String,
    val artist: String,
    val coverUrl: String = "",
    val sourceType: String = "NETEASE", // "NETEASE" | "BILIBILI" | "LOCAL"
    val totalSeconds: Long = 0L,
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L
)

@Serializable
data class LocalListeningStats(
    val totalSeconds: Long = 0L,
    val totalPlays: Int = 0,
    val dailySeconds: Map<String, Long> = emptyMap(), // key = "yyyy-MM-dd", max 90 days
    val sourceSeconds: Map<String, Long> = emptyMap(), // "NETEASE" | "BILIBILI" | "LOCAL"
    val tracks: Map<String, ListeningTrackStat> = emptyMap() // top 200
)

/**
 * Pure local listening time statistics persisted in DataStore JSON.
 * Zero analytics SDKs, zero network uploads.
 */
object LocalListeningStatsStore {

    const val SOURCE_NETEASE = "NETEASE"
    const val SOURCE_BILIBILI = "BILIBILI"
    const val SOURCE_LOCAL = "LOCAL"
    const val MAX_DAILY_ENTRIES = 90
    const val MAX_TRACK_ENTRIES = 200

    private val statsKey = stringPreferencesKey("local_listening_stats_json_v1")
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val jsonParser = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun todayDateKey(): String = LocalDate.now().format(dateFormatter)

    fun recordListeningTick(
        stats: LocalListeningStats,
        dateKey: String,
        mediaId: String,
        title: String,
        artist: String,
        coverUrl: String,
        sourceType: String,
        deltaSec: Long,
        isNewSession: Boolean,
        nowMs: Long
    ): LocalListeningStats {
        if (deltaSec <= 0L && !isNewSession) return stats
        val safeDelta = deltaSec.coerceAtLeast(0L)
        val normalizedSource = sourceType.uppercase().takeIf {
            it == SOURCE_NETEASE || it == SOURCE_BILIBILI || it == SOURCE_LOCAL
        } ?: SOURCE_NETEASE

        val nextDaily = stats.dailySeconds.toMutableMap()
        if (safeDelta > 0L && dateKey.isNotBlank()) {
            nextDaily[dateKey] = (nextDaily[dateKey] ?: 0L) + safeDelta
        }

        val nextSource = stats.sourceSeconds.toMutableMap()
        if (safeDelta > 0L) {
            nextSource[normalizedSource] = (nextSource[normalizedSource] ?: 0L) + safeDelta
        }

        val nextTracks = stats.tracks.toMutableMap()
        if (mediaId.isNotBlank()) {
            val existing = nextTracks[mediaId]
            nextTracks[mediaId] = ListeningTrackStat(
                mediaId = mediaId,
                title = title.ifBlank { existing?.title.orEmpty() },
                artist = artist.ifBlank { existing?.artist.orEmpty() },
                coverUrl = coverUrl.ifBlank { existing?.coverUrl.orEmpty() },
                sourceType = normalizedSource,
                totalSeconds = (existing?.totalSeconds ?: 0L) + safeDelta,
                playCount = (existing?.playCount ?: 0) + if (isNewSession) 1 else 0,
                lastPlayedAtMs = maxOf(existing?.lastPlayedAtMs ?: 0L, nowMs)
            )
        }

        val updated = LocalListeningStats(
            totalSeconds = stats.totalSeconds + safeDelta,
            totalPlays = stats.totalPlays + if (isNewSession) 1 else 0,
            dailySeconds = nextDaily,
            sourceSeconds = nextSource,
            tracks = nextTracks
        )
        return trimStats(updated)
    }

    fun trimStats(
        stats: LocalListeningStats,
        keepDays: Int = MAX_DAILY_ENTRIES,
        keepTracks: Int = MAX_TRACK_ENTRIES
    ): LocalListeningStats {
        val trimmedDaily = if (stats.dailySeconds.size > keepDays) {
            stats.dailySeconds.entries
                .sortedBy { it.key }
                .takeLast(keepDays)
                .associate { it.key to it.value }
        } else stats.dailySeconds

        val trimmedTracks = if (stats.tracks.size > keepTracks) {
            stats.tracks.entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, ListeningTrackStat>> { it.value.totalSeconds }
                        .thenByDescending { it.value.lastPlayedAtMs }
                )
                .take(keepTracks)
                .associate { it.key to it.value }
        } else stats.tracks

        return stats.copy(dailySeconds = trimmedDaily, tracks = trimmedTracks)
    }

    /**
     * Returns ascending 7-day series ending on [todayDateKey], filling missing days with 0L.
     */
    fun last7DaysSeries(
        stats: LocalListeningStats,
        todayDateKey: String = todayDateKey()
    ): List<Pair<String, Long>> {
        val today = runCatching { LocalDate.parse(todayDateKey, dateFormatter) }
            .getOrElse { LocalDate.now() }
        return (6L downTo 0L).map { daysAgo ->
            val date = today.minusDays(daysAgo)
            val key = date.format(dateFormatter)
            key to (stats.dailySeconds[key] ?: 0L)
        }
    }

    fun formatDurationZh(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        if (safe < 60L) return "${safe}秒"
        val totalMinutes = safe / 60L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours == 0L -> "${minutes}分"
            minutes == 0L -> "${hours}小时"
            else -> "${hours}小时${minutes}分"
        }
    }

    fun decode(raw: String?): LocalListeningStats {
        if (raw.isNullOrBlank()) return LocalListeningStats()
        return runCatching {
            trimStats(jsonParser.decodeFromString<LocalListeningStats>(raw))
        }.getOrDefault(LocalListeningStats())
    }

    fun encode(stats: LocalListeningStats): String =
        jsonParser.encodeToString(trimStats(stats))

    fun observe(context: Context): Flow<LocalListeningStats> =
        context.dataStore.data.map { prefs -> decode(prefs[statsKey]) }

    suspend fun get(context: Context): LocalListeningStats =
        observe(context).first()

    suspend fun record(
        context: Context,
        dateKey: String,
        mediaId: String,
        title: String,
        artist: String,
        coverUrl: String,
        sourceType: String,
        deltaSec: Long,
        isNewSession: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (deltaSec <= 0L && !isNewSession) return
        context.dataStore.edit { prefs ->
            val current = decode(prefs[statsKey])
            val updated = recordListeningTick(
                stats = current,
                dateKey = dateKey,
                mediaId = mediaId,
                title = title,
                artist = artist,
                coverUrl = coverUrl,
                sourceType = sourceType,
                deltaSec = deltaSec,
                isNewSession = isNewSession,
                nowMs = nowMs
            )
            prefs[statsKey] = encode(updated)
        }
    }

    suspend fun clear(context: Context) {
        context.dataStore.edit { prefs ->
            prefs.remove(statsKey)
        }
    }

    suspend fun replaceAll(context: Context, stats: LocalListeningStats) {
        context.dataStore.edit { prefs ->
            prefs[statsKey] = encode(stats)
        }
    }
}
