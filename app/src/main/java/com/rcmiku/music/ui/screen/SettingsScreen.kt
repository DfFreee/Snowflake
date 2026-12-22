package com.rcmiku.music.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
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
import com.rcmiku.music.constants.autoCheckUpdateKey
import com.rcmiku.music.constants.autoSkipNextOnErrorKey
import com.rcmiku.music.constants.biliAudioFallbackKey
import com.rcmiku.music.constants.dynamicThemeColorKey
import com.rcmiku.music.constants.githubMirrorPrefixKey
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.constants.themeSeedColorKey
import com.rcmiku.music.constants.unblockBaseUrlKey
import com.rcmiku.music.constants.use40DpIconKey
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.SettingsBackupManager
import com.rcmiku.music.diagnostics.CrashLogStore
import com.rcmiku.music.island.DynamicIslandOverlayController
import com.rcmiku.music.playback.AudioCache
import com.rcmiku.music.ui.components.AppUpdateDialog
import com.rcmiku.music.ui.components.CacheManagementDialog
import com.rcmiku.music.ui.components.Dialog
import com.rcmiku.music.ui.components.SongQualityDialog
import com.rcmiku.music.ui.components.ThemeSeedDialog
import com.rcmiku.music.ui.components.UrlEditDialog
import com.rcmiku.music.ui.components.formatCacheSize
import com.rcmiku.music.update.AppUpdateManager
import com.rcmiku.music.update.AvailableUpdate
import com.rcmiku.music.ui.glass.snowflakeGlass
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.Cloud
import com.rcmiku.music.ui.icons.Dns
import com.rcmiku.music.ui.icons.Github
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.LibraryAdd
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
    var biliAudioFallback by rememberPreference(biliAudioFallbackKey, false)
    var autoCheckUpdate by rememberPreference(autoCheckUpdateKey, true)
    var githubMirrorPrefix by rememberPreference(githubMirrorPrefixKey, "")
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
    var showMirrorPrefixDialog by remember { mutableStateOf(false) }
    var showCacheDialog by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var showCrashLogDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AvailableUpdate?>(null) }
    var crashLogSnapshot by remember { mutableStateOf<String?>(null) }
    var logout by rememberSaveable { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            runCatching {
                val jsonText = SettingsBackupManager.exportToJson(context)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonText.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入所选文件")
                }
            }.onSuccess {
                Toast.makeText(context, "配置备份已导出（不含账号 Cookie 与私密地址）", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "导出失败：${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("无法读取所选文件")
                }
                SettingsBackupManager.restoreFromJson(context, raw).getOrThrow()
            }.onSuccess { summary ->
                Toast.makeText(
                    context,
                    "已恢复：屏蔽歌 ${summary.dislikedTracksCount} / 歌手 ${summary.dislikedArtistsCount} / 偏移 ${summary.lyricOffsetsCount} / 换源 ${summary.customSourcesCount}",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(context, "导入失败：${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportCrashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val text = crashLogSnapshot ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入文件")
                }
            }.onSuccess {
                Toast.makeText(context, "崩溃日志已导出", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "导出失败：${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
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
            title = "B 站公开音频流兜底",
            subtitle = "网易云无版权或仅 30 秒试听时，自动匹配 B 站公开音频流播放",
            imageVector = Cloud,
            trailingContent = {
                Switch(
                    checked = biliAudioFallback,
                    onCheckedChange = { biliAudioFallback = it }
                )
                Spacer(Modifier.width(12.dp))
            },
            onClick = { biliAudioFallback = !biliAudioFallback }
        ),
        SettingItemData(
            title = stringResource(R.string.unblock_server),
            subtitle = unblockBaseUrl.ifBlank { "未配置（留空不启用）" },
            imageVector = Dns,
            onClick = { showUnblockUrlDialog = true }
        ),
        SettingItemData(
            title = "导出配置备份",
            subtitle = "JSON 导出屏蔽列表、外观与播放偏好（不含账号 Cookie）",
            imageVector = Icons.Outlined.Share,
            onClick = { exportBackupLauncher.launch("snowflake-backup.json") }
        ),
        SettingItemData(
            title = "导入配置恢复",
            subtitle = "从本地 JSON 备份文件恢复偏好与屏蔽列表",
            imageVector = LibraryAdd,
            onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/plain")) }
        ),
        SettingItemData(
            title = "检查更新",
            subtitle = if (isCheckingUpdate) {
                "正在检查 GitHub Releases..."
            } else {
                "当前版本 v${AppUpdateManager.currentVersionName(context)}"
            },
            imageVector = Github,
            onClick = {
                if (isCheckingUpdate) return@SettingItemData
                isCheckingUpdate = true
                coroutineScope.launch {
                    AppUpdateManager.checkForUpdate(context, silent = false)
                        .onSuccess { update ->
                            if (update != null) {
                                availableUpdate = update
                            } else {
                                Toast.makeText(context, "当前已是最新版本", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "检查更新失败", Toast.LENGTH_SHORT).show()
                        }
                    isCheckingUpdate = false
                }
            }
        ),
        SettingItemData(
            title = "启动时静默检查更新",
            subtitle = "每日最多自动检查 1 次新版本",
            imageVector = Icons.Outlined.Refresh,
            trailingContent = {
                Switch(
                    checked = autoCheckUpdate,
                    onCheckedChange = { autoCheckUpdate = it }
                )
                Spacer(Modifier.width(12.dp))
            },
            onClick = { autoCheckUpdate = !autoCheckUpdate }
        ),
        SettingItemData(
            title = "GitHub 下载加速前缀（可选）",
            subtitle = githubMirrorPrefix.ifBlank { "留空直连 GitHub" },
            imageVector = Dns,
            onClick = { showMirrorPrefixDialog = true }
        ),
        SettingItemData(
            title = "诊断与崩溃日志",
            subtitle = "查看、复制或导出最近一次崩溃堆栈",
            imageVector = Icons.Outlined.Info,
            onClick = {
                crashLogSnapshot = CrashLogStore.readLastCrash(context)
                showCrashLogDialog = true
            }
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
                        text = "Snowflake v1.3.0",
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
                        text = "Snowflake v1.3.0 遵循 GNU General Public License v3.0 (GPLv3)。",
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

    if (showMirrorPrefixDialog) {
        UrlEditDialog(
            title = "GitHub 下载加速前缀（可选）",
            currentUrl = githubMirrorPrefix,
            defaultUrl = "",
            placeholder = "可选：如 https://your-mirror.example/，留空直连 GitHub",
            onDismiss = { showMirrorPrefixDialog = false },
            onConfirm = { githubMirrorPrefix = it.trim() }
        )
    }

    availableUpdate?.let { update ->
        AppUpdateDialog(
            update = update,
            onDismiss = { availableUpdate = null }
        )
    }

    if (showCrashLogDialog) {
        AlertDialog(
            onDismissRequest = { showCrashLogDialog = false },
            title = { Text("诊断与崩溃日志") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val logText = crashLogSnapshot
                    if (logText.isNullOrBlank()) {
                        Text(
                            text = "运行良好，暂无崩溃记录",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Text(
                            text = logText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                val logText = crashLogSnapshot
                if (!logText.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Snowflake Crash Log", logText))
                                Toast.makeText(context, "已复制崩溃日志", Toast.LENGTH_SHORT).show()
                            }
                        ) { Text("复制") }
                        TextButton(
                            onClick = { exportCrashLauncher.launch("snowflake-crash.txt") }
                        ) { Text("导出文件") }
                    }
                } else {
                    TextButton(onClick = { showCrashLogDialog = false }) { Text("关闭") }
                }
            },
            dismissButton = {
                if (!crashLogSnapshot.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            CrashLogStore.clearLastCrash(context)
                            crashLogSnapshot = null
                            Toast.makeText(context, "已清除崩溃日志", Toast.LENGTH_SHORT).show()
                        }
                    ) { Text("清除") }
                }
            }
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
