package com.rcmiku.music.ui.screen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.AppIconStyle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors
import com.rcmiku.music.appearance.AppIconSwitcher
import com.rcmiku.music.appearance.AppearanceRepository
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.appearance.GlassRenderMode
import com.rcmiku.music.appearance.GlassStyle
import com.rcmiku.music.appearance.PreblurredWallpaper
import com.rcmiku.music.appearance.WallpaperReadability
import com.rcmiku.music.appearance.WallpaperRepository
import com.rcmiku.music.appearance.WidgetBgCrop
import com.rcmiku.music.appearance.WidgetStyle
import com.rcmiku.music.widget.SnowflakeWidgetUpdater
import com.rcmiku.music.widget.WidgetBackgroundStore
import com.rcmiku.music.widget.WidgetImageCropMath
import com.rcmiku.music.widget.WidgetStyling
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.ui.designsystem.SnowflakeActionButton
import com.rcmiku.music.ui.designsystem.SnowflakeSecondaryButton
import com.rcmiku.music.ui.designsystem.SnowflakeSegmentedRow
import com.rcmiku.music.ui.designsystem.SnowflakeSlider
import com.rcmiku.music.ui.designsystem.SnowflakeSwitch
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import com.rcmiku.music.ui.glass.LocalEffectiveDarkTheme
import com.rcmiku.music.ui.glass.LocalUiStyleMode
import com.rcmiku.music.ui.glass.LocalArtworkAccentColor
import com.rcmiku.music.ui.glass.LocalHazeState
import com.rcmiku.music.ui.glass.LocalPreblurredGlassBackdrop
import com.rcmiku.music.ui.glass.PreblurredBackdropBounds
import com.rcmiku.music.ui.glass.PreblurredGlassBackdrop
import com.rcmiku.music.ui.glass.SnowflakeBackdropLayer
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.SkipNextFill
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.ui.navigation.Screen
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val isDark = LocalEffectiveDarkTheme.current
    val hasSource = remember(settings.customWallpaperVersion) {
        WallpaperRepository.hasSourceWallpaper(context)
    }

    // Debounced offline pre-blur regeneration when wallpaper or glass blur sliders change
    var pendingWallpaperBlurDp by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(pendingWallpaperBlurDp) {
        val target = pendingWallpaperBlurDp ?: return@LaunchedEffect
        delay(220L)
        if (settings.hasCustomWallpaper) {
            WallpaperRepository.regenerateWallpaperBlur(context, target)
            if (target > settings.glassBlurDp) {
                WallpaperRepository.regenerateGlassBlur(context, target, settings.glassBlurDp)
            }
        }
        pendingWallpaperBlurDp = null
    }

    var pendingGlassBlurDp by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(pendingGlassBlurDp) {
        val target = pendingGlassBlurDp ?: return@LaunchedEffect
        delay(220L)
        if (settings.hasCustomWallpaper) {
            WallpaperRepository.regenerateGlassBlur(context, settings.wallpaperBlurDp, target)
        }
        pendingGlassBlurDp = null
    }

    // Decoded bitmap for miniature window-aligned frosted glass preview
    var previewGlassBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(
        settings.backdropMode,
        settings.hasCustomWallpaper,
        settings.customGlassBlurVersion,
        settings.glassBlurDp,
        settings.glassRenderMode
    ) {
        if (settings.hasCustomWallpaper &&
            settings.backdropMode == BackdropMode.CUSTOM_IMAGE &&
            settings.glassRenderMode == GlassRenderMode.SMOOTH_PREBLURRED &&
            settings.glassBlurDp > 0.5f
        ) {
            previewGlassBitmap = withContext(Dispatchers.IO) {
                val f = WallpaperRepository.glassBlurredFile(context)
                if (f.isFile) {
                    runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
                } else null
            }
        } else {
            previewGlassBitmap = null
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WallpaperRepository.importSourceImage(context, uri)
                    .onSuccess {
                        navController.navigate(Screen.WallpaperCrop.route)
                    }
                    .onFailure { err ->
                        Toast.makeText(context, "读取图片失败：${err.message}", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    val bottomContentPadding = com.rcmiku.music.ui.navigation.LocalBottomContentPadding.current
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            TopAppBar(
                colors = rememberAdaptiveTopAppBarColors(),
                title = { AdaptiveTopAppBarTitle(stringResource(R.string.appearance_studio)) },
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
                            if (settings.hasCustomWallpaper) {
                                WallpaperRepository.regenerateAllBlurs(
                                    context = context,
                                    wallpaperBlurDp = AppearanceSettings.DEFAULT_WALLPAPER_BLUR_DP,
                                    glassBlurDp = AppearanceSettings.DEFAULT_GLASS_BLUR_DP
                                )
                            }
                            SnowflakeWidgetUpdater.pushLastSnapshot(context)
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
                .padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 10.dp,
                bottom = bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live miniature preview card
            item {
                val previewHaze = remember { HazeState() }
                val previewBounds = remember { PreblurredBackdropBounds() }
                val previewScrim = WallpaperReadability.resolveScrimAlpha(settings, isDark)
                val previewBackdrop = remember(
                    previewGlassBitmap,
                    previewBounds,
                    settings.wallpaperScale,
                    settings.wallpaperOffsetX,
                    settings.wallpaperOffsetY,
                    previewScrim,
                    isDark
                ) {
                    PreblurredGlassBackdrop(
                        bitmap = previewGlassBitmap,
                        bounds = previewBounds,
                        wallpaperScale = settings.wallpaperScale,
                        wallpaperOffsetX = settings.wallpaperOffsetX,
                        wallpaperOffsetY = settings.wallpaperOffsetY,
                        scrimAlpha = previewScrim,
                        isDark = isDark
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .onGloballyPositioned { coords ->
                            previewBounds.rootOffsetInWindow = coords.positionInWindow()
                            previewBounds.rootSize = coords.size
                        }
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
                        LocalAppearanceSettings provides settings,
                        LocalPreblurredGlassBackdrop provides previewBackdrop,
                        LocalUiStyleMode provides settings.uiStyleMode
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
                                val badgeText = if (settings.uiStyleMode == UiStyleMode.MATERIAL_3) {
                                    "${settings.uiStyleMode.label} · ${settings.backdropMode.label}"
                                } else {
                                    "${settings.uiStyleMode.label} · ${settings.glassStyle.label}"
                                }
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }

                            SnowflakeGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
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
                                                text = if (settings.uiStyleMode == UiStyleMode.MATERIAL_3) {
                                                    "原生圆润卡片 · 背景模糊 ${settings.wallpaperBlurDp.roundToInt()}dp"
                                                } else {
                                                    "背景 ${settings.wallpaperBlurDp.roundToInt()}dp · 卡片 ${settings.glassBlurDp.roundToInt()}dp · 不透明 ${(settings.glassOpacity * 100).roundToInt()}%"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    SnowflakeSlider(
                                        value = 0.62f,
                                        onValueChange = {},
                                        enabled = false,
                                        modifier = Modifier.height(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dual launcher app icon switcher card
            item {
                var selectedIcon by remember { mutableStateOf(AppIconSwitcher.getCurrentStyle(context)) }
                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "应用图标",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "点击切换桌面图标，无需重启应用",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppIconStyle.entries.forEach { style ->
                                val isSelected = selectedIcon == style
                                val previewRes = when (style) {
                                    AppIconStyle.DOODLE_CATGIRL -> R.drawable.icon_preview_doodle
                                    AppIconStyle.COLLAR_CATGIRL -> R.drawable.icon_preview_collar
                                    AppIconStyle.MINIMAL_SNOWFLAKE -> R.drawable.icon_preview_minimal
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                            },
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .clickable {
                                            if (selectedIcon != style) {
                                                if (AppIconSwitcher.switchTo(context, style)) {
                                                    selectedIcon = style
                                                    Toast.makeText(
                                                        context,
                                                        "已切换桌面图标，桌面约 1~2 秒自动刷新",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        "切换桌面图标失败，请稍后重试",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = previewRes),
                                        contentDescription = style.label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = style.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        Text(
                                            text = if (isSelected) "当前使用" else style.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Top core selector: UI Style Mode (Pure Material 3 vs Complete Liquid Glass)
            item {
                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "界面风格（全站统一）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = settings.uiStyleMode.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val uiStyles = UiStyleMode.entries
                        SnowflakeSegmentedRow(
                            items = uiStyles,
                            selectedIndex = uiStyles.indexOf(settings.uiStyleMode).coerceAtLeast(0),
                            onSelectedIndexChange = { idx ->
                                val mode = uiStyles[idx]
                                scope.launch {
                                    AppearanceRepository.update(context) {
                                        it.copy(uiStyleMode = mode)
                                    }
                                    SnowflakeWidgetUpdater.pushLastSnapshot(context)
                                }
                            },
                            label = { it.label }
                        )
                    }
                }
            }

            // Backdrop mode + interactive cropper entry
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
                            text = "页面背景来源",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val modes = BackdropMode.entries
                        SnowflakeSegmentedRow(
                            items = modes,
                            selectedIndex = modes.indexOf(settings.backdropMode).coerceAtLeast(0),
                            onSelectedIndexChange = { idx ->
                                val mode = modes[idx]
                                scope.launch {
                                    AppearanceRepository.update(context) {
                                        it.copy(backdropMode = mode)
                                    }
                                    SnowflakeWidgetUpdater.pushLastSnapshot(context)
                                }
                            },
                            label = { it.label }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SnowflakeActionButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (settings.hasCustomWallpaper) "更换图片" else "选择背景图片")
                            }
                            if (hasSource) {
                                SnowflakeSecondaryButton(
                                    onClick = { navController.navigate(Screen.WallpaperCrop.route) }
                                ) {
                                    Text("重新裁剪")
                                }
                            }
                            if (settings.hasCustomWallpaper) {
                                SnowflakeSecondaryButton(
                                    onClick = {
                                        scope.launch {
                                            WallpaperRepository.clearCustomWallpaper(context)
                                            SnowflakeWidgetUpdater.pushLastSnapshot(context)
                                            Toast.makeText(context, "已清除自定义图片", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "清除",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Glass & background tuning card (glass-specific controls auto-hide in MATERIAL_3 mode)
            item {
                SnowflakeGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (settings.uiStyleMode == UiStyleMode.LIQUID_GLASS) {
                            Text(
                                text = "毛玻璃效果模式",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val renderModes = GlassRenderMode.entries
                            SnowflakeSegmentedRow(
                                items = renderModes,
                                selectedIndex = renderModes.indexOf(settings.glassRenderMode).coerceAtLeast(0),
                                onSelectedIndexChange = { idx ->
                                    val mode = renderModes[idx]
                                    scope.launch {
                                        AppearanceRepository.update(context) {
                                            it.copy(glassRenderMode = mode)
                                        }
                                    }
                                },
                                label = { it.label }
                            )
                            Text(
                                text = if (settings.glassRenderMode == GlassRenderMode.REALTIME_HAZE) {
                                    "会跟着列表滚动实时模糊背景，质感更强但略耗电"
                                } else {
                                    "预模糊壁纸，120Hz 满帧且不额外耗电"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Text(
                                text = "卡片质感",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val styles = GlassStyle.entries
                            SnowflakeSegmentedRow(
                                items = styles,
                                selectedIndex = styles.indexOf(settings.glassStyle).coerceAtLeast(0),
                                onSelectedIndexChange = { idx ->
                                    val style = styles[idx]
                                    scope.launch {
                                        AppearanceRepository.update(context) {
                                            it.copy(glassStyle = style)
                                        }
                                    }
                                },
                                label = { it.label }
                            )
                        }

                        LabeledSlider(
                            label = "背景模糊度",
                            valueLabel = "${settings.wallpaperBlurDp.roundToInt()} dp",
                            value = settings.wallpaperBlurDp,
                            range = AppearanceSettings.MIN_BLUR_DP..AppearanceSettings.MAX_BLUR_DP,
                            onValueChange = { v ->
                                pendingWallpaperBlurDp = v
                                scope.launch {
                                    AppearanceRepository.update(context) { it.copy(wallpaperBlurDp = v) }
                                }
                            }
                        )

                        if (settings.uiStyleMode == UiStyleMode.LIQUID_GLASS) {
                            LabeledSlider(
                                label = "卡片模糊度",
                                valueLabel = "${settings.glassBlurDp.roundToInt()} dp",
                                value = settings.glassBlurDp,
                                range = AppearanceSettings.MIN_BLUR_DP..AppearanceSettings.MAX_BLUR_DP,
                                onValueChange = { v ->
                                    pendingGlassBlurDp = v
                                    scope.launch {
                                        AppearanceRepository.update(context) { it.copy(glassBlurDp = v) }
                                    }
                                }
                            )

                            LabeledSlider(
                                label = "卡片不透明度",
                                valueLabel = "${(settings.glassOpacity * 100).roundToInt()}%",
                                value = settings.glassOpacity,
                                range = AppearanceSettings.MIN_GLASS_OPACITY..AppearanceSettings.MAX_GLASS_OPACITY,
                                onValueChange = { v ->
                                    scope.launch {
                                        AppearanceRepository.update(context) { it.copy(glassOpacity = v) }
                                    }
                                }
                            )
                        }

                        val resolvedScrim = WallpaperReadability.resolveScrimAlpha(settings, isDark)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动压暗背景（防字看不清）", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "当前压暗 ${(resolvedScrim * 100).roundToInt()}%（壁纸亮度 ${(settings.wallpaperLuminance * 100).roundToInt()}%）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SnowflakeSwitch(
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
                                label = "手动背景压暗程度",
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
                                Text("列表文字加柔雾底托", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "背景壁纸较复杂时开启，给歌曲列表加上柔和半透明底色，让歌名和歌手名更清楚",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SnowflakeSwitch(
                                checked = settings.listTextReadabilityBackdrop,
                                onCheckedChange = { checked ->
                                    scope.launch {
                                        AppearanceRepository.update(context) {
                                            it.copy(listTextReadabilityBackdrop = checked)
                                        }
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
                                Text("按钮颜色跟随封面/壁纸", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "关闭后固定使用你在主题颜色里选的颜色",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SnowflakeSwitch(
                                checked = settings.followArtworkColor,
                                onCheckedChange = { checked ->
                                    scope.launch {
                                        AppearanceRepository.update(context) {
                                            it.copy(followArtworkColor = checked)
                                        }
                                        SnowflakeWidgetUpdater.pushLastSnapshot(context)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item {
                WidgetAppearanceCard(
                    settings = settings,
                    isDark = isDark,
                    accentColor = accentColor,
                    onOpenPickerToast = { msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                )
            }

            item {
                Spacer(
                    Modifier
                        .height(20.dp)
                        .navigationBarsPadding()
                )
            }
        }
    }
}

private enum class WidgetPreviewRatio(
    val label: String,
    val tierKey: String,
    val aspect: Float,
    val isSquare: Boolean,
    val isLarge: Boolean = false
) {
    CARD_4X2("4×2 卡片", "CARD_4X2", 2.0f, false),
    COMPACT_4X1("4×1 迷你条", "COMPACT_4X1", 4.0f, false),
    SQUARE_2X2("2×2 方形", "SQUARE_2X2", 1.0f, true),
    LARGE_4X3("4×3 大卡", "LARGE_4X3", 4f / 3f, false, isLarge = true)
}

@Composable
private fun WidgetAppearanceCard(
    settings: AppearanceSettings,
    isDark: Boolean,
    accentColor: Color,
    onOpenPickerToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var widgetBgRawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var widgetBgPreviewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var previewRatioIndex by remember { mutableIntStateOf(0) }
    val activeRatio = WidgetPreviewRatio.entries[previewRatioIndex.coerceIn(0, WidgetPreviewRatio.entries.lastIndex)]
    val initialCrop = settings.cropForTier(activeRatio.tierKey)
    var liveScale by remember(settings.widgetBgVersion, activeRatio.tierKey) { mutableFloatStateOf(initialCrop.scale) }
    var liveFocusX by remember(settings.widgetBgVersion, activeRatio.tierKey) { mutableFloatStateOf(initialCrop.focusX) }
    var liveFocusY by remember(settings.widgetBgVersion, activeRatio.tierKey) { mutableFloatStateOf(initialCrop.focusY) }
    var liveBlurDp by remember(settings.widgetBgVersion) { mutableFloatStateOf(settings.widgetBgBlurDp) }

    LaunchedEffect(activeRatio.tierKey, settings.widgetBgCrops, settings.widgetBgScale, settings.widgetBgFocusX, settings.widgetBgFocusY) {
        val c = settings.cropForTier(activeRatio.tierKey)
        liveScale = c.scale
        liveFocusX = c.focusX
        liveFocusY = c.focusY
    }
    LaunchedEffect(settings.widgetBgBlurDp) {
        liveBlurDp = settings.widgetBgBlurDp
    }

    LaunchedEffect(settings.widgetStyle, settings.hasCustomWidgetBg, settings.widgetBgVersion) {
        if (settings.hasCustomWidgetBg && settings.widgetStyle == WidgetStyle.CUSTOM_IMAGE) {
            widgetBgRawBitmap = withContext(Dispatchers.IO) {
                WidgetBackgroundStore.loadOriginalBitmap(context)
            }
        } else if (!settings.hasCustomWidgetBg) {
            widgetBgRawBitmap = null
            widgetBgPreviewBitmap = null
        }
    }

    LaunchedEffect(widgetBgRawBitmap, liveBlurDp) {
        val raw = widgetBgRawBitmap
        if (raw == null || raw.isRecycled) {
            widgetBgPreviewBitmap = null
            return@LaunchedEffect
        }
        val blurRadius = WidgetImageCropMath.blurRadiusForDownsampled(liveBlurDp)
        widgetBgPreviewBitmap = if (blurRadius <= 0) {
            raw.asImageBitmap()
        } else {
            withContext(Dispatchers.Default) {
                val dims = PreblurredWallpaper.computeDownsampledSize(raw.width, raw.height, maxEdge = 160)
                val w = dims.width.coerceAtLeast(16)
                val h = dims.height.coerceAtLeast(16)
                val scaled = Bitmap.createScaledBitmap(raw, w, h, true)
                val px = IntArray(w * h)
                scaled.getPixels(px, 0, w, 0, 0, w, h)
                if (scaled !== raw && !scaled.isRecycled) scaled.recycle()
                val blurred = PreblurredWallpaper.boxBlurArgb(px, w, h, radius = blurRadius, passes = 3)
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                out.setPixels(blurred, 0, w, 0, 0, w, h)
                out.asImageBitmap()
            }
        }
    }

    val widgetBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WidgetBackgroundStore.importAndSave(context, uri)
                    .onSuccess {
                        SnowflakeWidgetUpdater.invalidateCustomBgCache()
                        SnowflakeWidgetUpdater.pushLastSnapshot(context)
                        onOpenPickerToast("已设置小组件背景，可拖动或缩放调整构图")
                    }
                    .onFailure { err ->
                        onOpenPickerToast(err.message ?: "无法读取所选图片")
                    }
            }
        }
    }

    var pendingTransformSave by remember { mutableStateOf<Pair<String, WidgetBgCrop>?>(null) }
    LaunchedEffect(pendingTransformSave) {
        val pending = pendingTransformSave ?: return@LaunchedEffect
        delay(120L)
        AppearanceRepository.update(context) {
            it.withTierCrop(pending.first, pending.second)
        }
        pendingTransformSave = null
    }

    var pendingBlurSave by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(pendingBlurSave) {
        val pending = pendingBlurSave ?: return@LaunchedEffect
        delay(120L)
        AppearanceRepository.update(context) {
            it.copy(widgetBgBlurDp = pending)
        }
        SnowflakeWidgetUpdater.refreshCustomBgBlur(context, pending)
        pendingBlurSave = null
    }

    val persistTransform: (String, Float, Float, Float) -> Unit = { tierKey, scale, fx, fy ->
        val crop = WidgetBgCrop(
            scale = WidgetImageCropMath.clampZoom(scale),
            focusX = WidgetImageCropMath.clampFocus(fx),
            focusY = WidgetImageCropMath.clampFocus(fy)
        )
        SnowflakeWidgetUpdater.refreshCustomBgTransform(context, tierKey, crop.scale, crop.focusX, crop.focusY)
        pendingTransformSave = tierKey to crop
    }

    SnowflakeGlassSurface(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "桌面小组件样式",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "修改后立即刷新桌面上的小组件，拖动缩放保持等比零拉伸",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WidgetStyle.entries.forEach { style ->
                    val selected = settings.widgetStyle == style
                    SnowflakeSecondaryButton(
                        highlighted = selected,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp),
                        onClick = {
                            scope.launch {
                                AppearanceRepository.update(context) {
                                    it.copy(widgetStyle = style)
                                }
                                SnowflakeWidgetUpdater.refreshStyleAndOpacity(
                                    context,
                                    style,
                                    settings.widgetOpacity
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = style.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            when (settings.widgetStyle) {
                WidgetStyle.SYSTEM_GLASS -> {
                    Text(
                        text = if (settings.uiStyleMode == UiStyleMode.LIQUID_GLASS) {
                            "颜色与极性始终跟随应用主题，液态玻璃叠加通透微雾与折射高光"
                        } else {
                            "纯净 Material 3 质感，完整支持 0%–100% 不透明度调节"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                WidgetStyle.ARTWORK_GRADIENT -> {
                    val mistAlpha = settings.widgetOpacity.coerceIn(0f, 1f)
                    val mistBg = remember(accentColor, isDark, mistAlpha) {
                        val c1 = accentColor.copy(alpha = mistAlpha)
                        val c2 = if (isDark) {
                            Color(0xFF1F2D46).copy(alpha = mistAlpha)
                        } else {
                            Color(0xFFE7EFFA).copy(alpha = mistAlpha)
                        }
                        val c3 = Color(0xFF7B61FF).copy(alpha = mistAlpha * 0.65f)
                        listOf(c1, c3, c2)
                    }
                    val mistPalette = remember(settings.widgetOpacity, isDark, accentColor) {
                        WidgetStyling.resolvePalette(
                            style = WidgetStyle.ARTWORK_GRADIENT,
                            opacity = settings.widgetOpacity,
                            isDarkTheme = isDark,
                            artworkDominantArgb = accentColor.toArgb(),
                            appAccentArgb = accentColor.toArgb(),
                            uiStyleMode = settings.uiStyleMode
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(mistBg))
                            .border(
                                width = 1.dp,
                                color = Color(mistPalette.borderArgb),
                                shape = RoundedCornerShape(22.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(mistPalette.playCircleArgb).copy(alpha = 0.30f))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "封面柔雾预览",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(mistPalette.titleArgb)
                                )
                                Text(
                                    text = "真·专辑封面强高斯云雾底",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(mistPalette.subtitleArgb)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(mistPalette.playCircleArgb)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = Color(mistPalette.playIconArgb),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                WidgetStyle.CUSTOM_IMAGE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SnowflakeActionButton(
                                onClick = {
                                    widgetBgPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (settings.hasCustomWidgetBg) "更换图片" else "从相册选图",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            if (settings.hasCustomWidgetBg) {
                                SnowflakeSecondaryButton(
                                    onClick = {
                                        scope.launch {
                                            WidgetBackgroundStore.clear(context)
                                            widgetBgRawBitmap = null
                                            widgetBgPreviewBitmap = null
                                            SnowflakeWidgetUpdater.invalidateCustomBgCache()
                                            SnowflakeWidgetUpdater.pushLastSnapshot(context)
                                            onOpenPickerToast("已移除自定义小组件背景")
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "移除图片",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("移除图片", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        val previewBmp = widgetBgPreviewBitmap
                        if (settings.hasCustomWidgetBg && previewBmp != null) {
                            val ratios = WidgetPreviewRatio.entries
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ratios.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { ratio ->
                                            val idx = ratios.indexOf(ratio)
                                            val selected = activeRatio == ratio
                                            SnowflakeSecondaryButton(
                                                highlighted = selected,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                                                onClick = { previewRatioIndex = idx },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = ratio.label,
                                                    maxLines = 1,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val previewPalette = remember(
                                settings.widgetOpacity,
                                settings.widgetBgLuminance,
                                isDark,
                                accentColor
                            ) {
                                WidgetStyling.resolvePalette(
                                    style = WidgetStyle.CUSTOM_IMAGE,
                                    opacity = settings.widgetOpacity,
                                    isDarkTheme = isDark,
                                    artworkDominantArgb = accentColor.toArgb(),
                                    appAccentArgb = accentColor.toArgb(),
                                    uiStyleMode = settings.uiStyleMode,
                                    hasCustomWidgetBg = true,
                                    widgetBgLuminance = settings.widgetBgLuminance
                                )
                            }

                            var previewBoxSize by remember { mutableStateOf(IntSize.Zero) }
                            val latestScale by rememberUpdatedState(liveScale)
                            val latestFocusX by rememberUpdatedState(liveFocusX)
                            val latestFocusY by rememberUpdatedState(liveFocusY)
                            val latestSize by rememberUpdatedState(previewBoxSize)

                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .then(
                                            if (activeRatio.isSquare) {
                                                Modifier.width(156.dp)
                                            } else {
                                                Modifier.fillMaxWidth()
                                            }
                                        )
                                        .aspectRatio(activeRatio.aspect)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Color.Transparent)
                                        .border(
                                            width = 1.dp,
                                            color = Color(previewPalette.borderArgb),
                                            shape = RoundedCornerShape(22.dp)
                                        )
                                        .onSizeChanged { previewBoxSize = it }
                                        .pointerInput(previewBmp, activeRatio) {
                                            detectTransformGestures { _, pan, zoomChange, _ ->
                                                val nextScale = WidgetImageCropMath.clampZoom(latestScale * zoomChange)
                                                val (nextFx, nextFy) = WidgetImageCropMath.applyDragToFocus(
                                                    focusX = latestFocusX,
                                                    focusY = latestFocusY,
                                                    dragDeltaX = pan.x,
                                                    dragDeltaY = pan.y,
                                                    previewWidthPx = latestSize.width.toFloat(),
                                                    previewHeightPx = latestSize.height.toFloat(),
                                                    srcW = previewBmp.width,
                                                    srcH = previewBmp.height,
                                                    zoom = nextScale
                                                )
                                                liveScale = nextScale
                                                liveFocusX = nextFx
                                                liveFocusY = nextFy
                                                persistTransform(activeRatio.tierKey, nextScale, nextFx, nextFy)
                                            }
                                        }
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val opacity = settings.widgetOpacity.coerceIn(0f, 1f)
                                        if (opacity > 0.001f) {
                                            val dstW = size.width.roundToInt().coerceAtLeast(1)
                                            val dstH = size.height.roundToInt().coerceAtLeast(1)
                                            val crop = WidgetImageCropMath.computeCropRect(
                                                srcW = previewBmp.width,
                                                srcH = previewBmp.height,
                                                targetW = dstW,
                                                targetH = dstH,
                                                zoom = liveScale,
                                                focusX = liveFocusX,
                                                focusY = liveFocusY
                                            )
                                            drawImage(
                                                image = previewBmp,
                                                srcOffset = IntOffset(crop.left, crop.top),
                                                srcSize = IntSize(crop.width, crop.height),
                                                dstOffset = IntOffset.Zero,
                                                dstSize = IntSize(dstW, dstH),
                                                alpha = opacity
                                            )
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color(previewPalette.bgStartArgb),
                                                        Color(previewPalette.bgEndArgb)
                                                    )
                                                )
                                            )
                                        }
                                    }

                                    if (activeRatio.isSquare) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(previewPalette.playCircleArgb).copy(alpha = 0.28f))
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = "Snowflake",
                                                maxLines = 1,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(previewPalette.titleArgb)
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = SkipPreviousFill,
                                                    contentDescription = null,
                                                    tint = Color(previewPalette.iconArgb),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(previewPalette.playCircleArgb)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.PlayArrow,
                                                        contentDescription = null,
                                                        tint = Color(previewPalette.playIconArgb),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Icon(
                                                    imageVector = SkipNextFill,
                                                    contentDescription = null,
                                                    tint = Color(previewPalette.iconArgb),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(
                                                            when {
                                                                activeRatio == WidgetPreviewRatio.COMPACT_4X1 -> 42.dp
                                                                activeRatio.isLarge -> 76.dp
                                                                else -> 64.dp
                                                            }
                                                        )
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(Color(previewPalette.playCircleArgb).copy(alpha = 0.28f))
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "正在播放预览",
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(previewPalette.titleArgb)
                                                    )
                                                    Text(
                                                        text = "Snowflake · 轻盈听歌",
                                                        maxLines = 1,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(previewPalette.subtitleArgb)
                                                    )
                                                }
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = SkipPreviousFill,
                                                        contentDescription = null,
                                                        tint = Color(previewPalette.iconArgb),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(previewPalette.playCircleArgb)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.PlayArrow,
                                                            contentDescription = null,
                                                            tint = Color(previewPalette.playIconArgb),
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = SkipNextFill,
                                                        contentDescription = null,
                                                        tint = Color(previewPalette.iconArgb),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            if (activeRatio.isLarge) {
                                                Spacer(Modifier.height(14.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(4.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(previewPalette.iconArgb).copy(alpha = 0.25f))
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth(0.42f)
                                                            .height(4.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(previewPalette.progressTintArgb))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "双指缩放 · 单指拖动（仅当前尺寸生效）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SnowflakeSecondaryButton(
                                    onClick = {
                                        liveScale = 1.0f
                                        liveFocusX = 0.5f
                                        liveFocusY = 0.5f
                                        persistTransform(activeRatio.tierKey, 1.0f, 0.5f, 0.5f)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = "重置居中",
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("重置居中", style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            LabeledSlider(
                                label = "图片缩放倍率（${activeRatio.label}）",
                                valueLabel = String.format(java.util.Locale.ROOT, "%.2f×", liveScale),
                                value = liveScale,
                                range = AppearanceSettings.MIN_WIDGET_BG_SCALE..AppearanceSettings.MAX_WIDGET_BG_SCALE,
                                onValueChange = { next ->
                                    liveScale = next
                                    persistTransform(activeRatio.tierKey, next, liveFocusX, liveFocusY)
                                }
                            )

                            LabeledSlider(
                                label = "背景模糊度",
                                valueLabel = "${WidgetImageCropMath.computeBlurPercent(liveBlurDp)}%",
                                value = liveBlurDp,
                                range = AppearanceSettings.MIN_WIDGET_BG_BLUR_DP..AppearanceSettings.MAX_WIDGET_BG_BLUR_DP,
                                onValueChange = { next ->
                                    val clamped = WidgetImageCropMath.clampBlurDp(next)
                                    liveBlurDp = clamped
                                    pendingBlurSave = clamped
                                }
                            )
                        } else {
                            Text(
                                text = "尚未选择小组件图片，当前将自动回退为「跟随应用主题」效果。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            LabeledSlider(
                label = "小组件不透明度",
                valueLabel = "${(settings.widgetOpacity * 100).roundToInt()}%",
                value = settings.widgetOpacity,
                range = AppearanceSettings.MIN_WIDGET_OPACITY..AppearanceSettings.MAX_WIDGET_OPACITY,
                onValueChange = { v ->
                    SnowflakeWidgetUpdater.refreshStyleAndOpacity(
                        context,
                        settings.widgetStyle,
                        v
                    )
                    scope.launch {
                        AppearanceRepository.update(context) {
                            it.copy(widgetOpacity = v)
                        }
                    }
                }
            )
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
        SnowflakeSlider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
