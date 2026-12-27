package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.data.BiliFavoriteStore
import com.rcmiku.music.data.BiliFavoriteTrack
import com.rcmiku.music.extensions.addSong
import com.rcmiku.music.extensions.insertSongsNext
import com.rcmiku.music.extensions.playMediaAt
import com.rcmiku.music.extensions.toBiliMediaItemList
import com.rcmiku.music.extensions.toMediaItem
import com.rcmiku.music.playback.BiliAudioFallbackClient
import com.rcmiku.music.playback.BiliCandidate
import com.rcmiku.music.playback.BiliMediaId
import com.rcmiku.music.playback.BiliVideoPage
import com.rcmiku.music.ui.components.BiliPartPickerBottomSheet
import com.rcmiku.music.ui.components.BiliPartPickerMode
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
import com.rcmiku.music.ui.glass.LocalEffectiveDarkTheme
import com.rcmiku.music.ui.glass.LocalUiStyleMode
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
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
    var loadingPagesBvid by remember { mutableStateOf<String?>(null) }
    var partPickerCandidate by remember { mutableStateOf<BiliCandidate?>(null) }
    var partPickerPages by remember { mutableStateOf<List<BiliVideoPage>>(emptyList()) }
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
    val dampedEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val collapseSearch: () -> Unit = {
        expanded = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    val submitSearch: (String) -> Unit = { rawQuery ->
        searchValue = rawQuery
        expanded = false
        searchViewModel.updateSearchValue(rawQuery)
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    BackHandler(enabled = expanded) {
        collapseSearch()
    }

    Box(
        Modifier
            .fillMaxSize()
            .semantics { isTraversalGroup = true }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Spacer(Modifier.height(8.dp))

            AnimatedContent(
                targetState = multiSelect.isActive && searchType == SearchType.Song && !expanded,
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
                    InPlaceSearchPill(
                        query = searchValue,
                        expanded = expanded,
                        placeholder = if (searchSource == SearchSource.BILIBILI) {
                            "输入关键词或粘贴 BV 号"
                        } else {
                            stringResource(R.string.search)
                        },
                        onQueryChange = {
                            searchValue = it
                            if (it.isNotEmpty()) searchViewModel.fetchSearchKeyword(it)
                        },
                        onFocusActivated = { expanded = true },
                        onSearch = { submitSearch(searchValue) },
                        onClear = { searchValue = "" },
                        onBack = {
                            if (expanded) collapseSearch() else navController.navigateUp()
                        },
                        onOpenRecognize = { navController.navigate(Screen.Recognize.route) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .semantics { traversalIndex = 0f }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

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

            AnimatedVisibility(
                visible = !expanded && searchSource == SearchSource.NETEASE,
                enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
            ) {
                SecondaryTabRow(
                    selectedTabIndex = state,
                    containerColor = Color.Transparent,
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

            AnimatedContent(
                targetState = expanded,
                transitionSpec = {
                    if (targetState) {
                        (fadeIn(tween(240)) +
                            slideInVertically(tween(240, easing = dampedEase)) { it / 16 }) togetherWith
                            fadeOut(tween(150))
                    } else {
                        (fadeIn(tween(220)) +
                            slideInVertically(tween(220, easing = dampedEase)) { -it / 20 }) togetherWith
                            fadeOut(tween(140))
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "searchModeContent"
            ) { isInputMode ->
                if (isInputMode) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            top = 4.dp,
                            bottom = bottomContentPadding
                        )
                    ) {
                        suggestKeywordResponseState?.data?.suggests?.let { list ->
                            items(list) { item ->
                                SuggestItem(
                                    history = false,
                                    query = item.keyword,
                                    onInsert = {
                                        searchValue = item.keyword
                                        focusManager.clearFocus()
                                    },
                                    onClick = { submitSearch(item.keyword) },
                                    onDelete = {}
                                )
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

                        items(searchHistoryState) { query ->
                            SuggestItem(
                                history = true,
                                query = query,
                                onInsert = {
                                    searchValue = query
                                    focusManager.clearFocus()
                                },
                                onClick = { submitSearch(query) },
                                onDelete = {
                                    searchViewModel.deleteSearchQuery(query)
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            )
                        }
                    }
                } else if (searchSource == SearchSource.BILIBILI) {
                    when {
                        biliLoading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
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
                                    .fillMaxSize()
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
                                modifier = Modifier.fillMaxSize(),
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
                                modifier = Modifier.fillMaxSize(),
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
                                    val isActive = BiliMediaId.parseBvid(currentRawMediaId)?.equals(item.bvid, ignoreCase = true) == true
                                    BiliSearchResultRow(
                                        item = item,
                                        isActive = isActive,
                                        isLiked = isLiked,
                                        isLoadingPages = loadingPagesBvid == item.bvid,
                                        onPlay = {
                                            if (loadingPagesBvid != null) return@BiliSearchResultRow
                                            loadingPagesBvid = item.bvid
                                            scope.launch {
                                                val pages = BiliAudioFallbackClient.fetchVideoPages(item.bvid)
                                                    .getOrDefault(emptyList())
                                                loadingPagesBvid = null
                                                if (pages.size > 1) {
                                                    partPickerCandidate = item
                                                    partPickerPages = pages
                                                } else {
                                                    IntelligenceModeState.setActive(false)
                                                    mediaController?.let { controller ->
                                                        controller.setMediaItems(biliResults.toBiliMediaItemList())
                                                        controller.playMediaAt(idx)
                                                    }
                                                }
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
                    modifier = Modifier.fillMaxSize(),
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

    partPickerCandidate?.let { pickedCandidate ->
        val total = partPickerPages.size
        BiliPartPickerBottomSheet(
            candidate = pickedCandidate,
            pages = partPickerPages,
            openBottomSheet = partPickerPages.isNotEmpty(),
            mode = BiliPartPickerMode.SEARCH_PLAY,
            favoriteKeys = biliFavBvids,
            onPlayAll = {
                IntelligenceModeState.setActive(false)
                mediaController?.let { controller ->
                    val items = partPickerPages.map { p ->
                        pickedCandidate.toMediaItem(page = p, totalPages = total)
                    }
                    controller.setMediaItems(items)
                    controller.playMediaAt(0)
                }
            },
            onPickPage = { _, pageIdx ->
                IntelligenceModeState.setActive(false)
                mediaController?.let { controller ->
                    val items = partPickerPages.map { p ->
                        pickedCandidate.toMediaItem(page = p, totalPages = total)
                    }
                    controller.setMediaItems(items)
                    controller.playMediaAt(pageIdx.coerceIn(0, items.lastIndex))
                }
            },
            onToggleFavoritePage = { page ->
                scope.launch {
                    val liked = BiliFavoriteStore.toggle(
                        context = context,
                        track = BiliFavoriteTrack(
                            bvid = pickedCandidate.bvid,
                            title = if (total > 1) "P${page.page} ${page.part} · ${pickedCandidate.title}" else pickedCandidate.title,
                            author = pickedCandidate.author,
                            coverUrl = pickedCandidate.coverUrl,
                            durationSec = page.durationSec,
                            cid = page.cid,
                            pageIndex = page.page,
                            partTitle = page.part,
                            totalPages = total
                        )
                    )
                    Toast.makeText(
                        context,
                        if (liked) "已收藏 P${page.page} 至我喜欢的音乐（B站源）" else "已取消收藏 P${page.page}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = {
                partPickerCandidate = null
                partPickerPages = emptyList()
            }
        )
    }
}


@Composable
private fun InPlaceSearchPill(
    query: String,
    expanded: Boolean,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onFocusActivated: () -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onOpenRecognize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiStyle = LocalUiStyleMode.current
    val isDark = LocalEffectiveDarkTheme.current
    val highlightBorder by animateColorAsState(
        targetValue = when {
            expanded -> MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
            uiStyle == UiStyleMode.LIQUID_GLASS -> if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.75f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "searchPillBorder"
    )
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = if (expanded) "收起搜索" else "返回",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) onFocusActivated()
                        }
                )
            }
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(tween(140)) + scaleIn(tween(140), initialScale = 0.75f),
                exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.75f)
            ) {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "清空关键词",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(onClick = onOpenRecognize) {
                Icon(
                    imageVector = GraphicEq,
                    contentDescription = stringResource(R.string.song_recognize),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    if (uiStyle == UiStyleMode.LIQUID_GLASS) {
        SnowflakeGlassSurface(
            shape = CircleShape,
            opacityOverride = if (expanded) 0.48f else 0.36f,
            borderWidth = 0.dp,
            modifier = modifier.border(
                width = if (expanded) 1.2.dp else 0.9.dp,
                color = highlightBorder,
                shape = CircleShape
            )
        ) {
            content()
        }
    } else {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(if (expanded) 1.2.dp else 0.8.dp, highlightBorder),
            modifier = modifier
        ) {
            content()
        }
    }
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
    isLoadingPages: Boolean = false,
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
            if (isLoadingPages) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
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
