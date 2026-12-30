package com.rcmiku.music.extensions

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.constants.currentPlayMediaIdKey
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.utils.SongListUtil
import com.rcmiku.music.utils.dataStore
import com.rcmiku.music.utils.get
import com.rcmiku.ncmapi.model.CloudSong
import com.rcmiku.ncmapi.model.Radio
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.flow.MutableStateFlow

internal val Player.currentMediaItems: List<MediaItem>
    get() = List(mediaItemCount, ::getMediaItemAt)

internal val cacheSongs: MutableStateFlow<List<Song>?> = MutableStateFlow(null)
private var cacheSourceId: Long = 0L
private var cacheSourceName: String = MediaSessionConstants.SOURCE_LIST

fun Player.init(context: Context) {
    val currentPlayMediaId = context.dataStore[currentPlayMediaIdKey]
    SongListUtil.loadSongList()?.toMediaItemList()?.let { playlist ->
        if (currentMediaItems.isEmpty()) {
            setMediaItems(playlist)
            val index =
                currentMediaItems.indexOfFirst { it.mediaId == currentPlayMediaId.toString() }
            if (index != -1) {
                seekToDefaultPosition(index)
            }
            prepare()
        }
    }
}

fun Player.setPlaylist(
    songs: List<Song>,
    sourceId: Long = 0L,
    sourceName: String = MediaSessionConstants.SOURCE_LIST
) {
    val isIntelligence = sourceName == MediaSessionConstants.SOURCE_INTELLIGENCE
    if (isIntelligence || cacheSongs.value != songs || cacheSourceId != sourceId || cacheSourceName != sourceName) {
        cacheSongs.value = songs
        cacheSourceId = sourceId
        cacheSourceName = sourceName
        if (isIntelligence) {
            IntelligenceModeState.enterSession(sourceId)
        } else {
            IntelligenceModeState.exitSession()
        }
        setMediaItems(songs.toMediaItemList(sourceId = sourceId, sourceName = sourceName))
        SongListUtil.saveSongList(songs)
    }
}

fun Player.setIntelligencePlaylist(
    songs: List<Song>,
    sourceId: Long,
    seedPoolTracks: List<Song> = emptyList()
) {
    IntelligenceModeState.enterSession(sourceId, seedPoolTracks)
    setPlaylist(
        songs = songs,
        sourceId = sourceId,
        sourceName = MediaSessionConstants.SOURCE_INTELLIGENCE
    )
}

fun Player.setLocalPlaylist(tracks: List<LocalAudioTrack>) {
    cacheSongs.value = null
    cacheSourceId = 0L
    cacheSourceName = MediaSessionConstants.SOURCE_LOCAL
    IntelligenceModeState.setActive(false)
    setMediaItems(tracks.toLocalMediaItemList())
}

fun Player.setCloudSongPlaylist(uid: Long, cloudSongs: List<CloudSong>) {
    cacheSongs.value = null
    cacheSourceId = 0L
    cacheSourceName = MediaSessionConstants.SOURCE_CLOUD
    IntelligenceModeState.setActive(false)
    setMediaItems(cloudSongs.toCloudSongMediaItemList(uid = uid))
}

fun Player.setRadioPlaylist(radio: List<Radio>) {
    cacheSongs.value = null
    cacheSourceId = 0L
    cacheSourceName = MediaSessionConstants.SOURCE_RADIO
    IntelligenceModeState.setActive(false)
    setMediaItems(radio.toRadioMediaItemList())
}

fun Player.addSong(song: Song) {
    if (nextMediaItemIndex != C.INDEX_UNSET) {
        val songIndex = currentMediaItems.indexOfFirst { it.mediaId == song.id.toString() }
        if (songIndex != -1) {
            playMediaAt(songIndex)
        } else {
            addMediaItem(nextMediaItemIndex, song.toMediaItem())
            playMediaAt(nextMediaItemIndex)
            SongListUtil.saveSong(song, nextMediaItemIndex)
        }
    } else {
        setMediaItem(song.toMediaItem())
        playMediaAt()
        SongListUtil.saveSong(song)
    }
}

fun Player.addToPlaylist(song: Song) {
    if (currentMediaItems.isNotEmpty()) {
        val songIndex = currentMediaItems.indexOfFirst { it.mediaId == song.id.toString() }
        if (songIndex == -1) {
            addMediaItem(song.toMediaItem())
            SongListUtil.saveSong(song)
        }
    } else {
        setMediaItem(song.toMediaItem())
        SongListUtil.saveSong(song)
    }
}

fun Player.addLocalToPlaylist(track: LocalAudioTrack) {
    val id = LocalMediaId.fromMediaStoreId(track.mediaStoreId)
    if (currentMediaItems.isNotEmpty()) {
        val existingIndex = currentMediaItems.indexOfFirst { it.mediaId == id }
        if (existingIndex == -1) {
            addMediaItem(track.toMediaItem())
        }
    } else {
        IntelligenceModeState.setActive(false)
        setMediaItem(track.toMediaItem())
    }
}

