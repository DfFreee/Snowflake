package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.appearance.GlassRenderMode
import com.rcmiku.music.appearance.GlassStyle
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.appearance.WidgetBgCropsCodec
import com.rcmiku.music.appearance.WidgetStyle
import com.rcmiku.music.constants.alwaysSkipPreviousKey
import com.rcmiku.music.constants.biliAudioFallbackKey
import com.rcmiku.music.constants.floatingLyricAlphaKey
import com.rcmiku.music.constants.floatingLyricBgAlphaKey
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.floatingLyricFontSizeSpKey
import com.rcmiku.music.constants.floatingLyricLockedKey
import com.rcmiku.music.constants.floatingLyricShowTranslationKey
import com.rcmiku.music.constants.lyricFontScaleKey
import com.rcmiku.music.constants.autoResumeAfterExternalAudioKey
import com.rcmiku.music.constants.pauseOnOtherMediaAudioKey
import com.rcmiku.music.constants.systemLyricPushKey
import com.rcmiku.music.island.DynamicIslandOverlayController
import com.rcmiku.music.island.FloatingLyricOverlayController
import com.rcmiku.music.local.LocalMusicFilterState
import com.rcmiku.music.local.LocalMusicFilterStore
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AppearanceBackupDto(
    val uiStyleMode: String = UiStyleMode.LIQUID_GLASS.name,
    val backdropMode: String = BackdropMode.ALBUM_FLOW.name,
    val glassStyle: String = GlassStyle.LIQUID_GLASS.name,
    val glassRenderMode: String = GlassRenderMode.SMOOTH_PREBLURRED.name,
    val wallpaperBlurDp: Float = AppearanceSettings.DEFAULT_WALLPAPER_BLUR_DP,
    val glassBlurDp: Float = AppearanceSettings.DEFAULT_GLASS_BLUR_DP,
    val glassOpacity: Float = AppearanceSettings.DEFAULT_GLASS_OPACITY,
    val manualScrimAlpha: Float = AppearanceSettings.AUTO_SCRIM_SENTINEL,
    val followArtworkColor: Boolean = true,
    val listTextReadabilityBackdrop: Boolean = false,
    val widgetStyle: String = WidgetStyle.SYSTEM_GLASS.name,
    val widgetOpacity: Float = AppearanceSettings.DEFAULT_WIDGET_OPACITY,
    val widgetBgBlurDp: Float = AppearanceSettings.DEFAULT_WIDGET_BG_BLUR_DP,
    val widgetBgCropsJson: String = "",
    val globalIslandEnabled: Boolean = false,
    val islandHideInLandscape: Boolean = true
)

/**
 * Schema-versioned local JSON backup payload.
 * SECURITY INVARIANT: NEVER includes ncmCookie (MUSIC_U/__csrf), userId,
 * unblockBaseUrl, or githubMirrorPrefix!
 */
@Serializable
data class SnowflakeBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long = 0L,
    val dislikedTracks: List<DislikedTrack> = emptyList(),
    val dislikedArtists: List<DislikedArtist> = emptyList(),
    val appearance: AppearanceBackupDto = AppearanceBackupDto(),
    val alwaysSkipPrevious: Boolean = true,
    val biliAudioFallbackEnabled: Boolean = false,
    val lyricFontScale: Float = 1.0f,
    val lyricOffsets: Map<String, Long> = emptyMap(),
    val customAudioSources: Map<Long, BiliSourceOverride> = emptyMap(),
    val biliFavorites: List<BiliFavoriteTrack> = emptyList(),
    val localListeningStats: LocalListeningStats = LocalListeningStats(),
    val customLyricBindings: Map<String, CustomLyricBinding> = emptyMap(),
    val systemLyricPushEnabled: Boolean = false,
    val floatingLyricEnabled: Boolean = false,
    val floatingLyricFontSizeSp: Float = 16f,
    val floatingLyricAlpha: Float = 0.88f,
    val floatingLyricBgAlpha: Float = 0.0f,
    val floatingLyricShowTranslation: Boolean = true,
    val floatingLyricLocked: Boolean = false,
    val pauseOnOtherMediaAudio: Boolean = true,
    val autoResumeAfterExternalAudio: Boolean = true,
    val localMusicFilter: LocalMusicFilterState = LocalMusicFilterState(),
    val playlistLastPlayed: Map<String, LastPlayedTrackRecord> = emptyMap()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class BackupRestoreSummary(
    val dislikedTracksCount: Int,
    val dislikedArtistsCount: Int,
    val lyricOffsetsCount: Int,
    val customSourcesCount: Int
)

