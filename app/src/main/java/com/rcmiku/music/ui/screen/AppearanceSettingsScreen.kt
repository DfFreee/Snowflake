package com.rcmiku.music.ui.screen

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.appearance.GlassStyle
import com.rcmiku.music.appearance.WallpaperReadability
import com.rcmiku.music.appearance.WallpaperRepository
import com.rcmiku.music.island.LiveIslandNotificationController
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import com.rcmiku.music.ui.glass.LocalArtworkAccentColor
import com.rcmiku.music.ui.glass.LocalHazeState
import com.rcmiku.music.ui.glass.SnowflakeBackdropLayer
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.GraphicEq
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsScreen(
    navController: NavHostController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by AppearanceRepository.observe(context).collectAsState(initial = AppearanceSettings())
    val playerState = LocalPlayerState.current
    val artworkUri = playerState?.mediaMetadata?.artworkUri?.toString()
    val accentColor = LocalArtworkAccentColor.current
    val isDark = isSystemInDarkTheme()
    val isAndroid16 = LiveIslandNotificationController.isAndroid16Supported()
    val canPromote = if (isAndroid16) LiveIslandNotificationController.canPostPromoted(context) else false

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WallpaperRepository.saveCustomWallpaper(context, uri)
                    .onSuccess {
                        Toast.makeText(context, "已应用自定义背景图", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, "读取图片失败：${err.message}", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(stringResource(R.string.appearance_studio)) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            AppearanceRepository.resetVisualDefaults(context)
                            Toast.makeText(context, "已恢复推荐视觉参数", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.reset_default)
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live miniature preview card
            item {
                val previewHaze = remember { HazeState() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    SnowflakeBackdropLayer(
                        settings = settings,
                        hazeState = previewHaze,
                        accentColor = accentColor,
                        artworkUri = artworkUri,
                        modifier = Modifier.fillMaxSize()
                    )
                    CompositionLocalProvider(
                        LocalHazeState provides previewHaze,
                        LocalAppearanceSettings provides settings
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            SnowflakeGlassSurface(
                                shape = RoundedCornerShape(50),
                                opacityOverride = (settings.glassOpacity + 0.08f).coerceAtMost(0.75f)
                            ) {
                                Text(
                                    text = "Snowflake · ${settings.glassStyle.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }

                            SnowflakeGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playerState?.mediaMetadata?.title?.toString()
                                                ?.ifBlank { "雪落轻盈 · 实时预览" } ?: "雪落轻盈 · 实时预览",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "模糊 ${settings.blurRadiusDp.roundToInt()}dp · 透度 ${(settings.glassOpacity * 100).roundToInt()}%",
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

            // Backdrop mode card
            item {
                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "背景模式",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val modes = BackdropMode.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            modes.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = settings.backdropMode == mode,
                                    onClick = {
                                        scope.launch {
                                            AppearanceRepository.update(context) {
                                                it.copy(backdropMode = mode)
                                            }
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                                    label = { Text(mode.label, maxLines = 1) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (settings.hasCustomWallpaper) "更换背景图片" else "选择背景图片")
                            }
                            if (settings.hasCustomWallpaper) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            WallpaperRepository.clearCustomWallpaper(context)
                                            Toast.makeText(context, "已清除自定义图片", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("清除")
                                }
                            }
                        }

                        if (settings.hasCustomWallpaper && settings.backdropMode == BackdropMode.CUSTOM_IMAGE) {
                            LabeledSlider(
                                label = "缩放比例",
                                valueLabel = String.format("%.2fx", settings.wallpaperScale),
                                value = settings.wallpaperScale,
                                range = AppearanceSettings.MIN_WALLPAPER_SCALE..AppearanceSettings.MAX_WALLPAPER_SCALE,
                                onValueChange = { v ->
                                    scope.launch {
                                        AppearanceRepository.update(context) { it.copy(wallpaperScale = v) }
                                    }
                                }
                            )
                            LabeledSlider(
                                label = "水平焦点",
                                valueLabel = "${(settings.wallpaperOffsetX * 100).roundToInt()}%",
                                value = settings.wallpaperOffsetX,
                                range = -1f..1f,
                                onValueChange = { v ->
                                    scope.launch {
                                        AppearanceRepository.update(context) { it.copy(wallpaperOffsetX = v) }
                                    }
                                }
                            )
                            LabeledSlider(
                                label = "垂直焦点",
                                valueLabel = "${(settings.wallpaperOffsetY * 100).roundToInt()}%",
                                value = settings.wallpaperOffsetY,
                                range = -1f..1f,
                                onValueChange = { v ->
                                    scope.launch {
                                        AppearanceRepository.update(context) { it.copy(wallpaperOffsetY = v) }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Glass style & parameters card
            item {
                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "玻璃材质",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val styles = GlassStyle.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            styles.forEachIndexed { index, style ->
                                SegmentedButton(
                                    selected = settings.glassStyle == style,
                                    onClick = {
                                        scope.launch {
                                            AppearanceRepository.update(context) {
                                                it.copy(glassStyle = style)
                                            }
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index, styles.size),
                                    label = { Text(style.label) }
                                )
                            }
                        }

                        LabeledSlider(
                            label = "背景模糊半径",
                            valueLabel = "${settings.blurRadiusDp.roundToInt()} dp",
                            value = settings.blurRadiusDp,
                            range = AppearanceSettings.MIN_BLUR_DP..AppearanceSettings.MAX_BLUR_DP,
                            onValueChange = { v ->
                                scope.launch {
                                    AppearanceRepository.update(context) { it.copy(blurRadiusDp = v) }
                                }
                            }
                        )

                        LabeledSlider(
                            label = "玻璃卡片底色浓度",
                            valueLabel = "${(settings.glassOpacity * 100).roundToInt()}%",
                            value = settings.glassOpacity,
                            range = AppearanceSettings.MIN_GLASS_OPACITY..AppearanceSettings.MAX_GLASS_OPACITY,
                            onValueChange = { v ->
                                scope.launch {
                                    AppearanceRepository.update(context) { it.copy(glassOpacity = v) }
                                }
                            }
                        )

                        val resolvedScrim = WallpaperReadability.resolveScrimAlpha(settings, isDark)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动可读性遮罩", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "当前遮罩 ${(resolvedScrim * 100).roundToInt()}%（亮度 ${(settings.wallpaperLuminance * 100).roundToInt()}%）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.manualScrimAlpha < 0f,
                                onCheckedChange = { auto ->
                                    scope.launch {
                                        AppearanceRepository.update(context) {
                                            it.copy(
                                                manualScrimAlpha = if (auto) {
                                                    AppearanceSettings.AUTO_SCRIM_SENTINEL
                                                } else {
                                                    resolvedScrim
                                                }
                                            )
                                        }
                                    }
                                }
                            )
                        }

                        if (settings.manualScrimAlpha >= 0f) {
                            LabeledSlider(
                                label = "手动蒙版浓度",
                                valueLabel = "${(settings.manualScrimAlpha * 100).roundToInt()}%",
                                value = settings.manualScrimAlpha,
                                range = 0f..0.75f,
                                onValueChange = { v ->
                                    scope.launch {
                                        AppearanceRepository.update(context) { it.copy(manualScrimAlpha = v) }
                                    }
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("跟随封面 / 壁纸动态取色", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "将采样主色柔化融入全局强调色",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.followArtworkColor,
                                onCheckedChange = { checked ->
                                    scope.launch {
                                        AppearanceRepository.update(context) {
                                            it.copy(followArtworkColor = checked)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Android 16 Live Island card
            item {
                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Android 16 实况灵动岛",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isAndroid16) {
                                        if (canPromote) "已获得系统实况通知晋升权限" else "需要开启系统「实况通知 / 实时更新」权限"
                                    } else {
                                        "当前系统低于 Android 16，仅启用 App 内灵动胶囊"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.liveIslandEnabled,
                                onCheckedChange = { checked ->
                                    scope.launch {
                                        AppearanceRepository.update(context) {
                                            it.copy(liveIslandEnabled = checked)
                                        }
                                        if (!checked) {
                                            LiveIslandNotificationController.dismiss(context)
                                        }
                                    }
                                }
                            )
                        }

                        if (isAndroid16 && !canPromote) {
                            FilledTonalButton(
                                onClick = { LiveIslandNotificationController.openPromotionSettings(context) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("前往系统开启实况通知")
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
