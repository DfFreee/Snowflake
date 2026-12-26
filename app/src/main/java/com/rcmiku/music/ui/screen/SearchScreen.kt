package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.extensions.addSong
import com.rcmiku.music.extensions.insertSongsNext
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.toBiliMediaItemList
import com.rcmiku.music.playback.BiliCandidate
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.music.playback.IntelligenceModeState
import com.rcmiku.music.ui.components.AlbumListItem
import com.rcmiku.music.ui.components.ArtistListItem
import com.rcmiku.music.ui.components.MultiSelectCheckbox
import com.rcmiku.music.ui.components.PlaylistListItem
import com.rcmiku.music.ui.components.SongListBottomSheet
import com.rcmiku.music.ui.components.SongListItem
import com.rcmiku.music.ui.components.SongMenuBottomSheet
import com.rcmiku.music.ui.components.SongMultiSelectActionBar
import com.rcmiku.music.ui.components.SongMultiSelectTopBar
import com.rcmiku.music.ui.components.VoiceListItem
import com.rcmiku.music.ui.components.rememberSongMultiSelectState
import com.rcmiku.music.ui.icons.ArrowInsert
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.History
import com.rcmiku.music.ui.icons.Remove
import com.rcmiku.music.ui.icons.Search
import com.rcmiku.music.ui.navigation.AlbumNav
import com.rcmiku.music.ui.navigation.ArtistNav
import com.rcmiku.music.ui.navigation.PlaylistNav
import com.rcmiku.music.ui.navigation.RadioNav
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.viewModel.SearchSource
import com.rcmiku.music.viewModel.SearchViewModel
import kotlinx.coroutines.launch
import com.rcmiku.ncmapi.api.search.SearchType
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.model.toAlbumList
import com.rcmiku.ncmapi.model.toPlaylist
import com.rcmiku.ncmapi.model.toSearchArtist
import com.rcmiku.ncmapi.model.toSearchUser

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    navController: NavHostController,
    searchViewModel: SearchViewModel = hiltViewModel()
) {

    var searchValue by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val searchSource by searchViewModel.searchSource.collectAsState()
    val searchType by searchViewModel.searchType.collectAsState()
    val searchResults by searchViewModel.searchResults.collectAsState()
    val biliResults by searchViewModel.biliResults.collectAsState()
    val biliLoading by searchViewModel.biliLoading.collectAsState()
    val biliLoadingMore by searchViewModel.biliLoadingMore.collectAsState()
    val biliHasMore by searchViewModel.biliHasMore.collectAsState()
    val biliError by searchViewModel.biliError.collectAsState()
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId?.toLongOrNull()
    val currentRawMediaId = playerState?.currentMediaItem?.mediaId
    val searchHistoryState by searchViewModel.searchHistory.collectAsState(initial = emptyList())
    val suggestKeywordResponseState by searchViewModel.suggestKeywordResponse.collectAsState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptics = LocalHapticFeedback.current
    var state by rememberSaveable { mutableIntStateOf(0) }
    val tab = listOf(
        SearchType.Song to stringResource(R.string.song),
        SearchType.Playlist to stringResource(R.string.playlists),
        SearchType.VoiceList to stringResource(R.string.voice_list),
        SearchType.Artist to stringResource(R.string.artist),
        SearchType.Album to stringResource(R.string.album)
    )
    var openBottomSheet by rememberSaveable { mutableStateOf(false) }
    var selectSong by remember { mutableStateOf<Song?>(null) }
    var openBatchAddSheet by remember { mutableStateOf(false) }
    val multiSelect = rememberSongMultiSelectState<Long>()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val biliFavBvids by remember { BiliFavoriteStore.observeBvids(context) }
        .collectAsState(initial = emptySet())
    val songResults = remember(searchResults) { searchResults.mapNotNull { it.song } }
    val selectedSongs = remember(songResults, multiSelect.selectedKeys) {
        songResults.filter { it.id in multiSelect.selectedKeys }
    }

    val bottomContentPadding = com.rcmiku.music.ui.navigation.LocalBottomContentPadding.current

    val searchInputField: @Composable () -> Unit = {
        SearchBarDefaults.InputField(
            query = searchValue,
            onQueryChange = {
                searchValue = it
                if (it.isNotEmpty())
                    searchViewModel.fetchSearchKeyword(it)
            },
            onSearch = {
                expanded = false
                searchViewModel.updateSearchValue(it)
                focusManager.clearFocus()
                keyboardController?.hide()
            },
            expanded = expanded,
            onExpandedChange = { expanded = it },
            placeholder = { Text(stringResource(R.string.search)) },
            leadingIcon = {
                IconButton(onClick = {
                    if (!expanded)
                        navController.navigateUp()
                    else
                        expanded = false
                }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = null
                    )
                }
            },
            trailingIcon = {
                IconButton(onClick = { navController.navigate(Screen.Recognize.route) }) {
                    Icon(
                        imageVector = GraphicEq,
                        contentDescription = stringResource(R.string.song_recognize)
                    )
                }
            }
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .semantics { isTraversalGroup = true }
    ) {
        if (!expanded) {
            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = multiSelect.isActive && searchType == SearchType.Song,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "searchTopBar"
                ) { selecting ->
                    if (selecting) {
                        SongMultiSelectTopBar(
                            selectedCount = multiSelect.selectedKeys.size,
                            allSelected = songResults.isNotEmpty() && multiSelect.selectedKeys.size == songResults.size,
                            onClose = { multiSelect.exit() },
                            onToggleSelectAll = { multiSelect.toggleSelectAll(songResults.map { it.id }) }
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            SearchBar(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .semantics { traversalIndex = 0f },
                                inputField = searchInputField,
                                expanded = false,
                                onExpandedChange = { expanded = it },
                                content = {}
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                SearchSourceSelectorRow(
                    selected = searchSource,
                    onSelect = { source ->
                        if (source == SearchSource.BILIBILI && multiSelect.isActive) {
                            multiSelect.exit()
                        }
                        searchViewModel.updateSearchSource(source)
                    },
                    modifier = Modifier.padding(horizontal = 14.dp)
                )

                if (searchSource == SearchSource.NETEASE) {
                    SecondaryTabRow(
                        selectedTabIndex = state,
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        indicator = {
                            FancyIndicator(
                                MaterialTheme.colorScheme.primary,
                                Modifier.tabIndicatorOffset(state)
                            )
                        }
                    ) {
                        tab.forEachIndexed { index, item ->
                            Tab(
                                modifier = Modifier.clip(MaterialTheme.shapes.small),
                                selected = state == index,
                                onClick = {
                                    state = index
                                    if (item.first != SearchType.Song && multiSelect.isActive) {
                                        multiSelect.exit()
                                    }
                                    searchViewModel.updateSearchType(item.first)
                                },
                                text = { Text(item.second) }
                            )
                        }
                    }
                }

                if (searchSource == SearchSource.BILIBILI) {
                    when {
                        biliLoading -> {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(30.dp))
                                    Text(
                                        text = "正在搜索 B 站音频...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        biliError != null -> {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = biliError.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    SnowflakeSecondaryButton(onClick = { searchViewModel.retryBiliSearch() }) {
                                        Text("重试搜索")
                                    }
                                }
                            }
                        }

                        biliResults.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (searchValue.isBlank()) "输入关键词搜索 B 站音频" else "未找到相关 B 站结果",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = 6.dp,
                                    bottom = bottomContentPadding
                                ),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(biliResults, key = { _, it -> "bili_res_${it.bvid}" }) { idx, item ->
                                    val isLiked = item.bvid.lowercase() in biliFavBvids
                                    val isActive = currentRawMediaId == BiliMediaId.fromBvid(item.bvid)
                                    BiliSearchResultRow(
                                        item = item,
                                        isActive = isActive,
                                        isLiked = isLiked,
                                        onPlay = {
                                            IntelligenceModeState.setActive(false)
                                            mediaController?.let { controller ->
                                                controller.setMediaItems(biliResults.toBiliMediaItemList())
                                                controller.playMediaAt(idx)
                                            }
                                        },
                                        onToggleLike = {
                                            scope.launch {
                                                val liked = BiliFavoriteStore.toggle(
                                                    context = context,
                                                    track = BiliFavoriteTrack(
                                                        bvid = item.bvid,
                                                        title = item.title,
                                                        author = item.author,
                                                        coverUrl = item.coverUrl,
                                                        durationSec = item.durationSec
                                                    )
                                                )
                                                Toast.makeText(
                                                    context,
                                                    if (liked) "已收藏至我喜欢的音乐（B站源）" else "已取消收藏",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }
                                item(key = "pagination_footer") {
                                    when {
                                        biliLoadingMore -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                                Text(
                                                    text = "正在加载更多结果...",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        biliHasMore -> {
                                            SnowflakeSecondaryButton(
                                                onClick = { searchViewModel.loadMoreBiliResults() },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp)
                                            ) {
                                                Text("加载更多结果", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        else -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "已显示全部结果",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else AnimatedContent(
                    targetState = searchType,
                    transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(130)) },
                    modifier = Modifier.weight(1f),
                    label = "searchTabResults"
                ) { activeType ->
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { traversalIndex = 1f },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            bottom = bottomContentPadding + if (multiSelect.isActive && activeType == SearchType.Song) 84.dp else 0.dp
                        )
                    ) {
                        when (activeType) {
                    SearchType.Album -> {
                        items(searchResults.size) { index ->
                            searchResults.getOrNull(index)?.let { resource ->
                                resource.toAlbumList()?.let {
                                    AlbumListItem(album = it, modifier = Modifier.clickable {
                                        navController.navigate(AlbumNav(albumId = it.id))
                                    })
                                }
                            }
                        }
                    }

                    SearchType.Artist -> {
                        items(searchResults.size) { index ->
                            searchResults.getOrNull(index)?.let { resource ->
                                resource.toSearchArtist()?.let {
                                    ArtistListItem(artist = it, modifier = Modifier.clickable {
                                        navController.navigate(ArtistNav(artistId = it.id))
                                    })
                                }
                            }
                        }
                    }

                    SearchType.Playlist -> {
                        items(searchResults.size) { index ->
                            searchResults.getOrNull(index)?.let { resource ->
                                resource.toPlaylist()?.let {
                                    PlaylistListItem(playlist = it, Modifier.clickable {
                                        navController.navigate(
                                            PlaylistNav(
                                                playlistId = it.id,
                                                limit = it.trackCount
                                            )
                                        )
                                    })
                                }
                            }
                        }
                    }

                    SearchType.Song -> {
                        items(searchResults.size) { index ->
                            searchResults.getOrNull(index)?.let { resource ->
                                resource.song?.let { song ->
                                    val isChecked = song.id in multiSelect.selectedKeys
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (isChecked) {
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                                } else {
                                                    androidx.compose.ui.graphics.Color.Transparent
                                                }
                                            )
                                            .combinedClickable(
                                                onClick = {
                                                    if (multiSelect.isActive) {
                                                        multiSelect.toggle(song.id)
                                                    } else {
                                                        mediaController?.addSong(song)
                                                    }
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    if (!multiSelect.isActive) {
                                                        multiSelect.enter(song.id)
                                                    } else {
                                                        multiSelect.toggle(song.id)
                                                    }
                                                }
                                            )
                                            .padding(start = if (multiSelect.isActive) 8.dp else 0.dp)
                                    ) {
                                        MultiSelectCheckbox(
                                            visible = multiSelect.isActive,
                                            checked = isChecked,
                                            onToggle = { multiSelect.toggle(song.id) }
                                        )
                                        Box(modifier = Modifier.weight(1f)) {
                                            SongListItem(
                                                isPlaying = isPlaying,
                                                isActive = currentMediaId == song.id,
                                                song = song,
                                                songIndex = index + 1,
                                                trailingContent = {
                                                    if (!multiSelect.isActive) {
                                                        IconButton(onClick = {
                                                            selectSong = song
                                                            openBottomSheet = true
                                                        }) {
                                                            Icon(
                                                                imageVector = Icons.Default.MoreVert,
                                                                contentDescription = stringResource(R.string.more)
                                                            )
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SearchType.VoiceList -> {
                        items(searchResults.size) { index ->
                            searchResults.getOrNull(index)?.let { resource ->
                                resource.baseInfo?.let { voice ->
                                    VoiceListItem(voice = voice, modifier = Modifier.clickable {
                                        navController.navigate(
                                            RadioNav(radioId = voice.id)
                                        )
                                    })
                                }
                            }
                        }
                    }

                    SearchType.User -> {
                        items(searchResults.size) { index ->
                            searchResults.getOrNull(index)?.let { resource ->
                                resource.toSearchUser()?.let { user ->
                                    ArtistListItem(
                                        artist = com.rcmiku.ncmapi.model.SearchArtist(
                                            id = user.id,
                                            name = user.nickname,
                                            picUrl = user.avatarUrl,
                                            briefDesc = user.signature
                                        ),
                                        modifier = Modifier.clickable {
                                            navController.navigate(ArtistNav(artistId = user.id))
                                        }
                                    )
                                }
                            }
                        }
                    }

                    SearchType.Radio -> {
                        items(searchResults.size) { index ->
                            searchResults.getOrNull(index)?.let { resource ->
                                resource.baseInfo?.let { voice ->
                                    VoiceListItem(voice = voice, modifier = Modifier.clickable {
                                        navController.navigate(RadioNav(radioId = voice.id))
                                    })
                                }
                            }
                        }
                    }
                        }

                        item {
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        if (expanded) {
            SearchBar(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .semantics { traversalIndex = 0f },
                inputField = searchInputField,
                expanded = true,
                onExpandedChange = { expanded = it }
            ) {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = bottomContentPadding)
                ) {
                    item(key = "expanded_source_row") {
                        SearchSourceSelectorRow(
                            selected = searchSource,
                            onSelect = { source ->
                                searchViewModel.updateSearchSource(source)
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }

                    suggestKeywordResponseState?.data?.suggests?.let {
                        items(it) { item ->
                            SuggestItem(history = false, query = item.keyword, onInsert = {
                                searchValue = item.keyword
                                focusManager.clearFocus()
                            }, onClick = {
                                searchValue = item.keyword
                                expanded = false
                                searchViewModel.updateSearchValue(item.keyword)
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }, onDelete = {})
                        }
                    }

                    if (searchHistoryState.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "搜索记录",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                TextButton(
                                    onClick = {
                                        searchViewModel.clearSearchHistory()
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                ) {
                                    Icon(
                                        imageVector = Remove,
                                        contentDescription = null
                                    )
                                    Text(text = "清空")
                                }
                            }
                        }
                    }

                    items(searchHistoryState) {
                        SuggestItem(history = true, query = it, onInsert = {
                            searchValue = it
                            focusManager.clearFocus()
                        }, onClick = {
                            searchValue = it
                            expanded = false
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            searchViewModel.updateSearchValue(it)
                        }, onDelete = {
                            searchViewModel.deleteSearchQuery(it)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        })
                    }
                }
            }
        }
        SongMultiSelectActionBar(
            visible = multiSelect.isActive && searchSource == SearchSource.NETEASE && searchType == SearchType.Song && !expanded,
            selectedCount = selectedSongs.size,
            bottomPadding = bottomContentPadding,
            showAddToPlaylist = true,
            showRemoveFromPlaylist = false,
            onAddToPlaylist = { openBatchAddSheet = true },
            onPlayNext = {
                mediaController?.insertSongsNext(selectedSongs)
                Toast.makeText(context, "已添加 ${selectedSongs.size} 首到下一首播放", Toast.LENGTH_SHORT).show()
                multiSelect.exit()
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    SongMenuBottomSheet(
        navController = navController,
        song = selectSong,
        onDismiss = { openBottomSheet = false },
        openBottomSheet = openBottomSheet
    )

    SongListBottomSheet(
        songs = selectedSongs,
        openBottomSheet = openBatchAddSheet,
        onDismiss = { openBatchAddSheet = false },
        onCompleted = { multiSelect.exit() }
    )
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SuggestItem(
    history: Boolean,
    modifier: Modifier = Modifier,
    query: String,
    onClick: () -> Unit,
    onDelete: () -> Unit = {},
    onInsert: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .combinedClickable(onClick = {
                onClick()
            }, onLongClick = {
                onDelete()
            })
    ) {
        Icon(
            imageVector = if (history) History else Search,
            contentDescription = null,
            modifier = Modifier
                .fillMaxHeight()
                .padding(12.dp)
        )
        Text(
            text = query,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        IconButton(
            onClick = onInsert,
        ) {
            Icon(
                imageVector = ArrowInsert,
                contentDescription = null
            )
        }
    }
}

@Composable
private fun SearchSourceSelectorRow(
    selected: SearchSource,
    onSelect: (SearchSource) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = selected == SearchSource.NETEASE,
            onClick = { onSelect(SearchSource.NETEASE) },
            label = { Text("网易云") }
        )
        FilterChip(
            selected = selected == SearchSource.BILIBILI,
            onClick = { onSelect(SearchSource.BILIBILI) },
            label = { Text("B站") }
        )
    }
}

@Composable
private fun BiliSearchResultRow(
    item: BiliCandidate,
    isActive: Boolean,
    isLiked: Boolean,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AsyncImage(
                model = item.coverUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp, 46.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "B站",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = "${item.author} · ${formatBiliDuration(item.durationSec)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onToggleLike) {
                Icon(
                    imageVector = if (isLiked) FavoriteFill else Favorite,
                    contentDescription = if (isLiked) "取消收藏" else "收藏到我喜欢的音乐",
                    tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatBiliDuration(seconds: Int): String {
    if (seconds <= 0) return "--:--"
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}
