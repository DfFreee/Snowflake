package com.rcmiku.music.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

val ncmCookieKey = stringPreferencesKey("ncmCookie")
val use40DpIconKey = booleanPreferencesKey("use40DpIcon")
val currentPlayMediaIdKey = longPreferencesKey("currentPlayMediaId")
val autoSkipNextOnErrorKey = booleanPreferencesKey("autoSkipNextOnError")
val alwaysSkipPreviousKey = booleanPreferencesKey("always_skip_previous")
val audioQualityKey = stringPreferencesKey("audioQuality")
val dynamicThemeColorKey = booleanPreferencesKey("dynamicThemeColor")
val themeSeedColorKey = stringPreferencesKey("themeSeedColor")
val userIdKye = longPreferencesKey("userId")
val unblockBaseUrlKey = stringPreferencesKey("unblockBaseUrl")
val audioCacheMaxSizeKey = longPreferencesKey("audioCacheMaxSize")
val dislikedTracksKey = stringPreferencesKey("dislikedTracksJson")
val dislikedArtistsKey = stringPreferencesKey("dislikedArtistsJson")
val showLyricTranslationKey = booleanPreferencesKey("showLyricTranslation")
val showLyricRomajiKey = booleanPreferencesKey("showLyricRomaji")
val localMinDurationMsKey = longPreferencesKey("localMinDurationMs")
val recognizeHistoryKey = stringPreferencesKey("recognizeHistoryJson")
