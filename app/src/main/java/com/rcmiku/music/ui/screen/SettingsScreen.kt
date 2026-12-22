package com.rcmiku.music.ui.screen

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import com.rcmiku.music.R
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.constants.SettingItemCorner
import com.rcmiku.music.constants.SettingItemHeight
import com.rcmiku.music.constants.SettingItemSubCorner
import com.rcmiku.music.constants.alwaysSkipPreviousKey
import com.rcmiku.music.constants.audioCacheMaxSizeKey
import com.rcmiku.music.constants.audioQualityKey
import com.rcmiku.music.constants.autoSkipNextOnErrorKey
import com.rcmiku.music.constants.dynamicThemeColorKey
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.constants.themeSeedColorKey
import com.rcmiku.music.constants.unblockBaseUrlKey
import com.rcmiku.music.constants.use40DpIconKey
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.island.DynamicIslandOverlayController
import com.rcmiku.music.playback.AudioCache
import com.rcmiku.music.ui.components.CacheManagementDialog
import com.rcmiku.music.ui.components.Dialog
import com.rcmiku.music.ui.components.SongQualityDialog
import com.rcmiku.music.ui.components.ThemeSeedDialog
import com.rcmiku.music.ui.components.UrlEditDialog
import com.rcmiku.music.ui.components.formatCacheSize
import com.rcmiku.music.ui.glass.snowflakeGlass
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.Dns
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.Login
import com.rcmiku.music.ui.icons.Logout
import com.rcmiku.music.ui.icons.PlayPause
import com.rcmiku.music.ui.icons.SkipNext
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.ui.icons.HeartBroken
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.ui.theme.AppThemeSeed
import com.rcmiku.music.utils.getItemShape
import com.rcmiku.music.utils.rememberEnumPreference
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.player.SongLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavHostController) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var use40DpIcon by rememberPreference(use40DpIconKey, false)
    var audioQuality by rememberEnumPreference(audioQualityKey, defaultValue = SongLevel.STANDARD)
    var useDynamicThemeColor by rememberPreference(dynamicThemeColorKey, false)
    var themeSeed by rememberEnumPreference(themeSeedColorKey, defaultValue = AppThemeSeed.PURPLE)
    var autoSkipNextOnError by rememberPreference(autoSkipNextOnErrorKey, false)
    var alwaysSkipPrevious by rememberPreference(alwaysSkipPreviousKey, true)
    var ncmCookie by rememberPreference(ncmCookieKey, "")
    var unblockBaseUrl by rememberPreference(unblockBaseUrlKey, "")
    var audioCacheMaxSize by rememberPreference(
        audioCacheMaxSizeKey,
        AudioCache.DEFAULT_MAX_SIZE_BYTES,
    )
    var audioCacheSpace by remember { mutableStateOf(0L) }

    val appearance by remember { AppearanceRepository.observe(context) }
        .collectAsState(initial = AppearanceSettings())
    var canOverlay by remember { mutableStateOf(DynamicIslandOverlayController.canDrawOverlays(context)) }
    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        canOverlay = DynamicIslandOverlayController.canDrawOverlays(context)
        DynamicIslandOverlayController.onSettingsOrPermissionChanged(context)
    }
    val openOverlaySettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            "package:${context.packageName}".toUri()
        )
        overlaySettingsLauncher.launch(intent)
    }

    var showQualityDialog by remember { mutableStateOf(false) }
    var showThemeSeedDialog by remember { mutableStateOf(false) }
    var showUnblockUrlDialog by remember { mutableStateOf(false) }
    var showCacheDialog by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var logout by rememberSaveable { mutableStateOf(false) }
    val dislikedTracks by remember { DislikedTrackRepository.observeTracks(context) }
        .collectAsState(initial = emptyList())
    val dislikedArtists by remember { DislikedTrackRepository.observeArtists(context) }
        .collectAsState(initial = emptyList())

    val dynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val appearanceSubtitle = when {
        useDynamicThemeColor && dynamicColorAvailable -> "壁纸动态取色"
        useDynamicThemeColor -> "壁纸动态取色 (当前不可用)"
        else -> "主题色: ${themeSeed.label}"
    }

    suspend fun refreshCacheSpace() {
        audioCacheSpace = withContext(Dispatchers.IO) {
            AudioCache.cacheSpace(context.applicationContext)
        }
    }

    LaunchedEffect(Unit) {
        refreshCacheSpace()
    }

    val topItems = listOf(
        SettingItemData(
            title = stringResource(R.string.appearance_studio),
            subtitle = "自定义壁纸 · 120Hz 预模糊玻璃 · 3 套应用图标",
            imageVector = GraphicEq,
            onClick = { navController.navigate(Screen.Appearance.route) }
        )
    )

    val coreItems = listOf(
        SettingItemData(
            title = "主题色配置",
            subtitle = appearanceSubtitle,
            imageVector = GraphicEq,
            onClick = { showThemeSeedDialog = true }
        ),
        SettingItemData(
            title = "屏蔽管理",
            subtitle = if (dislikedTracks.isEmpty() && dislikedArtists.isEmpty()) {
                "管理屏蔽歌曲与歌手"
            } else {
                "已屏蔽 ${dislikedTracks.size} 首歌 · ${dislikedArtists.size} 位歌手"
            },
            imageVector = HeartBroken,
            onClick = { navController.navigate(Screen.DislikedTracks.route) }
        ),
        SettingItemData(
            title = stringResource(if (ncmCookie.isNotEmpty()) R.string.logout else R.string.login),
            imageVector = if (ncmCookie.isNotEmpty()) Logout else Login,
            onClick = {
                if (ncmCookie.isNotEmpty()) {
                    logout = true
                } else {
                    navController.navigate(Screen.Login.route)
                }
            }
        ),
        SettingItemData(
            title = stringResource(R.string.audio_quality),
            subtitle = when (audioQuality) {
                SongLevel.STANDARD -> stringResource(R.string.standard)
                SongLevel.HIGHER -> stringResource(R.string.higer)
                SongLevel.EXHIGH -> stringResource(R.string.exhigh)
                SongLevel.LOSSLESS -> stringResource(R.string.lossless)
                SongLevel.HIRES -> stringResource(R.string.hi_res)
            },
            imageVector = GraphicEq,
            onClick = { showQualityDialog = true }
        ),
        SettingItemData(
            title = stringResource(R.string.cache_management),
            subtitle = stringResource(
                R.string.cache_summary,
                formatCacheSize(audioCacheSpace),
                formatCacheSize(audioCacheMaxSize),
            ),
            imageVector = AudioLines,
            onClick = {
                showCacheDialog = true
                coroutineScope.launch { refreshCacheSpace() }
            },
        ),
        SettingItemData(
            title = stringResource(R.string.command_button),
            subtitle = stringResource(R.string.command_button_subtitle),
            imageVector = PlayPause,
            trailingContent = {
                Switch(
                    checked = use40DpIcon,
                    onCheckedChange = { use40DpIcon = it }
                )
                Spacer(Modifier.width(12.dp))
            },
            onClick = { use40DpIcon = !use40DpIcon }
        ),
        SettingItemData(
            title = stringResource(R.string.auto_skip),
            imageVector = SkipNext,
            trailingContent = {
                Switch(
                    checked = autoSkipNextOnError,
                    onCheckedChange = { autoSkipNextOnError = it }
                )
                Spacer(Modifier.width(12.dp))
            },
            onClick = { autoSkipNextOnError = !autoSkipNextOnError }
        ),
        SettingItemData(
            title = "切上一首直接换曲",
            subtitle = "关闭时，播放超过 3 秒按上一首将从头重播当前歌曲",
            imageVector = SkipPreviousFill,
            trailingContent = {
                Switch(
                    checked = alwaysSkipPrevious,
                    onCheckedChange = { alwaysSkipPrevious = it }
                )
                Spacer(Modifier.width(12.dp))
            },
            onClick = { alwaysSkipPrevious = !alwaysSkipPrevious }
        ),
        SettingItemData(
            title = stringResource(R.string.unblock_server),
            subtitle = unblockBaseUrl.ifBlank { "未配置（留空不启用）" },
            imageVector = Dns,
            onClick = { showUnblockUrlDialog = true }
        )
    )

    val bottomContentPadding = com.rcmiku.music.ui.navigation.LocalBottomContentPadding.current
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                ),
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = bottomContentPadding
            )
        ) {
            item {
                Text(
                    stringResource(R.string.basic_settings),
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.titleSmall
                )
            }

            itemsIndexed(topItems) { index, item ->
                val shape = getItemShape(
                    prevItem = topItems.getOrNull(index - 1),
                    nextItem = topItems.getOrNull(index + 1),
                    corner = SettingItemCorner,
                    subCorner = SettingItemSubCorner,
                )
                SettingCard(
                    title = item.title,
                    description = item.subtitle,
                    shape = shape,
                    imageVector = item.imageVector,
                    onClick = item.onClick,
                    trailingContent = item.trailingContent
                )
            }

            // Prominent top-level Transient Dynamic Island & overlay permission section
            item {
                Text(
                    text = "瞬时灵动提醒",
                    modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.titleSmall
                )
            }

            item {
                val islandCardShape = RoundedCornerShape(SettingItemCorner)
                Card(
                    shape = islandCardShape,
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .snowflakeGlass(shape = islandCardShape, borderWidth = 0.75.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "切歌/识曲瞬时灵动提醒",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (canOverlay) {
                                        "悬浮窗权限已授权，切歌与识曲时弹出"
                                    } else {
                                        "需授权“显示在其他应用上层”权限"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = appearance.globalIslandEnabled,
                                onCheckedChange = { checked ->
                                    coroutineScope.launch {
                                        AppearanceRepository.update(context) {
                                            it.copy(globalIslandEnabled = checked)
                                        }
                                        DynamicIslandOverlayController.onSettingsOrPermissionChanged(context)
                                    }
                                }
                            )
                        }

                        if (!canOverlay) {
                            FilledTonalButton(
                                onClick = openOverlaySettings,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("前往授权悬浮窗权限")
                            }
                        } else {
                            Text(
                                text = "系统悬浮窗权限设置",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable(onClick = openOverlaySettings)
                                    .padding(vertical = 2.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "横屏时不弹出打扰",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "横屏看视频或打游戏时保持静默",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = appearance.islandHideInLandscape,
                                onCheckedChange = { checked ->
                                    coroutineScope.launch {
                                        AppearanceRepository.update(context) {
                                            it.copy(islandHideInLandscape = checked)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "常规",
                    modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.titleSmall
                )
            }

            itemsIndexed(coreItems) { index, item ->
                val shape = getItemShape(
                    prevItem = coreItems.getOrNull(index - 1),
                    nextItem = coreItems.getOrNull(index + 1),
                    corner = SettingItemCorner,
                    subCorner = SettingItemSubCorner,
                )
                SettingCard(
                    title = item.title,
                    description = item.subtitle,
                    shape = shape,
                    imageVector = item.imageVector,
                    onClick = item.onClick,
                    trailingContent = item.trailingContent
                )
            }

            // Minimal, unobtrusive version footer; tap to view GPLv3 open-source notices.
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp, bottom = 16.dp)
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Snowflake v1.2.8",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier
                            .clickable { showLicenseDialog = true }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    if (showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            title = { Text("开源许可") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Snowflake v1.2.8 遵循 GNU General Public License v3.0 (GPLv3)。",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "上游开源致谢：\n" +
                            "• kid-depress/Mooic（GPLv3 · 基础工程与 :ncmapi 直连）\n" +
                            "• XiaoMengXinX/NeteaseCloudMusic-Audio-Recognize-Reverse（GPLv3 · shazam_v2 AFP 算法参考）\n" +
                            "• rcmiku/JetMelo、NeteaseCloudMusicApiEnhanced/api-enhanced\n" +
                            "• Jetpack Compose、Media3、Ktor、Coil、Haze (Apache-2.0)、ZXing (Apache-2.0)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "本软件与网易云音乐及其关联公司无隶属关系，仅供个人学习交流。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicenseDialog = false }) {
                    Text(stringResource(R.string.done))
                }
            }
        )
    }

    if (showQualityDialog) {
        SongQualityDialog(
            currentLevel = audioQuality,
            onDismiss = { showQualityDialog = false },
            onQualitySelected = { audioQuality = it }
        )
    }

    if (showThemeSeedDialog) {
        ThemeSeedDialog(
            currentSeed = themeSeed,
            dynamicColorAvailable = dynamicColorAvailable,
            dynamicColorEnabled = useDynamicThemeColor,
            onDismiss = { showThemeSeedDialog = false },
            onDynamicColorChange = { useDynamicThemeColor = it },
            onSeedSelected = { themeSeed = it }
        )
    }

    if (showCacheDialog) {
        CacheManagementDialog(
            cacheSpaceBytes = audioCacheSpace,
            currentMaxBytes = audioCacheMaxSize,
            onMaxSizeSelected = { maxSizeBytes ->
                audioCacheMaxSize = maxSizeBytes
                coroutineScope.launch {
                    withContext(Dispatchers.IO) {
                        AudioCache.setMaxSize(context.applicationContext, maxSizeBytes)
                    }
                    refreshCacheSpace()
                }
            },
            onClearCache = {
                coroutineScope.launch {
                    withContext(Dispatchers.IO) {
                        AudioCache.clear(context.applicationContext)
                    }
                    refreshCacheSpace()
                }
            },
            onDismiss = { showCacheDialog = false },
        )
    }

    if (logout) {
        Dialog(
            onConfirmation = {
                ncmCookie = ""
                logout = false
            },
            onDismissRequest = { logout = false },
            dialogTitle = stringResource(R.string.logout),
        )
    }

    if (showUnblockUrlDialog) {
        UrlEditDialog(
            title = stringResource(R.string.unblock_server),
            currentUrl = unblockBaseUrl,
            defaultUrl = "",
            placeholder = "可选：填写自建第三方匹配音源地址，留空则不启用",
            onDismiss = { showUnblockUrlDialog = false },
            onConfirm = { unblockBaseUrl = it }
        )
    }
}

@Composable
fun SettingCard(
    title: String,
    description: String? = null,
    imageVector: ImageVector,
    shape: Shape,
    onClick: (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier.snowflakeGlass(shape = shape, borderWidth = 0.75.dp)
    ) {
        SettingItem(
            imageVector = imageVector,
            title = title,
            description = description,
            onClick = onClick,
            trailingContent = trailingContent
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingItem(
    imageVector: ImageVector,
    title: String,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SettingItemHeight)
            .combinedClickable(onClick = { onClick?.invoke() }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            imageVector = imageVector,
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
            modifier = Modifier.padding(start = 12.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailingContent?.invoke()
    }
}

data class SettingItemData(
    val title: String,
    val subtitle: String? = null,
    val imageVector: ImageVector,
    val onClick: (() -> Unit)? = null,
    val trailingContent: @Composable (() -> Unit)? = null
)
