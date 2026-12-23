package com.rcmiku.music.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

val ncmCookieKey = stringPreferencesKey("ncmCookie")
val use40DpIconKey = booleanPreferencesKey("use40DpIcon")
val currentPlayMediaIdKey = longPreferencesKey("currentPlayMediaId")
val autoSkipNextOnErrorKey = booleanPreferencesKey("autoSkipNextOnError")
val alwaysSkipPreviousKey = booleanPreferencesKey("always_skip_previous")
val biliAudioFallbackKey = booleanPreferencesKey("bili_audio_fallback_enabled")
val customAudioSourcesJsonKey = stringPreferencesKey("custom_audio_sources_json")
val audioQualityKey = stringPreferencesKey("audioQuality")
val dynamicThemeColorKey = booleanPreferencesKey("dynamicThemeColor")
val themeSeedColorKey = stringPreferencesKey("themeSeedColor")
val userIdKye = longPreferencesKey("userId")
val unblockBaseUrlKey = stringPreferencesKey("unblockBaseUrl")
val githubMirrorPrefixKey = stringPreferencesKey("github_mirror_prefix")
val autoCheckUpdateKey = booleanPreferencesKey("auto_check_update")
val lastUpdateCheckMsKey = longPreferencesKey("last_update_check_ms")
val ignoredUpdateTagKey = stringPreferencesKey("ignored_update_tag")
val audioCacheMaxSizeKey = longPreferencesKey("audioCacheMaxSize")
val dislikedTracksKey = stringPreferencesKey("dislikedTracksJson")
val dislikedArtistsKey = stringPreferencesKey("dislikedArtistsJson")
val showLyricTranslationKey = booleanPreferencesKey("showLyricTranslation")
val showLyricRomajiKey = booleanPreferencesKey("showLyricRomaji")
val lyricFontScaleKey = floatPreferencesKey("lyric_font_scale")
val lyricOffsetsJsonKey = stringPreferencesKey("lyric_offsets_json")
val localMinDurationMsKey = longPreferencesKey("localMinDurationMs")
val recognizeHistoryKey = stringPreferencesKey("recognizeHistoryJson")
val systemLyricPushKey = booleanPreferencesKey("system_lyric_push_enabled")
val floatingLyricEnabledKey = booleanPreferencesKey("floating_lyric_enabled")
val floatingLyricFontSizeSpKey = floatPreferencesKey("floating_lyric_font_size_sp")
val floatingLyricAlphaKey = floatPreferencesKey("floating_lyric_alpha")
val floatingLyricShowTranslationKey = booleanPreferencesKey("floating_lyric_show_translation")
val floatingLyricLockedKey = booleanPreferencesKey("floating_lyric_locked")
val floatingLyricYOffsetPxKey = androidx.datastore.preferences.core.intPreferencesKey("floating_lyric_y_offset_px")
