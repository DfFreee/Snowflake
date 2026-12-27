package com.rcmiku.music.ui.screen

import com.rcmiku.music.data.CustomLyricFontSetState
import com.rcmiku.music.data.CustomLyricFontStore
import com.rcmiku.music.data.LyricFontSlot
import com.rcmiku.music.ui.components.ReleaseNotesDialog
import com.rcmiku.music.update.ReleaseNotesCatalog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import com.rcmiku.music.R
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.WallpaperZone
import com.rcmiku.music.appearance.rememberAdaptiveBareTextStyle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors
import com.rcmiku.music.ui.designsystem.SnowflakeActionButton
import com.rcmiku.music.ui.designsystem.SnowflakeSlider
import com.rcmiku.music.ui.designsystem.SnowflakeSwitch
import com.rcmiku.music.appearance.rememberAdaptiveGlassContentColors
import com.rcmiku.music.constants.SettingItemCorner
import com.rcmiku.music.constants.SettingItemHeight
import com.rcmiku.music.constants.SettingItemSubCorner
import com.rcmiku.music.constants.alwaysSkipPreviousKey
import com.rcmiku.music.constants.audioCacheMaxSizeKey
import com.rcmiku.music.constants.audioQualityKey
import com.rcmiku.music.constants.autoCheckUpdateKey
import com.rcmiku.music.constants.autoResumeAfterExternalAudioKey
import com.rcmiku.music.constants.autoSkipNextOnErrorKey
import com.rcmiku.music.constants.biliAudioFallbackKey
import com.rcmiku.music.constants.dynamicThemeColorKey
import com.rcmiku.music.constants.floatingLyricAlphaKey
import com.rcmiku.music.constants.floatingLyricBgAlphaKey
import com.rcmiku.music.constants.floatingLyricEnabledKey
import com.rcmiku.music.constants.floatingLyricFontSizeSpKey
import com.rcmiku.music.constants.floatingLyricLockedKey
import com.rcmiku.music.constants.floatingLyricShowTranslationKey
import com.rcmiku.music.constants.githubMirrorPrefixKey
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.constants.pauseOnOtherMediaAudioKey
import com.rcmiku.music.constants.systemLyricPushKey
import com.rcmiku.music.constants.themeSeedColorKey
import com.rcmiku.music.constants.unblockBaseUrlKey
import com.rcmiku.music.constants.use40DpIconKey
import com.rcmiku.music.data.DislikedTrackRepository
import com.rcmiku.music.data.SettingsBackupManager
import com.rcmiku.music.diagnostics.CrashLogStore
import com.rcmiku.music.island.DynamicIslandOverlayController
import com.rcmiku.music.island.FloatingLyricOverlayController
import com.rcmiku.music.playback.AudioCache
import com.rcmiku.music.playback.CacheLimitPolicy
import com.rcmiku.music.ui.components.AppUpdateDialog
import com.rcmiku.music.ui.components.CacheManagementDialog
import com.rcmiku.music.ui.components.Dialog
import com.rcmiku.music.ui.components.SongQualityDialog
import com.rcmiku.music.ui.components.ThemeSeedDialog
import com.rcmiku.music.ui.components.UrlEditDialog
import com.rcmiku.music.ui.components.formatCacheSize
import com.rcmiku.music.ui.glass.snowflakeGlass
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.Cloud
import com.rcmiku.music.ui.icons.Dns
import com.rcmiku.music.ui.icons.Github
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.HeartBroken
import com.rcmiku.music.ui.icons.LibraryAdd
import com.rcmiku.music.ui.icons.Login
import com.rcmiku.music.ui.icons.Logout
import com.rcmiku.music.ui.icons.PlayPause
import com.rcmiku.music.ui.icons.SkipNext
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.ui.navigation.LocalBottomContentPadding
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.ui.theme.AppThemeSeed
import com.rcmiku.music.update.AppUpdateManager
import com.rcmiku.music.update.AvailableUpdate
import com.rcmiku.music.utils.getItemShape
import com.rcmiku.music.utils.rememberEnumPreference
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.player.SongLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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
    var systemLyricPush by rememberPreference(systemLyricPushKey, false)
    var floatingLyricEnabled by rememberPreference(floatingLyricEnabledKey, false)
    var floatingLyricFontSize by rememberPreference(floatingLyricFontSizeSpKey, 16f)
    var floatingLyricAlpha by rememberPreference(floatingLyricAlphaKey, 0.92f)
    var floatingLyricBgAlpha by rememberPreference(floatingLyricBgAlphaKey, 0.0f)
    var floatingLyricShowTrans by rememberPreference(floatingLyricShowTranslationKey, true)
    var floatingLyricLocked by rememberPreference(floatingLyricLockedKey, false)
    var pauseOnOtherMediaAudio by rememberPreference(pauseOnOtherMediaAudioKey, true)
    var autoResumeAfterExternalAudio by rememberPreference(autoResumeAfterExternalAudioKey, true)
    var audioCacheMaxSize by rememberPreference(
        audioCacheMaxSizeKey,
        AudioCache.DEFAULT_MAX_SIZE_BYTES,
    )
    var audioCacheSpace by remember { mutableStateOf(0L) }
    var availableStorageBytes by remember { mutableStateOf<Long?>(null) }

    val appearance by remember { AppearanceRepository.observe(context) }
        .collectAsState(initial = AppearanceSettings())
    var canOverlay by remember { mutableStateOf(DynamicIslandOverlayController.canDrawOverlays(context)) }
    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        canOverlay = DynamicIslandOverlayController.canDrawOverlays(context)
        DynamicIslandOverlayController.onSettingsOrPermissionChanged(context)
        FloatingLyricOverlayController.onSettingsOrPermissionChanged(context)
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
    var showReleaseNotesDialog by remember { mutableStateOf(false) }
    val customLyricFontSet by remember { CustomLyricFontStore.observeFontSet(context) }
        .collectAsState(initial = CustomLyricFontSetState())
    var pendingImportFontSlot by remember { mutableStateOf(LyricFontSlot.GENERAL_CJK) }
    val importLyricFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val targetSlot = pendingImportFontSlot
        coroutineScope.launch {
            CustomLyricFontStore.importFromUri(context, uri, targetSlot)
                .onSuccess { state ->
                    Toast.makeText(
                        context,
                        "已导入「${targetSlot.label}」字体：${state.displayName}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: "导入字体失败", Toast.LENGTH_SHORT).show()
                }
        }
    }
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
                Toast.makeText(context, "备份已导出（不含账号密码或私密地址）", Toast.LENGTH_SHORT).show()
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
                    "已还原：屏蔽歌 ${summary.dislikedTracksCount} / 歌手 ${summary.dislikedArtistsCount} / 校准 ${summary.lyricOffsetsCount} / 换源 ${summary.customSourcesCount}",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(context, "恢复失败：${err.message}", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(context, "日志已导出", Toast.LENGTH_SHORT).show()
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
    val themeSubtitle = when {
        useDynamicThemeColor && dynamicColorAvailable -> "跟随系统取色"
        useDynamicThemeColor -> "跟随系统取色（当前设备不支持）"
        else -> "当前颜色：${themeSeed.label}"
    }

    suspend fun refreshCacheSpace() {
        val (used, free) = withContext(Dispatchers.IO) {
            AudioCache.cacheSpace(context.applicationContext) to
                CacheLimitPolicy.queryAvailableStorageBytes(context.applicationContext.cacheDir)
        }
        audioCacheSpace = used
        availableStorageBytes = free
    }

    LaunchedEffect(Unit) {
        refreshCacheSpace()
    }

    // 1. 界面外观
    val appearanceItems = listOf(
        SettingItemData(
            title = "外观风格、壁纸与小组件",
            subtitle = "切换 Material 3 / 液态玻璃、壁纸、小组件与图标",
            imageVector = GraphicEq,
            onClick = { navController.navigate(Screen.Appearance.route) }
        ),
        SettingItemData(
            title = "界面主题颜色",
            subtitle = themeSubtitle,
            imageVector = GraphicEq,
            onClick = { showThemeSeedDialog = true }
        )
    )

    // 3. 播放与音源
    val playbackItems = listOf(
        SettingItemData(
            title = "默认播放音质",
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
            title = "无版权自动切 B 站播放",
            subtitle = "网易云灰歌或仅 30 秒试听时，自动匹配 B 站音源",
            imageVector = Cloud,
            trailingContent = {
                SnowflakeSwitch(checked = biliAudioFallback, onCheckedChange = { biliAudioFallback = it })
                Spacer(Modifier.width(12.dp))
            },
            onClick = { biliAudioFallback = !biliAudioFallback }
        ),
        SettingItemData(
            title = "自定义解灰接口（高级）",
            subtitle = unblockBaseUrl.ifBlank { "懂折腾可填自建解灰地址，默认留空不用管" },
            imageVector = Dns,
            onClick = { showUnblockUrlDialog = true }
        ),
        SettingItemData(
            title = "点“上一首”直接切歌",
            subtitle = "关闭后，播超 3 秒点上一首会先回到本曲开头",
            imageVector = SkipPreviousFill,
            trailingContent = {
                SnowflakeSwitch(checked = alwaysSkipPrevious, onCheckedChange = { alwaysSkipPrevious = it })
                Spacer(Modifier.width(12.dp))
            },
            onClick = { alwaysSkipPrevious = !alwaysSkipPrevious }
        ),
        SettingItemData(
            title = "播放失败自动切下一首",
            subtitle = "单曲加载失败时自动跳播队列里的下一首",
            imageVector = SkipNext,
            trailingContent = {
                SnowflakeSwitch(checked = autoSkipNextOnError, onCheckedChange = { autoSkipNextOnError = it })
                Spacer(Modifier.width(12.dp))
            },
            onClick = { autoSkipNextOnError = !autoSkipNextOnError }
        ),
        SettingItemData(
            title = "其他软件播放视频/音频时自动暂停",
            subtitle = "刷 B 站、抖音、Telegram 等软件出声时礼貌暂停，不互相叠音",
            imageVector = PlayPause,
            trailingContent = {
                SnowflakeSwitch(checked = pauseOnOtherMediaAudio, onCheckedChange = { pauseOnOtherMediaAudio = it })
                Spacer(Modifier.width(12.dp))
            },
            onClick = { pauseOnOtherMediaAudio = !pauseOnOtherMediaAudio }
        ),
        SettingItemData(
            title = "外部播完自动恢复播放",
            subtitle = "仅在听歌中被打断时生效；看视频前手动暂停绝不自动续播",
            imageVector = PlayPause,
            enabled = pauseOnOtherMediaAudio,
            trailingContent = {
                SnowflakeSwitch(
                    checked = autoResumeAfterExternalAudio,
                    enabled = pauseOnOtherMediaAudio,
                    onCheckedChange = { autoResumeAfterExternalAudio = it }
                )
                Spacer(Modifier.width(12.dp))
            },
            onClick = if (pauseOnOtherMediaAudio) {
                { autoResumeAfterExternalAudio = !autoResumeAfterExternalAudio }
            } else null
        ),
        SettingItemData(
            title = "通知栏按钮缩小适配",
            subtitle = "解决小米澎湃 OS 通知栏按钮显示过大的问题",
            imageVector = PlayPause,
            trailingContent = {
                SnowflakeSwitch(checked = use40DpIcon, onCheckedChange = { use40DpIcon = it })
                Spacer(Modifier.width(12.dp))
            },
            onClick = { use40DpIcon = !use40DpIcon }
        ),
        SettingItemData(
            title = "打开系统音效 / 均衡器",
            subtitle = "跳转调用手机自带的杜比音效或均衡器",
            imageVector = AudioLines,
            onClick = {
                val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                }
                val launched = runCatching { context.startActivity(intent) }.isSuccess
                if (!launched) {
                    Toast.makeText(context, "当前设备未提供系统音效面板", Toast.LENGTH_SHORT).show()
                }
            }
        ),
        SettingItemData(
            title = "已屏蔽的歌曲和歌手",
            subtitle = if (dislikedTracks.isEmpty() && dislikedArtists.isEmpty()) {
                "查看或恢复点过“碎心不感兴趣”的曲目与歌手"
            } else {
                "已屏蔽 ${dislikedTracks.size} 首歌 · ${dislikedArtists.size} 位歌手"
            },
            imageVector = HeartBroken,
            onClick = { navController.navigate(Screen.DislikedTracks.route) }
        )
    )

    // 4. 账号与存储
    val accountStorageItems = listOf(
        SettingItemData(
            title = "网易云账号",
            subtitle = if (ncmCookie.isNotEmpty()) {
                "已登录网易云，点击退出当前账号"
            } else {
                "点击扫码、网页或 Cookie 登录"
            },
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
            title = "歌曲缓存与清理",
            subtitle = "已用 ${formatCacheSize(audioCacheSpace)} / 上限 ${formatCacheSize(audioCacheMaxSize)}，点击调整上限或一键清理",
            imageVector = AudioLines,
            onClick = {
                showCacheDialog = true
                coroutineScope.launch { refreshCacheSpace() }
            }
        )
    )

    // 5. 备份与排错
    val backupItems = listOf(
        SettingItemData(
            title = "导出设置与收藏备份",
            subtitle = "保存为本地文件（含设置、屏蔽、B站收藏与听歌统计，不含账号密码）",
            imageVector = Icons.Outlined.Share,
            onClick = { exportBackupLauncher.launch("snowflake-backup.json") }
        ),
        SettingItemData(
            title = "从备份文件恢复",
            subtitle = "选择之前导出的备份文件一键还原",
            imageVector = LibraryAdd,
            onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/plain")) }
        ),
        SettingItemData(
            title = "闪退日志（反馈问题用）",
            subtitle = "软件意外闪退后可在这里复制日志发给作者排查",
            imageVector = Icons.Outlined.Info,
            onClick = {
                crashLogSnapshot = CrashLogStore.readLastCrash(context)
                showCrashLogDialog = true
            }
        )
    )

    // 6. 更新与关于
    val updateItems = listOf(
        SettingItemData(
            title = "检查新版本",
            subtitle = if (isCheckingUpdate) {
                "正在检查 GitHub 最新版..."
            } else {
                "当前版本 v${AppUpdateManager.currentVersionName(context)}，点击检查 GitHub 最新版"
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
            title = "本版更新内容（v${ReleaseNotesCatalog.CURRENT_VERSION_NAME}）",
            subtitle = "点击回看本版本的主要更新亮点",
            imageVector = Icons.Outlined.Info,
            onClick = { showReleaseNotesDialog = true }
        ),
        SettingItemData(
            title = "启动时自动检查更新",
            subtitle = "每天最多自动检查一次",
            imageVector = Icons.Outlined.Refresh,
            trailingContent = {
                SnowflakeSwitch(checked = autoCheckUpdate, onCheckedChange = { autoCheckUpdate = it })
                Spacer(Modifier.width(12.dp))
            },
            onClick = { autoCheckUpdate = !autoCheckUpdate }
        ),
        SettingItemData(
            title = "更新下载加速代理（可选）",
            subtitle = githubMirrorPrefix.ifBlank { "下载更新很慢时可填代理地址，留空则直连" },
            imageVector = Dns,
            onClick = { showMirrorPrefixDialog = true }
        ),
        SettingItemData(
            title = "项目主页（GitHub）",
            subtitle = "github.com/DfFreee/Snowflake · 查看源码与反馈问题",
            imageVector = Github,
            onClick = {
                val intent = Intent(
                    Intent.ACTION_VIEW,
                    "https://github.com/DfFreee/Snowflake".toUri()
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                val ok = runCatching { context.startActivity(intent) }.isSuccess
                if (!ok) {
                    Toast.makeText(context, "未找到可用的浏览器应用", Toast.LENGTH_SHORT).show()
                }
            }
        )
    )

    val bottomContentPadding = LocalBottomContentPadding.current
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = rememberAdaptiveTopAppBarColors(),
                title = { AdaptiveTopAppBarTitle(stringResource(R.string.settings)) },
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
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(
                top = 4.dp,
                bottom = bottomContentPadding
            )
        ) {
            // 1. 界面外观
            item { SectionHeader("界面外观") }
            itemsIndexed(appearanceItems) { index, item ->
                SettingCard(
                    title = item.title,
                    description = item.subtitle,
                    shape = getItemShape(appearanceItems.getOrNull(index - 1), appearanceItems.getOrNull(index + 1), SettingItemCorner, SettingItemSubCorner),
                    imageVector = item.imageVector,
                    onClick = item.onClick,
                    trailingContent = item.trailingContent
                )
            }

            // 2. 灵动岛与歌词
            item { SectionHeader("灵动岛与歌词") }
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
                                Text("顶部灵动岛弹窗", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (canOverlay) {
                                        "切歌或识曲时在屏幕顶部弹出提醒，4 秒后自动收起"
                                    } else {
                                        "需先开启“显示在其他应用上层”权限"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SnowflakeSwitch(
                                checked = appearance.globalIslandEnabled,
                                onCheckedChange = { checked ->
                                    coroutineScope.launch {
                                        AppearanceRepository.update(context) { it.copy(globalIslandEnabled = checked) }
                                        DynamicIslandOverlayController.onSettingsOrPermissionChanged(context)
                                    }
                                }
                            )
                        }

                        if (!canOverlay) {
                            SnowflakeActionButton(
                                onClick = openOverlaySettings,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("前往开启悬浮窗权限") }
                        } else {
                            Text(
                                text = "查看系统悬浮窗权限设置",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable(onClick = openOverlaySettings).padding(vertical = 2.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = appearance.globalIslandEnabled,
                            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "vivo 原子岛 / OPPO 流体云等系统对第三方应用有厂商白名单限制，未 Root 手机建议开启本弹窗替代。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("横屏时隐藏灵动岛", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = "看视频、打游戏横屏时不弹出",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    SnowflakeSwitch(
                                        checked = appearance.islandHideInLandscape,
                                        onCheckedChange = { checked ->
                                            coroutineScope.launch {
                                                AppearanceRepository.update(context) { it.copy(islandHideInLandscape = checked) }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("桌面悬浮歌词", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "在其他应用上方显示悬浮歌词，可拖动、调大小、防误触锁定",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SnowflakeSwitch(
                                checked = floatingLyricEnabled,
                                onCheckedChange = { checked ->
                                    floatingLyricEnabled = checked
                                    FloatingLyricOverlayController.onSettingsOrPermissionChanged(context)
                                    if (checked && !canOverlay) {
                                        openOverlaySettings()
                                    }
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = floatingLyricEnabled,
                            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("歌词字号", style = MaterialTheme.typography.bodySmall)
                                    Text("${floatingLyricFontSize.roundToInt()} sp", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                }
                                SnowflakeSlider(
                                    value = floatingLyricFontSize.coerceIn(12f, 26f),
                                    onValueChange = { floatingLyricFontSize = it },
                                    valueRange = 12f..26f
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("文字不透明度", style = MaterialTheme.typography.bodySmall)
                                    Text("${(floatingLyricAlpha * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                }
                                SnowflakeSlider(
                                    value = floatingLyricAlpha.coerceIn(0.4f, 1.0f),
                                    onValueChange = { floatingLyricAlpha = it },
                                    valueRange = 0.4f..1.0f
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("背景底色浓度（默认 0% 无底框）", style = MaterialTheme.typography.bodySmall)
                                    Text("${(floatingLyricBgAlpha * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                }
                                SnowflakeSlider(
                                    value = floatingLyricBgAlpha.coerceIn(0.0f, 0.80f),
                                    onValueChange = { floatingLyricBgAlpha = it },
                                    valueRange = 0.0f..0.80f
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("同时显示翻译", style = MaterialTheme.typography.bodySmall)
                                    SnowflakeSwitch(checked = floatingLyricShowTrans, onCheckedChange = { floatingLyricShowTrans = it })
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("锁定悬浮歌词（防误触穿透）", style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            text = "开启后点击可直接穿透到下层应用，可随时在此解锁",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    SnowflakeSwitch(checked = floatingLyricLocked, onCheckedChange = { floatingLyricLocked = it })
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("推送歌词给系统岛 / 状态栏", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "兼容 SuperLyric 等玩机模块（未装模块开着也没影响）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SnowflakeSwitch(checked = systemLyricPush, onCheckedChange = { systemLyricPush = it })
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column {
                                Text("自定义歌词字体（分语种）", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "支持 .ttf / .otf / .ttc（单文件 ≤ 30 MB），全屏/悬浮/灵动岛同步生效",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LyricFontSlot.entries.forEach { slot ->
                                val slotState = customLyricFontSet.slotState(slot)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(slot.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = if (slotState.isCustom) slotState.displayName else "系统默认 · ${slot.hint}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = {
                                            pendingImportFontSlot = slot
                                            importLyricFontLauncher.launch(CustomLyricFontStore.SAF_MIME_TYPES)
                                        }) {
                                            Text(if (slotState.isCustom) "更换" else "导入")
                                        }
                                        if (slotState.isCustom) {
                                            TextButton(onClick = {
                                                coroutineScope.launch {
                                                    CustomLyricFontStore.clear(context, slot)
                                                    Toast.makeText(context, "已恢复「${slot.label}」默认字体", Toast.LENGTH_SHORT).show()
                                                }
                                            }) { Text("恢复") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. 播放与音源
            item { SectionHeader("播放与音源") }
            itemsIndexed(playbackItems) { index, item ->
                SettingCard(
                    title = item.title,
                    description = item.subtitle,
                    shape = getItemShape(playbackItems.getOrNull(index - 1), playbackItems.getOrNull(index + 1), SettingItemCorner, SettingItemSubCorner),
                    imageVector = item.imageVector,
                    enabled = item.enabled,
                    onClick = item.onClick,
                    trailingContent = item.trailingContent
                )
            }

            // 4. 账号与存储
            item { SectionHeader("账号与存储") }
            itemsIndexed(accountStorageItems) { index, item ->
                SettingCard(
                    title = item.title,
                    description = item.subtitle,
                    shape = getItemShape(accountStorageItems.getOrNull(index - 1), accountStorageItems.getOrNull(index + 1), SettingItemCorner, SettingItemSubCorner),
                    imageVector = item.imageVector,
                    onClick = item.onClick,
                    trailingContent = item.trailingContent
                )
            }

            // 5. 备份与排错
            item { SectionHeader("备份与排错") }
            itemsIndexed(backupItems) { index, item ->
                SettingCard(
                    title = item.title,
                    description = item.subtitle,
                    shape = getItemShape(backupItems.getOrNull(index - 1), backupItems.getOrNull(index + 1), SettingItemCorner, SettingItemSubCorner),
                    imageVector = item.imageVector,
                    onClick = item.onClick,
                    trailingContent = item.trailingContent
                )
            }

            // 6. 更新与关于
            item { SectionHeader("更新与关于") }
            itemsIndexed(updateItems) { index, item ->
                SettingCard(
                    title = item.title,
                    description = item.subtitle,
                    shape = getItemShape(updateItems.getOrNull(index - 1), updateItems.getOrNull(index + 1), SettingItemCorner, SettingItemSubCorner),
                    imageVector = item.imageVector,
                    onClick = item.onClick,
                    trailingContent = item.trailingContent
                )
            }

            item {
                val bareStyle = rememberAdaptiveBareTextStyle(WallpaperZone.BOTTOM)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 16.dp)
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Snowflake v1.5.2（点此查看开源声明）",
                        style = MaterialTheme.typography.labelSmall.let { base ->
                            if (bareStyle != null) base.copy(shadow = bareStyle.shadow) else base
                        },
                        color = bareStyle?.color ?: MaterialTheme.colorScheme.onSurfaceVariant,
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
            title = { Text("开源声明") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Snowflake v1.5.2 遵循 GNU General Public License v3.0 (GPLv3)。",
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
                TextButton(onClick = { showLicenseDialog = false }) { Text(stringResource(R.string.done)) }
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
            onDynamicColorChange = {
                useDynamicThemeColor = it
                com.rcmiku.music.widget.SnowflakeWidgetUpdater.pushWithThemeOverride(
                    context = context,
                    useDynamicColor = it
                )
            },
            onSeedSelected = {
                themeSeed = it
                com.rcmiku.music.widget.SnowflakeWidgetUpdater.pushWithThemeOverride(
                    context = context,
                    themeSeedArgb = it.seedColor.toArgb()
                )
            }
        )
    }

    if (showCacheDialog) {
        CacheManagementDialog(
            cacheSpaceBytes = audioCacheSpace,
            currentMaxBytes = audioCacheMaxSize,
            availableStorageBytes = availableStorageBytes,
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
            dialogTitle = "退出当前网易云账号",
        )
    }

    if (showUnblockUrlDialog) {
        UrlEditDialog(
            title = "自定义解灰接口（高级）",
            currentUrl = unblockBaseUrl,
            defaultUrl = "",
            placeholder = "懂折腾可填 https:// 自建解灰地址，默认留空",
            requireHttps = true,
            onDismiss = { showUnblockUrlDialog = false },
            onConfirm = { unblockBaseUrl = it }
        )
    }

    if (showMirrorPrefixDialog) {
        UrlEditDialog(
            title = "更新下载加速代理（可选）",
            currentUrl = githubMirrorPrefix,
            defaultUrl = "",
            placeholder = "例如 https://your-mirror.example/，留空则直连",
            requireHttps = true,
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

    if (showReleaseNotesDialog) {
        ReleaseNotesDialog(
            entry = ReleaseNotesCatalog.currentNotes,
            onDismiss = { showReleaseNotesDialog = false }
        )
    }

    if (showCrashLogDialog) {
        AlertDialog(
            onDismissRequest = { showCrashLogDialog = false },
            title = { Text("闪退日志") },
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
                        Text("运行良好，暂无闪退记录", style = MaterialTheme.typography.bodyMedium)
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
                                Toast.makeText(context, "已复制日志", Toast.LENGTH_SHORT).show()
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
                            Toast.makeText(context, "已清除日志", Toast.LENGTH_SHORT).show()
                        }
                    ) { Text("清除") }
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    val bareStyle = rememberAdaptiveBareTextStyle(WallpaperZone.MID)
    Text(
        text = title,
        modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleSmall.let { base ->
            if (bareStyle != null) base.copy(shadow = bareStyle.shadow) else base
        },
        fontWeight = FontWeight.SemiBold,
        color = bareStyle?.color ?: MaterialTheme.colorScheme.primary
    )
}

@Composable
fun SettingCard(
    title: String,
    description: String? = null,
    imageVector: ImageVector,
    shape: Shape,
    enabled: Boolean = true,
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
            enabled = enabled,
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
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null
) {
    val cardColors = rememberAdaptiveGlassContentColors(WallpaperZone.MID)
    val contentAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SettingItemHeight)
            .combinedClickable(
                enabled = enabled && onClick != null,
                onClick = { onClick?.invoke() }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            imageVector = imageVector,
            contentDescription = null,
            colorFilter = ColorFilter.tint(
                (if (cardColors.isLightOnDark) Color(0xFFAAD8FF) else MaterialTheme.colorScheme.primary)
                    .copy(alpha = contentAlpha)
            ),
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
                color = cardColors.primaryContent.copy(alpha = contentAlpha),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.titleSmall,
                    color = cardColors.secondaryContent.copy(alpha = contentAlpha)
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
    val enabled: Boolean = true,
    val onClick: (() -> Unit)? = null,
    val trailingContent: @Composable (() -> Unit)? = null
)
