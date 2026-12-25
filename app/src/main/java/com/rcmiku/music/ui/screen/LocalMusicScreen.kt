package com.rcmiku.music.ui.screen

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors
import com.rcmiku.music.data.DislikeFeedbackBus
import com.rcmiku.music.data.LastPlayedTrackRecord
import com.rcmiku.music.data.PlaylistLastPlayedPolicy
import com.rcmiku.music.data.PlaylistLastPlayedStore
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.extensions.addLocalToPlaylist
import com.rcmiku.music.extensions.insertLocalToPlaylist
import com.rcmiku.music.extensions.insertLocalTracksNext
import com.rcmiku.music.extensions.playMediaAtMediaId
import com.rcmiku.music.extensions.setLocalPlaylist
import com.rcmiku.music.local.LocalAudioTrack
import com.rcmiku.music.local.LocalMediaId
import com.rcmiku.music.ui.components.MultiSelectCheckbox
import com.rcmiku.music.ui.components.PlayingIndicatorBox
import com.rcmiku.music.ui.components.ResumeLastPlayedBanner
import com.rcmiku.music.ui.components.SongMultiSelectActionBar
import com.rcmiku.music.ui.components.SongMultiSelectTopBar
import com.rcmiku.music.ui.components.pulseOverlayBackground
import com.rcmiku.music.ui.components.rememberCrossfadeImageRequest
import com.rcmiku.music.ui.components.rememberRowPulseAlpha
import com.rcmiku.music.ui.components.rememberSongMultiSelectState
import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton
import com.rcmiku.music.ui.designsystem.SnowflakeSwitch
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.utils.LocateTrackIndexResolver
import com.rcmiku.music.utils.PendingLocateBus
import com.rcmiku.music.utils.TrackFilterAndSort
import com.rcmiku.music.utils.TrackSortMode
import com.rcmiku.music.utils.makeTimeString
import com.rcmiku.music.viewModel.LocalEmptyUiState
import com.rcmiku.music.viewModel.LocalEmptyUiStatePolicy
import com.rcmiku.music.viewModel.LocalMusicViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LocalMusicScreen(
    navController: NavHostController,
    viewModel: LocalMusicViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val locateTopOffsetPx = with(density) { 48.dp.roundToPx() }
    val scope = rememberCoroutineScope()
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId

    val tracks by viewModel.tracks.collectAsState()
    val allFolders by viewModel.allFolders.collectAsState()
    val filterState by viewModel.filterState.collectAsState()
    val coverState by viewModel.coverState.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val hasCompletedInitialScan by viewModel.hasCompletedInitialScan.collectAsState()
    val minDurationMs by viewModel.minDurationMs.collectAsState()
    val lastPlayedRecord by remember {
        PlaylistLastPlayedStore.observeRecord(context, PlaylistLastPlayedPolicy.LOCAL_SOURCE_KEY)
    }.collectAsState(initial = null)
    var pulseTargetMediaId by remember { mutableStateOf<String?>(null) }
    var pulseNonce by remember { mutableStateOf(0) }
    var pendingCoverTrack by remember { mutableStateOf<LocalAudioTrack?>(null) }

    val pickCustomCoverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = pendingCoverTrack
        pendingCoverTrack = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        viewModel.setCustomCover(target, uri) { result ->
            result.onSuccess { newUri ->
                mediaController?.sendCustomCommand(
                    MediaSessionConstants.CommandUpdateLocalCover,
                    android.os.Bundle().apply {
                        putString(MediaSessionConstants.EXTRA_LOCAL_MEDIA_ID, target.mediaId)
                        putString(MediaSessionConstants.EXTRA_ARTWORK_URI, newUri.toString())
                    }
                )
                Toast.makeText(context, "已更新封面", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "设置封面失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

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
    var showFolderManager by remember { mutableStateOf(false) }
    var selectedGroupKey by remember { mutableStateOf<String?>(null) }
    var pendingLocateAfterClear by remember { mutableStateOf(false) }
    val allSongsListState = rememberLazyListState()
    val multiSelect = rememberSongMultiSelectState<String>()
    val haptics = LocalHapticFeedback.current

    // Delete local file states
    var pendingDeleteUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var legacyDeleteConfirmTargets by remember { mutableStateOf<List<LocalAudioTrack>>(emptyList()) }

    val deleteResultLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingDeleteUris.isNotEmpty()) {
            val deleted = pendingDeleteUris.toSet()
            pendingDeleteUris = emptyList()
            viewModel.removeDeletedByUris(deleted)
            viewModel.scan()
            Toast.makeText(context, "已删除 ${deleted.size} 首本地文件", Toast.LENGTH_SHORT).show()
            multiSelect.exit()
        } else {
            pendingDeleteUris = emptyList()
        }
    }

    val requestDeleteTracks: (List<LocalAudioTrack>) -> Unit = { targets ->
        if (targets.isNotEmpty()) {
            val uriStrings = targets.map { it.contentUri }
            val uris: List<Uri> = uriStrings.map { it.toUri() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    val pi = MediaStore.createDeleteRequest(context.contentResolver, uris)
                    pendingDeleteUris = uriStrings
                    deleteResultLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                }.onFailure { err ->
                    Toast.makeText(context, "无法拉起系统删除确认：${err.message}", Toast.LENGTH_SHORT).show()
                }
            } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                scope.launch {
                    val deleted = mutableSetOf<String>()
                    var recoverable: RecoverableSecurityException? = null
                    var failedUri: String? = null
                    withContext(Dispatchers.IO) {
                        for (uStr in uriStrings) {
                            try {
                                val rows = context.contentResolver.delete(uStr.toUri(), null, null)
                                if (rows > 0) deleted += uStr
                            } catch (rse: RecoverableSecurityException) {
                                recoverable = rse
                                failedUri = uStr
                                break
                            } catch (_: Throwable) {
                            }
                        }
                    }
                    if (deleted.isNotEmpty()) {
                        viewModel.removeDeletedByUris(deleted)
                        viewModel.scan()
                    }
                    val rse = recoverable
                    if (rse != null && failedUri != null) {
                        pendingDeleteUris = listOf(failedUri)
                        deleteResultLauncher.launch(
                            IntentSenderRequest.Builder(rse.userAction.actionIntent.intentSender).build()
                        )
                    } else if (deleted.isNotEmpty()) {
                        Toast.makeText(context, "已删除 ${deleted.size} 首本地文件", Toast.LENGTH_SHORT).show()
                        multiSelect.exit()
                    } else {
                        Toast.makeText(context, "未能删除所选文件", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                legacyDeleteConfirmTargets = targets
            }
        }
    }

    val filteredTracks = remember(tracks, query, sortMode) {
        TrackFilterAndSort.filterAndSortLocalTracks(tracks, query, sortMode)
    }

    var emptyLoadingElapsedMs by remember { mutableStateOf(0L) }
    val showSpinnerEligible = hasPermission && filteredTracks.isEmpty() && (!hasCompletedInitialScan || isScanning)
    LaunchedEffect(showSpinnerEligible) {
        if (showSpinnerEligible) {
            emptyLoadingElapsedMs = 0L
            delay(LocalEmptyUiStatePolicy.BLANK_WINDOW_MS)
            emptyLoadingElapsedMs = LocalEmptyUiStatePolicy.BLANK_WINDOW_MS
        } else {
            emptyLoadingElapsedMs = 0L
        }
    }
    val emptyUiState = LocalEmptyUiStatePolicy.resolve(
        hasCompletedInitialScan = hasCompletedInitialScan,
        isScanning = isScanning,
        elapsedMs = emptyLoadingElapsedMs,
        hasTracks = filteredTracks.isNotEmpty()
    )

    suspend fun scrollAndPulseLocal(idx: Int, mediaId: String) {
        val visibleItems = listStateVisibleOrAll(allSongsListState)
        val alreadyVisible = visibleItems.any { it.index == idx && it.offset >= 0 }
        if (!alreadyVisible) {
            val currentFirst = allSongsListState.firstVisibleItemIndex
            if (kotlin.math.abs(idx - currentFirst) <= 18) {
                allSongsListState.animateScrollToItem(index = idx, scrollOffset = -locateTopOffsetPx)
            } else {
                // Single direct jump avoids double-hop full-screen flashing
                allSongsListState.scrollToItem(index = idx, scrollOffset = -locateTopOffsetPx)
            }
        }
        androidx.compose.runtime.withFrameNanos { }
        pulseTargetMediaId = mediaId
        pulseNonce++
    }

    LaunchedEffect(filteredTracks.size) {
        if (filteredTracks.isNotEmpty() && PendingLocateBus.consumeLocalMusicLocate()) {
            selectedTab = 0
            selectedGroupKey = null
            val idx = LocateTrackIndexResolver.findInLocalTracks(filteredTracks, currentMediaId)
            val id = currentMediaId
            if (idx >= 0 && id != null) {
                scrollAndPulseLocal(idx, id)
            }
        }
    }

    LaunchedEffect(pendingLocateAfterClear, query, filteredTracks) {
        if (!pendingLocateAfterClear || query.isNotEmpty()) return@LaunchedEffect
        pendingLocateAfterClear = false
        val idx = LocateTrackIndexResolver.findInLocalTracks(filteredTracks, currentMediaId)
        val id = currentMediaId
        if (idx >= 0 && id != null) {
            scrollAndPulseLocal(idx, id)
        } else {
            Toast.makeText(context, "当前播放歌曲不在当前本地曲库中", Toast.LENGTH_SHORT).show()
        }
    }

    val tabTitles = listOf(
        stringResource(R.string.all_songs),
        stringResource(R.string.artist),
        stringResource(R.string.album),
        stringResource(R.string.folders)
    )
    val bottomContentPadding = LocalBottomContentPadding.current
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
                            colors = rememberAdaptiveTopAppBarColors(),
                            title = {
                                if (selectedGroupKey != null && selectedTab != 0) {
                                    AdaptiveTopAppBarTitle(selectedGroupKey!!)
                                } else {
                                    AdaptiveTopAppBarTitle(stringResource(R.string.local_music))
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
                                    if (selectedTab == 0 && LocalMediaId.isLocal(currentMediaId)) {
                                        IconButton(onClick = {
                                            val idx = LocateTrackIndexResolver.findInLocalTracks(filteredTracks, currentMediaId)
                                            when {
                                                idx >= 0 && currentMediaId != null -> {
                                                    scope.launch {
                                                        scrollAndPulseLocal(idx, currentMediaId)
                                                    }
                                                }
                                                query.isNotEmpty() -> {
                                                    query = ""
                                                    showSearch = false
                                                    pendingLocateAfterClear = true
                                                }
                                                else -> {
                                                    Toast.makeText(context, "当前播放歌曲不在当前本地曲库中", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Place,
                                                contentDescription = "定位当前歌曲",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    IconButton(onClick = { showFolderManager = true }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Settings,
                                            contentDescription = "文件夹与隐藏管理"
                                        )
                                    }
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
                                                contentDescription = "更多操作"
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showSortMenu,
                                            onDismissRequest = { showSortMenu = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("从视频提取音轨（无损）") },
                                                onClick = {
                                                    showSortMenu = false
                                                    navController.navigate(Screen.VideoAudioExtractor.route)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("文件夹与隐藏管理") },
                                                onClick = {
                                                    showSortMenu = false
                                                    showFolderManager = true
                                                }
                                            )
                                            HorizontalDivider()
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

                    // Duration filter row + primary Video-to-Audio entry button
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
                        Spacer(Modifier.weight(1f))
                        SnowflakeSecondaryButton(
                            onClick = { navController.navigate(Screen.VideoAudioExtractor.route) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(AudioLines, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("提取音轨", style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
                        targetState = Triple(selectedTab, selectedGroupKey, emptyUiState),
                        transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(130)) },
                        modifier = Modifier.weight(1f),
                        label = "localTabContent"
                    ) { (tab, groupKey, uiState) ->
                        when {
                            uiState == LocalEmptyUiState.BLANK_LOADING -> {
                                Box(modifier = Modifier.fillMaxSize())
                            }

                            uiState == LocalEmptyUiState.LOADING_SPINNER -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }

                            uiState == LocalEmptyUiState.EMPTY -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.local_empty),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(onClick = { showFolderManager = true }) {
                                            Text("查看文件夹屏蔽与隐藏列表")
                                        }
                                    }
                                }
                            }

                            tab == 0 || groupKey != null -> {
                                val displayTracks = when {
                                    tab == 0 -> filteredTracks
                                    tab == 1 -> filteredTracks.filter { it.artist == groupKey }
                                    tab == 2 -> filteredTracks.filter { it.album == groupKey }
                                    else -> filteredTracks.filter { it.folderName == groupKey }
                                }
                                val showLocalResume = tab == 0 && PlaylistLastPlayedPolicy.shouldShowResumeBanner(
                                    record = lastPlayedRecord,
                                    currentPlayingRawMediaId = currentMediaId,
                                    trackExistsInList = LocateTrackIndexResolver.findInLocalTracks(tracks, lastPlayedRecord?.mediaId) >= 0
                                )
                                LazyColumn(
                                    state = if (tab == 0) allSongsListState else rememberLazyListState(),
                                    contentPadding = PaddingValues(
                                        top = 8.dp,
                                        bottom = bottomContentPadding + if (multiSelect.isActive) 84.dp else 0.dp
                                    ),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    if (tab == 0) {
                                        item(key = "local_resume_banner") {
                                            ResumeLastPlayedBanner(
                                                visible = showLocalResume,
                                                record = lastPlayedRecord,
                                                onResumeClick = {
                                                    val rec = lastPlayedRecord ?: return@ResumeLastPlayedBanner
                                                    if (query.isNotEmpty()) {
                                                        query = ""
                                                        showSearch = false
                                                    }
                                                    val targetIdx = LocateTrackIndexResolver.findInLocalTracks(tracks, rec.mediaId)
                                                    scope.launch {
                                                        if (targetIdx >= 0) {
                                                            scrollAndPulseLocal(targetIdx, rec.mediaId)
                                                        }
                                                        // Stagger playback start + banner collapse after row lands to avoid same-frame flash
                                                        delay(90L)
                                                        mediaController?.setLocalPlaylist(tracks)
                                                        mediaController?.playMediaAtMediaId(rec.mediaId)
                                                    }
                                                },
                                                onDismissClick = {
                                                    scope.launch {
                                                        PlaylistLastPlayedStore.clearRecord(context, PlaylistLastPlayedPolicy.LOCAL_SOURCE_KEY)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    items(displayTracks, key = { it.mediaId }) { track ->
                                        val isChecked = track.mediaId in multiSelect.selectedKeys
                                        val hasCustomCover = remember(track.mediaId, coverState.revision) {
                                            viewModel.hasCustomCover(track)
                                        }
                                        val pulseAlpha = rememberRowPulseAlpha(
                                            isTarget = pulseTargetMediaId == track.mediaId,
                                            pulseNonce = pulseNonce
                                        )
                                        LocalTrackRow(
                                            track = track,
                                            isActive = currentMediaId == track.mediaId,
                                            isPlaying = isPlaying,
                                            multiSelectMode = multiSelect.isActive,
                                            checked = isChecked,
                                            hasCustomCover = hasCustomCover,
                                            pulseAlpha = pulseAlpha,
                                            onClick = {
                                                if (multiSelect.isActive) {
                                                    multiSelect.toggle(track.mediaId)
                                                } else {
                                                    scope.launch {
                                                        PlaylistLastPlayedStore.saveRecord(
                                                            context,
                                                            LastPlayedTrackRecord(
                                                                sourceKey = PlaylistLastPlayedPolicy.LOCAL_SOURCE_KEY,
                                                                mediaId = track.mediaId,
                                                                title = track.title,
                                                                artist = track.artist,
                                                                updatedAtMs = System.currentTimeMillis()
                                                            )
                                                        )
                                                    }
                                                    mediaController?.setLocalPlaylist(displayTracks)
                                                    mediaController?.playMediaAtMediaId(track.mediaId)
                                                }
                                            },
                                            onLongClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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
                                            onCustomizeCover = {
                                                pendingCoverTrack = track
                                                pickCustomCoverLauncher.launch(arrayOf("image/*"))
                                            },
                                            onClearCover = {
                                                viewModel.clearCustomCover(track) { fallbackArt ->
                                                    mediaController?.sendCustomCommand(
                                                        MediaSessionConstants.CommandUpdateLocalCover,
                                                        android.os.Bundle().apply {
                                                            putString(MediaSessionConstants.EXTRA_LOCAL_MEDIA_ID, track.mediaId)
                                                            putString(MediaSessionConstants.EXTRA_ARTWORK_URI, fallbackArt.orEmpty())
                                                        }
                                                    )
                                                    Toast.makeText(context, "已恢复默认封面", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            onHideTrack = {
                                                viewModel.hideTracks(listOf(track))
                                                Toast.makeText(context, "已从曲库隐藏，可在文件夹管理中恢复", Toast.LENGTH_SHORT).show()
                                            },
                                            onDeleteFile = {
                                                requestDeleteTracks(listOf(track))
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
                                                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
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
                                                if (tab == 3 && items.isNotEmpty()) {
                                                    IconButton(onClick = {
                                                        mediaController?.setLocalPlaylist(items)
                                                        mediaController?.playMediaAtMediaId(items.first().mediaId)
                                                    }) {
                                                        Icon(
                                                            imageVector = Icons.Default.PlayArrow,
                                                            contentDescription = "播放此文件夹",
                                                            tint = MaterialTheme.colorScheme.primary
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
        }

        SongMultiSelectActionBar(
            visible = multiSelect.isActive,
            selectedCount = selectedLocalTracks.size,
            bottomPadding = bottomContentPadding,
            showAddToPlaylist = false,
            showSecondaryAction = true,
            secondaryActionLabel = "仅隐藏",
            showRemoveFromPlaylist = true,
            removeFromPlaylistLabel = "彻底删除",
            onPlayNext = {
                mediaController?.insertLocalTracksNext(selectedLocalTracks)
                Toast.makeText(context, "已添加 ${selectedLocalTracks.size} 首本地歌曲到下一首播放", Toast.LENGTH_SHORT).show()
                multiSelect.exit()
            },
            onSecondaryAction = {
                viewModel.hideTracks(selectedLocalTracks)
                Toast.makeText(context, "已隐藏 ${selectedLocalTracks.size} 首曲目，可在文件夹管理中恢复", Toast.LENGTH_SHORT).show()
                multiSelect.exit()
            },
            onRemoveFromPlaylist = {
                requestDeleteTracks(selectedLocalTracks)
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Folder & hidden tracks management dialog
    if (showFolderManager) {
        var showHiddenList by remember { mutableStateOf(false) }
        val hiddenKeys = filterState.hiddenTrackKeys.toList()
        AlertDialog(
            onDismissRequest = { showFolderManager = false },
            title = { Text("文件夹与隐藏管理") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("自动屏蔽手机录音文件夹", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "自动排除 Recordings / CallRecord / SoundRecorder 等录音目录",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        SnowflakeSwitch(
                            checked = filterState.autoExcludeRecordingFolders,
                            onCheckedChange = { viewModel.setAutoExcludeRecording(it) }
                        )
                    }
                    HorizontalDivider()
                    Text(
                        text = "扫描到的文件夹（关闭开关即屏蔽）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (allFolders.isEmpty()) {
                            item {
                                Text(
                                    text = "尚未扫描到含音频的文件夹",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(allFolders, key = { it.folderPath }) { folder ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = folder.folderName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (folder.isRecordingFolder) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                                ) {
                                                    Text(
                                                        text = "录音",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${folder.trackCount} 首 · ${folder.folderPath}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    SnowflakeSwitch(
                                        checked = !folder.isExcluded,
                                        onCheckedChange = { include ->
                                            viewModel.toggleFolderExcluded(folder.folderPath, excluded = !include)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = hiddenKeys.isNotEmpty()) { showHiddenList = !showHiddenList }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已隐藏的本地曲目（${hiddenKeys.size} 首）",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        if (hiddenKeys.isNotEmpty()) {
                            TextButton(onClick = { viewModel.restoreAllHiddenTracks() }) {
                                Text("全部恢复")
                            }
                        }
                    }
                    if (showHiddenList && hiddenKeys.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            hiddenKeys.take(10).forEach { key ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = key.substringAfterLast('/'),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { viewModel.restoreHiddenTrack(key) }) {
                                        Text("恢复")
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFolderManager = false }) {
                    Text("完成")
                }
            }
        )
    }

    // Legacy Android 8-9 delete confirmation dialog
    if (legacyDeleteConfirmTargets.isNotEmpty()) {
        val targets = legacyDeleteConfirmTargets
        AlertDialog(
            onDismissRequest = { legacyDeleteConfirmTargets = emptyList() },
            title = { Text("彻底删除本地文件") },
            text = { Text("确定要从手机永久删除这 ${targets.size} 首音频文件吗？此操作无法撤销。") },
            dismissButton = {
                TextButton(onClick = { legacyDeleteConfirmTargets = emptyList() }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    legacyDeleteConfirmTargets = emptyList()
                    scope.launch {
                        val deleted = mutableSetOf<String>()
                        withContext(Dispatchers.IO) {
                            targets.forEach { t ->
                                val rows = runCatching {
                                    context.contentResolver.delete(t.contentUri.toUri(), null, null)
                                }.getOrDefault(0)
                                if (rows > 0) deleted += t.contentUri
                            }
                        }
                        if (deleted.isNotEmpty()) {
                            viewModel.removeDeletedByUris(deleted)
                            viewModel.scan()
                            Toast.makeText(context, "已删除 ${deleted.size} 首本地文件", Toast.LENGTH_SHORT).show()
                            multiSelect.exit()
                        } else {
                            Toast.makeText(context, "删除失败，请检查文件权限", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            }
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
    hasCustomCover: Boolean = false,
    pulseAlpha: Float = 0f,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onCustomizeCover: () -> Unit,
    onClearCover: () -> Unit,
    onHideTrack: () -> Unit,
    onDeleteFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    checked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                    isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
                    else -> Color.Transparent
                }
            )
            .pulseOverlayBackground(
                color = MaterialTheme.colorScheme.primary,
                alpha = pulseAlpha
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
                DropdownMenuItem(
                    text = { Text("自定义封面") },
                    onClick = {
                        menuExpanded = false
                        onCustomizeCover()
                    }
                )
                if (hasCustomCover) {
                    DropdownMenuItem(
                        text = { Text("恢复默认封面") },
                        onClick = {
                            menuExpanded = false
                            onClearCover()
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("仅从曲库隐藏") },
                    onClick = {
                        menuExpanded = false
                        onHideTrack()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "彻底删除本地文件",
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDeleteFile()
                    }
                )
            }
        }
    }
}

private fun listStateVisibleOrAll(state: androidx.compose.foundation.lazy.LazyListState) =
    state.layoutInfo.visibleItemsInfo
