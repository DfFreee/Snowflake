package com.rcmiku.music.ui.screen

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.extensions.addLocalToPlaylist
import com.rcmiku.music.extensions.insertLocalToPlaylist
import com.rcmiku.music.extensions.insertLocalTracksNext
import com.rcmiku.music.extensions.playMediaAtMediaId
import com.rcmiku.music.extensions.setLocalPlaylist
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.music.ui.components.MultiSelectCheckbox
import com.rcmiku.music.ui.components.PlayingIndicatorBox
import com.rcmiku.music.ui.components.SongMultiSelectActionBar
import com.rcmiku.music.ui.components.SongMultiSelectTopBar
import com.rcmiku.music.ui.components.rememberCrossfadeImageRequest
import com.rcmiku.music.ui.components.rememberSongMultiSelectState
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.utils.TrackFilterAndSort
import com.rcmiku.music.utils.TrackSortMode
import com.rcmiku.music.utils.makeTimeString
import com.rcmiku.music.viewModel.LocalMusicViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LocalMusicScreen(
    navController: NavHostController,
    viewModel: LocalMusicViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId

    val tracks by viewModel.tracks.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val minDurationMs by viewModel.minDurationMs.collectAsState()

    val requiredPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, requiredPermission) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            viewModel.scan()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && tracks.isEmpty()) {
            viewModel.scan()
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSearch by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(TrackSortMode.DEFAULT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedGroupKey by remember { mutableStateOf<String?>(null) }
    val multiSelect = rememberSongMultiSelectState<String>()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current

    val filteredTracks = remember(tracks, query, sortMode) {
        TrackFilterAndSort.filterAndSortLocalTracks(tracks, query, sortMode)
    }

    val tabTitles = listOf(
        stringResource(R.string.all_songs),
        stringResource(R.string.artist),
        stringResource(R.string.album),
        stringResource(R.string.folders)
    )
    val bottomContentPadding = com.rcmiku.music.ui.navigation.LocalBottomContentPadding.current
    val currentDisplayTracks = remember(filteredTracks, selectedTab, selectedGroupKey) {
        when {
            selectedTab == 0 -> filteredTracks
            selectedGroupKey != null && selectedTab == 1 -> filteredTracks.filter { it.artist == selectedGroupKey }
            selectedGroupKey != null && selectedTab == 2 -> filteredTracks.filter { it.album == selectedGroupKey }
            selectedGroupKey != null -> filteredTracks.filter { it.folderName == selectedGroupKey }
            else -> emptyList()
        }
    }
    val selectedLocalTracks = remember(currentDisplayTracks, multiSelect.selectedKeys) {
        currentDisplayTracks.filter { it.mediaId in multiSelect.selectedKeys }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            AnimatedContent(
                targetState = multiSelect.isActive,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                label = "localTopBar"
            ) { selecting ->
                if (selecting) {
                    SongMultiSelectTopBar(
                        selectedCount = multiSelect.selectedKeys.size,
                        allSelected = currentDisplayTracks.isNotEmpty() && multiSelect.selectedKeys.size == currentDisplayTracks.size,
                        onClose = { multiSelect.exit() },
                        onToggleSelectAll = { multiSelect.toggleSelectAll(currentDisplayTracks.map { it.mediaId }) }
                    )
                } else {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                        ),
                        title = {
                            if (selectedGroupKey != null && selectedTab != 0) {
                                Text(selectedGroupKey!!, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            } else {
                                Text(stringResource(R.string.local_music))
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = {
                                if (selectedGroupKey != null && selectedTab != 0) {
                                    selectedGroupKey = null
                                } else {
                                    navController.navigateUp()
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null
                                )
                            }
                        },
                        actions = {
                            if (hasPermission) {
                                IconButton(onClick = {
                                    showSearch = !showSearch
                                    if (!showSearch) query = ""
                                }) {
                                    Icon(
                                        imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                                        contentDescription = stringResource(R.string.search)
                                    )
                                }
                                Box {
                                    IconButton(onClick = { showSortMenu = true }) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "排序"
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false }
                                    ) {
                                        TrackSortMode.entries.forEach { mode ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(if (sortMode == mode) "✓ ${mode.label}" else mode.label)
                                                },
                                                onClick = {
                                                    sortMode = mode
                                                    showSortMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { viewModel.scan() }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = stringResource(R.string.rescan)
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { padding ->
        if (!hasPermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = LibraryMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = stringResource(R.string.local_permission_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.local_permission_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = { permissionLauncher.launch(requiredPermission) }) {
                            Text(stringResource(R.string.grant_permission))
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (showSearch) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.local_search_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                // Duration filter row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        0L to stringResource(R.string.duration_all),
                        30_000L to stringResource(R.string.duration_30s),
                        60_000L to stringResource(R.string.duration_60s)
                    ).forEach { (threshold, label) ->
                        FilterChip(
                            selected = minDurationMs == threshold,
                            onClick = { viewModel.scan(overrideMinDurationMs = threshold) },
                            label = { Text(label) }
                        )
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent
                ) {
                    tabTitles.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = {
                                selectedTab = index
                                selectedGroupKey = null
                            },
                            text = { Text(title, maxLines = 1) }
                        )
                    }
                }

                AnimatedContent(
                    targetState = Triple(selectedTab, selectedGroupKey, isScanning to filteredTracks.isEmpty()),
                    transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(130)) },
                    modifier = Modifier.weight(1f),
                    label = "localTabContent"
                ) { (tab, groupKey, scanEmpty) ->
                val scanningNow = scanEmpty.first
                val isEmptyNow = scanEmpty.second
                when {
                    scanningNow -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    isEmptyNow -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.local_empty),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    tab == 0 || groupKey != null -> {
                        val displayTracks = when {
                            tab == 0 -> filteredTracks
                            tab == 1 -> filteredTracks.filter { it.artist == groupKey }
                            tab == 2 -> filteredTracks.filter { it.album == groupKey }
                            else -> filteredTracks.filter { it.folderName == groupKey }
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(
                                top = 8.dp,
                                bottom = bottomContentPadding + if (multiSelect.isActive) 84.dp else 0.dp
                            ),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayTracks, key = { it.mediaId }) { track ->
                                val isChecked = track.mediaId in multiSelect.selectedKeys
                                LocalTrackRow(
                                    track = track,
                                    isActive = currentMediaId == track.mediaId,
                                    isPlaying = isPlaying,
                                    multiSelectMode = multiSelect.isActive,
                                    checked = isChecked,
                                    onClick = {
                                        if (multiSelect.isActive) {
                                            multiSelect.toggle(track.mediaId)
                                        } else {
                                            mediaController?.setLocalPlaylist(displayTracks)
                                            mediaController?.playMediaAtMediaId(track.mediaId)
                                        }
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        if (!multiSelect.isActive) {
                                            multiSelect.enter(track.mediaId)
                                        } else {
                                            multiSelect.toggle(track.mediaId)
                                        }
                                    },
                                    onPlayNext = {
                                        mediaController?.insertLocalToPlaylist(track)
                                        DislikeFeedbackBus.showMessage("已添加到下一首播放")
                                    },
                                    onAddToQueue = {
                                        mediaController?.addLocalToPlaylist(track)
                                        DislikeFeedbackBus.showMessage("已添加到播放队列")
                                    },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }

                    else -> {
                        val groups = remember(filteredTracks, tab) {
                            when (tab) {
                                1 -> filteredTracks.groupBy { it.artist }
                                2 -> filteredTracks.groupBy { it.album }
                                else -> filteredTracks.groupBy { it.folderName }
                            }.entries.sortedBy { it.key.lowercase() }
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = 8.dp,
                                bottom = bottomContentPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(groups, key = { it.key }) { (name, items) ->
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem()
                                        .clickable { selectedGroupKey = name }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = rememberCrossfadeImageRequest(items.firstOrNull()?.albumArtUri),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = name,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = stringResource(R.string.track_count, items.size),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }

    SongMultiSelectActionBar(
        visible = multiSelect.isActive,
        selectedCount = selectedLocalTracks.size,
        bottomPadding = bottomContentPadding,
        showAddToPlaylist = false,
        showRemoveFromPlaylist = false,
        onPlayNext = {
            mediaController?.insertLocalTracksNext(selectedLocalTracks)
            Toast.makeText(context, "已添加 ${selectedLocalTracks.size} 首本地歌曲到下一首播放", Toast.LENGTH_SHORT).show()
            multiSelect.exit()
        },
        modifier = Modifier.align(Alignment.BottomCenter)
    )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalTrackRow(
    track: LocalAudioTrack,
    isActive: Boolean,
    isPlaying: Boolean,
    multiSelectMode: Boolean = false,
    checked: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f) else Color.Transparent
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MultiSelectCheckbox(
            visible = multiSelectMode,
            checked = checked,
            onToggle = onClick
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = rememberCrossfadeImageRequest(track.albumArtUri),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (track.albumArtUri == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = LibraryMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            if (isActive) {
                PlayingIndicatorBox(
                    isActive = true,
                    playWhenReady = isPlaying
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = track.format,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                text = "${track.artist} · ${track.album} · ${makeTimeString(track.durationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.more)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.insert_to_playlist)) },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.add_to_playlist)) },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    }
                )
            }
        }
    }
}