fun Player.insertLocalToPlaylist(track: LocalAudioTrack) {
    val id = LocalMediaId.fromMediaStoreId(track.mediaStoreId)
    if (nextMediaItemIndex != C.INDEX_UNSET) {
        val existingIndex = currentMediaItems.indexOfFirst { it.mediaId == id }
        if (existingIndex != -1) {
            moveMediaItem(existingIndex, nextMediaItemIndex)
        } else {
            addMediaItem(nextMediaItemIndex, track.toMediaItem())
        }
    } else {
        IntelligenceModeState.setActive(false)
        setMediaItem(track.toMediaItem())
    }
}

fun Player.insertToPlaylist(song: Song) {
    if (nextMediaItemIndex != C.INDEX_UNSET) {
        val songIndex = currentMediaItems.indexOfFirst { it.mediaId == song.id.toString() }
        if (songIndex != -1) {
            moveMediaItem(songIndex, nextMediaItemIndex)
        } else {
            addMediaItem(nextMediaItemIndex, song.toMediaItem())
            SongListUtil.saveSong(song, nextMediaItemIndex)
        }
    } else {
        setMediaItem(song.toMediaItem())
        SongListUtil.saveSong(song)
    }
}

fun Player.insertSongsNext(songs: List<Song>) {
    if (songs.isEmpty()) return
    if (currentMediaItems.isEmpty()) {
        setPlaylist(songs)
        return
    }
    var insertPos = if (currentMediaItemIndex != C.INDEX_UNSET) {
        (currentMediaItemIndex + 1).coerceAtMost(mediaItemCount)
    } else {
        mediaItemCount
    }
    songs.forEach { song ->
        val existingIdx = currentMediaItems.indexOfFirst { it.mediaId == song.id.toString() }
        if (existingIdx != -1) {
            val target = if (existingIdx < insertPos) insertPos - 1 else insertPos
            if (existingIdx != target) {
                moveMediaItem(existingIdx, target)
            }
            if (existingIdx >= insertPos) insertPos++
        } else {
            addMediaItem(insertPos, song.toMediaItem())
            SongListUtil.saveSong(song, insertPos)
            insertPos++
        }
    }
}

fun Player.insertLocalTracksNext(tracks: List<LocalAudioTrack>) {
    if (tracks.isEmpty()) return
    if (currentMediaItems.isEmpty()) {
        setLocalPlaylist(tracks)
        return
    }
    var insertPos = if (currentMediaItemIndex != C.INDEX_UNSET) {
        (currentMediaItemIndex + 1).coerceAtMost(mediaItemCount)
    } else {
        mediaItemCount
    }
    tracks.forEach { track ->
        val id = LocalMediaId.fromMediaStoreId(track.mediaStoreId)
        val existingIdx = currentMediaItems.indexOfFirst { it.mediaId == id }
        if (existingIdx != -1) {
            val target = if (existingIdx < insertPos) insertPos - 1 else insertPos
            if (existingIdx != target) {
                moveMediaItem(existingIdx, target)
            }
            if (existingIdx >= insertPos) insertPos++
        } else {
            addMediaItem(insertPos, track.toMediaItem())
            insertPos++
        }
    }
}

fun Player.removeSong(mediaId: String) {
    if (currentMediaItems.isNotEmpty()) {
        val songIndex = currentMediaItems.indexOfFirst { it.mediaId == mediaId }
        if (songIndex != -1) {
            removeMediaItem(songIndex)
            LocalMediaId.parseOnlineSongId(mediaId)?.let {
                SongListUtil.removeSong(it)
            }
        }
    }
}

fun Player.removeSongAndAdvance(mediaId: String) {
    val items = currentMediaItems
    val index = items.indexOfFirst { it.mediaId == mediaId }
    if (index == -1) return
    val wasCurrent = index == currentMediaItemIndex
    val shouldContinue = isPlaying || playWhenReady
    if (items.size <= 1) {
        removeMediaItem(index)
        LocalMediaId.parseOnlineSongId(mediaId)?.let { SongListUtil.removeSong(it) }
        return
    }
    if (wasCurrent) {
        removeMediaItem(index)
        val nextIndex = index.coerceAtMost(mediaItemCount - 1)
        seekToDefaultPosition(nextIndex)
        prepare()
        if (shouldContinue) {
            play()
        }
    } else {
        removeMediaItem(index)
    }
    LocalMediaId.parseOnlineSongId(mediaId)?.let { SongListUtil.removeSong(it) }
}

fun Player.playMediaAt(index: Int? = null) {
    if (index != -1) {
        index?.let { seekToDefaultPosition(it) }
    }
    prepare()
    play()
}

fun Player.playMediaAtId(id: Long? = null) {
    val index = currentMediaItems.indexOfFirst { it.mediaId == id.toString() }
    if (index != -1) {
        seekToDefaultPosition(index)
    }
    prepare()
    play()
}

fun Player.playMediaAtMediaId(mediaId: String) {
    val index = currentMediaItems.indexOfFirst { it.mediaId == mediaId }
    if (index != -1) {
        seekToDefaultPosition(index)
    }
    prepare()
    play()
}
