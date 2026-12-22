package com.rcmiku.music.ui.screen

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.extensions.addSong
import com.rcmiku.music.extensions.insertSongsNext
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
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.History
import com.rcmiku.music.ui.icons.Remove
import com.rcmiku.music.ui.icons.Search
import com.rcmiku.music.ui.navigation.AlbumNav
import com.rcmiku.music.ui.navigation.ArtistNav
import com.rcmiku.music.ui.navigation.PlaylistNav
import com.rcmiku.music.ui.navigation.RadioNav
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.viewModel.SearchViewModel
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
    val searchType by searchViewModel.searchType.collectAsState()
    val searchResults by searchViewModel.searchResults.collectAsState()
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId?.toLongOrNull()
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

                AnimatedContent(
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
                            searchViewModel.updateSearchValue(it)
                            focusManager.moveFocus(FocusDirection.Right)
                            keyboardController?.hide()
                        }, onDelete = {
                            searchViewModel.deleteSearchQuery(it)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        })
                    }
                }
            }
        }
        SongMultiSelectActionBar(
            visible = multiSelect.isActive && searchType == SearchType.Song && !expanded,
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