object SettingsBackupManager {

    private val backupJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodePayload(payload: SnowflakeBackupPayload): String =
        backupJson.encodeToString(payload)

    fun decodePayload(rawJson: String): Result<SnowflakeBackupPayload> = runCatching {
        val parsed = backupJson.decodeFromString<SnowflakeBackupPayload>(rawJson)
        check(parsed.schemaVersion >= 1) { "不支持的备份文件版本" }
        parsed
    }

    suspend fun exportToJson(context: Context): String {
        val prefs = context.dataStore.data.first()
        val appearance = AppearanceRepository.observe(context).first()
        val tracks = DislikedTrackRepository.observeTracks(context).first()
        val artists = DislikedTrackRepository.observeArtists(context).first()
        val offsets = LyricOffsetStore.observeAll(context).first()
        val sources = CustomAudioSourceStore.observeAll(context).first()
        val biliFavorites = BiliFavoriteStore.getAll(context)
        val listeningStats = LocalListeningStatsStore.get(context)
        val lyricBindings = CustomLyricBindingStore.getAll(context)
        val localMusicFilter = LocalMusicFilterStore.get(context)
        val playlistLastPlayed = PlaylistLastPlayedStore.getAll(context)

        val payload = SnowflakeBackupPayload(
            schemaVersion = SnowflakeBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAtMs = System.currentTimeMillis(),
            dislikedTracks = tracks,
            dislikedArtists = artists,
            appearance = AppearanceBackupDto(
                uiStyleMode = appearance.uiStyleMode.name,
                backdropMode = appearance.backdropMode.name,
                glassStyle = appearance.glassStyle.name,
                glassRenderMode = appearance.glassRenderMode.name,
                wallpaperBlurDp = appearance.wallpaperBlurDp,
                glassBlurDp = appearance.glassBlurDp,
                glassOpacity = appearance.glassOpacity,
                manualScrimAlpha = appearance.manualScrimAlpha,
                followArtworkColor = appearance.followArtworkColor,
                listTextReadabilityBackdrop = appearance.listTextReadabilityBackdrop,
                widgetStyle = appearance.widgetStyle.name,
                widgetOpacity = appearance.widgetOpacity,
                widgetBgBlurDp = appearance.widgetBgBlurDp,
                widgetBgCropsJson = WidgetBgCropsCodec.encode(appearance.widgetBgCrops),
                globalIslandEnabled = appearance.globalIslandEnabled,
                islandHideInLandscape = appearance.islandHideInLandscape
            ),
            alwaysSkipPrevious = prefs[alwaysSkipPreviousKey] ?: true,
            biliAudioFallbackEnabled = prefs[biliAudioFallbackKey] ?: false,
            lyricFontScale = (prefs[lyricFontScaleKey] ?: 1.0f).coerceIn(0.8f, 1.4f),
            lyricOffsets = offsets,
            customAudioSources = sources,
            biliFavorites = biliFavorites,
            localListeningStats = listeningStats,
            customLyricBindings = lyricBindings,
            systemLyricPushEnabled = prefs[systemLyricPushKey] ?: false,
            floatingLyricEnabled = prefs[floatingLyricEnabledKey] ?: false,
            floatingLyricFontSizeSp = (prefs[floatingLyricFontSizeSpKey] ?: 16f).coerceIn(12f, 26f),
            floatingLyricAlpha = (prefs[floatingLyricAlphaKey] ?: 0.88f).coerceIn(0.4f, 1.0f),
            floatingLyricBgAlpha = (prefs[floatingLyricBgAlphaKey] ?: 0.0f).coerceIn(0.0f, 0.80f),
            floatingLyricShowTranslation = prefs[floatingLyricShowTranslationKey] ?: true,
            floatingLyricLocked = prefs[floatingLyricLockedKey] ?: false,
            pauseOnOtherMediaAudio = prefs[pauseOnOtherMediaAudioKey] ?: true,
            autoResumeAfterExternalAudio = prefs[autoResumeAfterExternalAudioKey] ?: true,
            localMusicFilter = localMusicFilter,
            playlistLastPlayed = playlistLastPlayed
        )
        return encodePayload(payload)
    }

