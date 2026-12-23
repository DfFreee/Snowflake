package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton

import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.ui.components.SnowflakePullToRefreshBox
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.ui.navigation.RadioNav
import com.rcmiku.music.utils.CoverImageSize
import com.rcmiku.music.utils.formatPlayCount
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.utils.toCoverImageUrl
import com.rcmiku.ncmapi.api.radio.RadioApi
import com.rcmiku.ncmapi.model.DjRadioItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastLibraryScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId by rememberPreference(userIdKye, 0L)
    val bottomContentPadding = LocalBottomContentPadding.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var subscribed by remember { mutableStateOf<List<DjRadioItem>>(emptyList()) }
    var created by remember { mutableStateOf<List<DjRadioItem>>(emptyList()) }

    val openNeteaseOrCreator: () -> Unit = {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.netease.cloudmusic")
        if (launchIntent != null) {
            runCatching { context.startActivity(launchIntent) }
        } else {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://music.163.com/st/creator"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    val loadAll: suspend () -> Unit = {
        loadError = null
        val subResult = RadioApi.djSublist(limit = 100, offset = 0)
        subResult.onSuccess { subscribed = it.items }
            .onFailure { err ->
                loadError = err.message ?: "加载订阅播客失败"
            }
        if (userId > 0L) {
            val createdResult = RadioApi.userCreatedRadios(userId)
            createdResult.onSuccess { created = it.items }
                .onFailure { err ->
                    if (loadError == null) {
                        loadError = err.message ?: "加载创建播客失败"
                    }
                }
        }
    }

    LaunchedEffect(userId) {
        isLoading = true
        loadAll()
        isLoading = false
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = rememberAdaptiveTopAppBarColors(),
                title = { AdaptiveTopAppBarTitle("我的播客") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        SnowflakePullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                scope.launch {
                    loadAll()
                    isRefreshing = false
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SnowflakeGlassSurface(
                    shape = CircleShape,
                    borderWidth = 0.75.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PodcastSegmentChip(
                            text = "订阅的播客 (${subscribed.size})",
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.weight(1f)
                        )
                        PodcastSegmentChip(
                            text = "创建的播客 (${created.size})",
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            val dir = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(tween(180)) { dir * it / 5 } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(150)) { -dir * it / 5 } + fadeOut(tween(140)))
                        },
                        label = "podcastTab",
                        modifier = Modifier.weight(1f)
                    ) { tab ->
                        val itemsList = if (tab == 0) subscribed else created
                        val errMsg = loadError
                        if (itemsList.isEmpty() && errMsg != null) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Text(
                                        text = errMsg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(onClick = {
                                        isRefreshing = true
                                        scope.launch {
                                            loadAll()
                                            isRefreshing = false
                                        }
                                    }) { Text("重试") }
                                }
                            }
                        } else if (itemsList.isEmpty() && tab == 1) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                SnowflakeGlassSurface(
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "暂无创建的播客",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "网易云未向第三方开放创建播客接口，需先在网易云官方客户端或创作者中心开通并创建播客，创建后点击刷新即可在此同步收听与管理。",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(onClick = openNeteaseOrCreator) {
                                                Text("打开网易云音乐")
                                            }
                                            SnowflakeSecondaryButton(onClick = {
                                                isRefreshing = true
                                                scope.launch {
                                                    loadAll()
                                                    isRefreshing = false
                                                }
                                            }) {
                                                Text("刷新同步")
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (itemsList.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "暂无订阅的播客",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = bottomContentPadding),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (tab == 1) {
                                    item(key = "creator_guide_banner") {
                                        SnowflakeGlassSurface(
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "网易云未向第三方开放创建播客接口，需在官方客户端或创作者中心创建后点击刷新同步。",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    SnowflakeSecondaryButton(onClick = openNeteaseOrCreator) {
                                                        Text("打开网易云音乐")
                                                    }
                                                    SnowflakeSecondaryButton(onClick = {
                                                        isRefreshing = true
                                                        scope.launch {
                                                            loadAll()
                                                            isRefreshing = false
                                                        }
                                                    }) {
                                                        Text("刷新同步")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                items(itemsList, key = { it.id }) { radio ->
                                    SnowflakeGlassSurface(
                                        shape = RoundedCornerShape(18.dp),
                                        borderWidth = 0.75.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { navController.navigate(RadioNav(radioId = radio.id)) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            AsyncImage(
                                                model = radio.picUrl.toCoverImageUrl(CoverImageSize.LIST),
                                                contentDescription = radio.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(58.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = radio.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = buildString {
                                                        append("${radio.programCount} 期")
                                                        if (radio.playCount > 0) {
                                                            append(" · ${formatPlayCount(radio.playCount)} 播放")
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                                if (radio.lastProgramName.isNotBlank()) {
                                                    Text(
                                                        text = "最新：${radio.lastProgramName}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                item { Spacer(Modifier.height(8.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodcastSegmentChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
