package com.rcmiku.music.constants

import android.os.Bundle
import androidx.media3.session.SessionCommand

object MediaSessionConstants {
    const val ACTION_TOGGLE_LIKE = "TOGGLE_LIKE"
    const val ACTION_TOGGLE_SHUFFLE = "TOGGLE_SHUFFLE"
    const val ACTION_DISLIKE_TRACK = "com.snowflake.music.action.DISLIKE_TRACK"
    const val ACTION_APPLY_AUDIO_SOURCE = "com.snowflake.music.action.APPLY_AUDIO_SOURCE"
    const val ACTION_UPDATE_LOCAL_COVER = "com.snowflake.music.action.UPDATE_LOCAL_COVER"
    const val EXTRA_SONG_ID = "song_id"
    const val EXTRA_LOCAL_MEDIA_ID = "local_media_id"
    const val EXTRA_ARTWORK_URI = "artwork_uri"
    const val EXTRA_BILI_BVID = "bili_bvid"
    const val EXTRA_BILI_TITLE = "bili_title"
    const val EXTRA_BILI_AUTHOR = "bili_author"
    const val EXTRA_BILI_COVER = "bili_cover"
    const val EXTRA_BILI_DURATION_SEC = "bili_duration_sec"
    const val EXTRA_BILI_CID = "bili_cid"
    const val EXTRA_BILI_PAGE_INDEX = "bili_page_index"
    const val EXTRA_BILI_PART_TITLE = "bili_part_title"
    const val EXTRA_BILI_TOTAL_PAGES = "bili_total_pages"
    const val EXTRA_IS_BILI = "is_bili"
    const val EXTRA_SOURCE_ID = "source_id"
    const val EXTRA_SOURCE_NAME = "source_name"
    const val EXTRA_DURATION_MS = "duration_ms"
    const val EXTRA_IS_LOCAL = "is_local"
    const val EXTRA_LOCAL_URI = "local_uri"
    const val EXTRA_LOCAL_PATH = "local_path"
    const val EXTRA_LOCAL_FORMAT = "local_format"
    const val SOURCE_LIST = "list"
    const val SOURCE_INTELLIGENCE = "intelligence"
    const val SOURCE_LOCAL = "local"
    const val SOURCE_CLOUD = "cloud"
    const val SOURCE_RADIO = "radio"
    const val SOURCE_BILIBILI = "bilibili"
    val CommandToggleLike = SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)
    val CommandToggleShuffle = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
    val CommandDislikeTrack = SessionCommand(ACTION_DISLIKE_TRACK, Bundle.EMPTY)
    val CommandApplyAudioSource = SessionCommand(ACTION_APPLY_AUDIO_SOURCE, Bundle.EMPTY)
    val CommandUpdateLocalCover = SessionCommand(ACTION_UPDATE_LOCAL_COVER, Bundle.EMPTY)
}