    suspend fun restoreFromJson(context: Context, rawJson: String): Result<BackupRestoreSummary> = runCatching {
        val payload = decodePayload(rawJson).getOrThrow()

        DislikedTrackRepository.replaceTracks(context, payload.dislikedTracks)
        DislikedTrackRepository.replaceArtists(context, payload.dislikedArtists)

        val dto = payload.appearance
        AppearanceRepository.update(context) { current ->
            val mode = runCatching { BackdropMode.valueOf(dto.backdropMode) }
                .getOrDefault(current.backdropMode)
            val resolvedMode = if (mode == BackdropMode.CUSTOM_IMAGE && !current.hasCustomWallpaper) {
                BackdropMode.ALBUM_FLOW
            } else mode
            current.copy(
                uiStyleMode = runCatching { UiStyleMode.valueOf(dto.uiStyleMode) }
                    .getOrDefault(current.uiStyleMode),
                backdropMode = resolvedMode,
                glassStyle = runCatching { GlassStyle.valueOf(dto.glassStyle) }
                    .getOrDefault(current.glassStyle),
                glassRenderMode = runCatching { GlassRenderMode.valueOf(dto.glassRenderMode) }
                    .getOrDefault(current.glassRenderMode),
                wallpaperBlurDp = dto.wallpaperBlurDp,
                glassBlurDp = dto.glassBlurDp,
                glassOpacity = dto.glassOpacity,
                manualScrimAlpha = dto.manualScrimAlpha,
                followArtworkColor = dto.followArtworkColor,
                listTextReadabilityBackdrop = dto.listTextReadabilityBackdrop,
                widgetStyle = WidgetStyle.fromStoredName(dto.widgetStyle),
                widgetOpacity = dto.widgetOpacity
                    .coerceIn(AppearanceSettings.MIN_WIDGET_OPACITY, AppearanceSettings.MAX_WIDGET_OPACITY),
                widgetBgBlurDp = dto.widgetBgBlurDp
                    .coerceIn(AppearanceSettings.MIN_WIDGET_BG_BLUR_DP, AppearanceSettings.MAX_WIDGET_BG_BLUR_DP),
                widgetBgCrops = WidgetBgCropsCodec.decode(dto.widgetBgCropsJson),
                globalIslandEnabled = dto.globalIslandEnabled,
                islandHideInLandscape = dto.islandHideInLandscape
            )
        }

        context.dataStore.edit { prefs ->
            prefs[alwaysSkipPreviousKey] = payload.alwaysSkipPrevious
            prefs[biliAudioFallbackKey] = payload.biliAudioFallbackEnabled
            prefs[lyricFontScaleKey] = payload.lyricFontScale.coerceIn(0.8f, 1.4f)
            prefs[systemLyricPushKey] = payload.systemLyricPushEnabled
            prefs[floatingLyricEnabledKey] = payload.floatingLyricEnabled
            prefs[floatingLyricFontSizeSpKey] = payload.floatingLyricFontSizeSp.coerceIn(12f, 26f)
            prefs[floatingLyricAlphaKey] = payload.floatingLyricAlpha.coerceIn(0.4f, 1.0f)
            prefs[floatingLyricBgAlphaKey] = payload.floatingLyricBgAlpha.coerceIn(0.0f, 0.80f)
            prefs[floatingLyricShowTranslationKey] = payload.floatingLyricShowTranslation
            prefs[floatingLyricLockedKey] = payload.floatingLyricLocked
            prefs[pauseOnOtherMediaAudioKey] = payload.pauseOnOtherMediaAudio
            prefs[autoResumeAfterExternalAudioKey] = payload.autoResumeAfterExternalAudio
        }
        LyricOffsetStore.replaceAll(context, payload.lyricOffsets)
        CustomAudioSourceStore.replaceAll(context, payload.customAudioSources)
        BiliFavoriteStore.replaceAll(context, payload.biliFavorites)
        LocalListeningStatsStore.replaceAll(context, payload.localListeningStats)
        CustomLyricBindingStore.replaceAll(context, payload.customLyricBindings)
        LocalMusicFilterStore.replaceAll(context, payload.localMusicFilter)
        PlaylistLastPlayedStore.replaceAll(context, payload.playlistLastPlayed)
        withContext(Dispatchers.Main) {
            DynamicIslandOverlayController.onSettingsOrPermissionChanged(context)
            FloatingLyricOverlayController.onSettingsOrPermissionChanged(context)
        }

        BackupRestoreSummary(
            dislikedTracksCount = payload.dislikedTracks.size,
            dislikedArtistsCount = payload.dislikedArtists.size,
            lyricOffsetsCount = payload.lyricOffsets.size,
            customSourcesCount = payload.customAudioSources.size
        )
    }
}
