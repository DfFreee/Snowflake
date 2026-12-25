package com.rcmiku.music.ui.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.appearance.GlassBackdropCropMath
import com.rcmiku.music.appearance.GlassRenderMode
import com.rcmiku.music.appearance.GlassStyle
import com.rcmiku.music.appearance.PlayerBackdropPolicy
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.appearance.WallpaperReadability
import com.rcmiku.music.appearance.WallpaperRepository
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

val LocalHazeState = compositionLocalOf<HazeState?> { null }
val LocalChromeHazeState = compositionLocalOf<HazeState?> { null }
val LocalAppearanceSettings = compositionLocalOf { AppearanceSettings() }
val LocalArtworkAccentColor = compositionLocalOf { Color(AppearanceSettings.DEFAULT_DOMINANT_ARGB) }
val LocalPreblurredGlassBackdrop = compositionLocalOf<PreblurredGlassBackdrop?> { null }
val LocalEffectiveDarkTheme = compositionLocalOf { false }
val LocalDisableRealtimeHaze = staticCompositionLocalOf { false }
val LocalUiStyleMode = compositionLocalOf { com.rcmiku.music.appearance.UiStyleMode.LIQUID_GLASS }

/**
 * Plain mutable window bounds holder so root layout updates NEVER trigger recomposition.
 */
class PreblurredBackdropBounds {
    var rootOffsetInWindow: Offset = Offset.Zero
    var rootSize: IntSize = IntSize.Zero
}

private class CardWindowPosition {
    var x: Float = 0f
    var y: Float = 0f
    var hasMeasured: Boolean = false
}

@Immutable
data class PreblurredGlassBackdrop(
    val bitmap: ImageBitmap?,
    val bounds: PreblurredBackdropBounds,
    val wallpaperScale: Float,
    val wallpaperOffsetX: Float,
    val wallpaperOffsetY: Float,
    val scrimAlpha: Float,
    val isDark: Boolean
)

private class LiquidShaderUniformCache {
    var width: Float = -1f
    var height: Float = -1f
    var r: Float = -1f
    var g: Float = -1f
    var b: Float = -1f
    var strength: Float = -1f
}

// Clean-room AGSL shader used ONLY in optional flagship REALTIME_HAZE + LIQUID_GLASS mode.
// Optimized for mid-range & 120Hz GPUs: zero exp() and zero sqrt() calls.
private const val LIQUID_GLASS_AGSL = """
    uniform float2 uSize;
    uniform float4 uHighlight;
    uniform float uStrength;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uSize, float2(1.0));
        float diag = smoothstep(0.0, 0.55, 1.0 - (uv.x * 0.65 + uv.y * 0.85));
        float tTop = clamp(1.0 - uv.y * 3.8, 0.0, 1.0);
        float topEdge = tTop * tTop * tTop * 0.65;
        float tBot = clamp(1.0 - (1.0 - uv.y) * 4.2, 0.0, 1.0);
        float bottomShade = tBot * tBot * tBot * 0.18;
        float2 d = (uv - float2(0.18, 0.08)) * float2(1.0, 1.5);
        float g = clamp(1.0 - dot(d, d) * 3.2, 0.0, 1.0);
        float glint = g * g * 0.45;
        float alpha = (diag * 0.14 + topEdge * 0.22 + glint * 0.26) * uStrength;
        half3 col = half3(uHighlight.rgb) * half(alpha) - half3(bottomShade * 0.08 * uStrength);
        return half4(clamp(col, 0.0, 1.0), half(clamp(alpha, 0.0, 0.35)));
    }
"""

@OptIn(ExperimentalHazeApi::class)
@Composable
fun Modifier.snowflakeGlass(
    shape: Shape,
    blurRadiusDp: Dp? = null,
    tintColor: Color? = null,
    opacityOverride: Float? = null,
    borderWidth: Dp = 1.dp,
    enabled: Boolean = true,
    hazeStateOverride: HazeState? = null
): Modifier {
    if (!enabled) return this
    val settings = LocalAppearanceSettings.current
    val uiStyle = LocalUiStyleMode.current
    val isDark = LocalEffectiveDarkTheme.current

    if (uiStyle == UiStyleMode.MATERIAL_3) {
        val hasCustomWallpaper = settings.backdropMode == BackdropMode.CUSTOM_IMAGE &&
            settings.hasCustomWallpaper
        val fill = tintColor?.copy(alpha = if (hasCustomWallpaper) 0.88f else 0.96f)
            ?: if (hasCustomWallpaper) {
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
        val outline = MaterialTheme.colorScheme.outlineVariant.copy(
            alpha = if (hasCustomWallpaper) 0.40f else 0.35f
        )
        return this
            .clip(shape)
            .background(fill)
            .border(width = 0.5.dp, color = outline, shape = shape)
    }

    val hazeState = hazeStateOverride ?: LocalHazeState.current
    val preblurredBackdrop = LocalPreblurredGlassBackdrop.current
    val rawBlur = blurRadiusDp ?: settings.glassBlurDp.dp
    val effectiveBlur = rawBlur.coerceAtMost(AppearanceSettings.MAX_REALTIME_HAZE_BLUR_DP.dp)
    val effectiveOpacity = (opacityOverride ?: settings.glassOpacity).coerceIn(0.06f, 0.85f)
    val baseSurface = tintColor ?: if (isDark) Color(0xFF101828) else Color(0xFFF6FAFF)

    val isLiquid = settings.glassStyle == GlassStyle.LIQUID_GLASS
    val useRealtimeHaze = !LocalDisableRealtimeHaze.current &&
        settings.glassRenderMode == GlassRenderMode.REALTIME_HAZE &&
        hazeState != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        effectiveBlur > 0.dp

    val clipped = this.clip(shape)

    val surfaceMod = if (useRealtimeHaze) {
        val hazeTint = baseSurface.copy(alpha = (effectiveOpacity * 0.92f).coerceIn(0.06f, 0.78f))
        val cachedStyle = remember(baseSurface, hazeTint, effectiveBlur, isLiquid) {
            HazeStyle(
                backgroundColor = baseSurface,
                tint = HazeTint(hazeTint),
                blurRadius = effectiveBlur,
                noiseFactor = if (isLiquid) 0f else 0.03f
            )
        }
        val hazed = clipped.hazeEffect(
            state = hazeState,
            style = cachedStyle
        ) {
            inputScale = HazeInputScale.Fixed(0.5f)
        }
        if (isLiquid && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shader = remember { runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull() }
            val uniformCache = remember { LiquidShaderUniformCache() }
            if (shader != null) {
                val highlightColor = if (isDark) Color(0xFFD8F0FF) else Color.White
                val strength = if (isDark) 0.95f else 0.75f
                hazed.drawWithCache {
                    if (uniformCache.width != size.width || uniformCache.height != size.height) {
                        shader.setFloatUniform("uSize", size.width, size.height)
                        uniformCache.width = size.width
                        uniformCache.height = size.height
                    }
                    if (uniformCache.r != highlightColor.red ||
                        uniformCache.g != highlightColor.green ||
                        uniformCache.b != highlightColor.blue
                    ) {
                        shader.setFloatUniform(
                            "uHighlight",
                            highlightColor.red,
                            highlightColor.green,
                            highlightColor.blue,
                            1f
                        )
                        uniformCache.r = highlightColor.red
                        uniformCache.g = highlightColor.green
                        uniformCache.b = highlightColor.blue
                    }
                    if (uniformCache.strength != strength) {
                        shader.setFloatUniform("uStrength", strength)
                        uniformCache.strength = strength
                    }
                    val brush = ShaderBrush(shader)
                    onDrawWithContent {
                        drawContent()
                        drawRect(brush = brush)
                    }
                }
            } else hazed
        } else hazed
    } else {
        // Default 120Hz SMOOTH_PREBLURRED mode: zero offscreen blur, zero per-frame AGSL cost!
        // When a custom wallpaper is active with glassBlurDp > 0.5dp and the offline glass blur
        // bitmap is ready, draws the exact window-aligned frosted wallpaper slice behind the card.
        val usingCustomWallpaper = settings.backdropMode == BackdropMode.CUSTOM_IMAGE && settings.hasCustomWallpaper
        val alignedBitmap = if (usingCustomWallpaper && rawBlur > 0.5.dp) {
            preblurredBackdrop?.bitmap
        } else {
            null
        }
        val topFloor = when {
            alignedBitmap != null -> if (isDark) 0.50f else 0.56f
            usingCustomWallpaper -> if (isDark) 0.58f else 0.62f
            else -> if (isDark) 0.34f else 0.44f
        }
        val bottomFloor = when {
            alignedBitmap != null -> if (isDark) 0.40f else 0.44f
            usingCustomWallpaper -> if (isDark) 0.48f else 0.50f
            else -> if (isDark) 0.22f else 0.30f
        }
        val fillTopAlpha = maxOf(topFloor, effectiveOpacity + if (isDark) 0.30f else 0.38f).coerceIn(0.28f, 0.90f)
        val fillBottomAlpha = maxOf(bottomFloor, effectiveOpacity + if (isDark) 0.20f else 0.26f).coerceIn(0.20f, 0.84f)
        val sheenTop = if (isDark) Color.White.copy(alpha = if (isLiquid) 0.14f else 0.07f)
        else Color.White.copy(alpha = if (isLiquid) 0.38f else 0.20f)
        val bottomShade = Color.Black.copy(alpha = if (isDark) 0.10f else 0.04f)

        val positionedMod = if (alignedBitmap != null && preblurredBackdrop != null) {
            val cardPos = remember { CardWindowPosition() }
            val scrimColor = (if (preblurredBackdrop.isDark) Color(0xFF070C16) else Color(0xFFF6F9FF))
                .copy(alpha = preblurredBackdrop.scrimAlpha)
            clipped
                .onPlaced { coords ->
                    val pos = coords.positionInWindow()
                    cardPos.x = pos.x
                    cardPos.y = pos.y
                    cardPos.hasMeasured = true
                }
                .drawWithCache {
                    val baseBrush = Brush.verticalGradient(
                        colors = listOf(
                            baseSurface.copy(alpha = fillTopAlpha),
                            baseSurface.copy(alpha = fillBottomAlpha)
                        )
                    )
                    val sheenBrush = Brush.linearGradient(
                        colors = listOf(sheenTop, Color.Transparent, bottomShade),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    )
                    onDrawBehind {
                        val bounds = preblurredBackdrop.bounds
                        if (cardPos.hasMeasured && bounds.rootSize.width > 0 && bounds.rootSize.height > 0) {
                            val transform = GlassBackdropCropMath.computeTransformedBounds(
                                srcWidth = alignedBitmap.width.toFloat(),
                                srcHeight = alignedBitmap.height.toFloat(),
                                dstWidth = bounds.rootSize.width.toFloat(),
                                dstHeight = bounds.rootSize.height.toFloat(),
                                wallpaperScale = preblurredBackdrop.wallpaperScale,
                                offsetX = preblurredBackdrop.wallpaperOffsetX,
                                offsetY = preblurredBackdrop.wallpaperOffsetY
                            )
                            if (transform != null) {
                                val dx = transform.left - (cardPos.x - bounds.rootOffsetInWindow.x)
                                val dy = transform.top - (cardPos.y - bounds.rootOffsetInWindow.y)
                                withTransform({
                                    translate(left = dx, top = dy)
                                    scale(
                                        scaleX = transform.scale,
                                        scaleY = transform.scale,
                                        pivot = Offset.Zero
                                    )
                                }) {
                                    drawImage(
                                        image = alignedBitmap,
                                        filterQuality = FilterQuality.Low
                                    )
                                }
                                drawRect(color = scrimColor)
                            }
                        }
                        drawRect(brush = baseBrush)
                        drawRect(brush = sheenBrush)
                    }
                }
        } else {
            clipped.drawWithCache {
                val baseBrush = Brush.verticalGradient(
                    colors = listOf(
                        baseSurface.copy(alpha = fillTopAlpha),
                        baseSurface.copy(alpha = fillBottomAlpha)
                    )
                )
                val sheenBrush = Brush.linearGradient(
                    colors = listOf(sheenTop, Color.Transparent, bottomShade),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
                onDrawBehind {
                    drawRect(brush = baseBrush)
                    drawRect(brush = sheenBrush)
                }
            }
        }
        positionedMod
    }

    val borderBrush = if (isLiquid) {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(Color(0x99E6F7FF), Color(0x2AA7D8F5), Color(0x5575B8E6))
            } else {
                listOf(Color(0xD9FFFFFF), Color(0x48CBE8FA), Color(0x888CC7EA))
            }
        )
    } else {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.07f))
            } else {
                listOf(Color.White.copy(alpha = 0.65f), Color.Black.copy(alpha = 0.08f))
            }
        )
    }

    return surfaceMod.border(width = borderWidth, brush = borderBrush, shape = shape)
}

@Composable
fun SnowflakeGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    blurRadiusDp: Dp? = null,
    tintColor: Color? = null,
    opacityOverride: Float? = null,
    borderWidth: Dp = 1.dp,
    hazeStateOverride: HazeState? = null,
    content: @Composable BoxScope.() -> Unit
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(
            modifier = modifier.snowflakeGlass(
                shape = shape,
                blurRadiusDp = blurRadiusDp,
                tintColor = tintColor,
                opacityOverride = opacityOverride,
                borderWidth = borderWidth,
                hazeStateOverride = hazeStateOverride
            ),
            content = content
        )
    }
}

/**
 * Full-bleed root backdrop running edge-to-edge behind status bar & gesture pill.
 * Uses wallpaperBlurDp uniformly in BOTH render engines.
 * Only attaches hazeSource when user explicitly switches to REALTIME_HAZE mode.
 */
@Composable
fun SnowflakeBackdropLayer(
    settings: AppearanceSettings,
    hazeState: HazeState?,
    accentColor: Color,
    artworkUri: String?,
    modifier: Modifier = Modifier,
    chromeHazeState: HazeState? = null,
    forceCrispCustomWallpaper: Boolean = false
) {
    val context = LocalContext.current
    val isSystemDark = isSystemInDarkTheme()
    val isDark = LocalEffectiveDarkTheme.current
    val scrimAlpha = WallpaperReadability.resolveScrimAlpha(settings, isSystemDark)
    val attachHazeSource = LocalUiStyleMode.current == UiStyleMode.LIQUID_GLASS &&
        settings.glassRenderMode == GlassRenderMode.REALTIME_HAZE &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseModifier = modifier
        .fillMaxSize()
        .let { m ->
            if (attachHazeSource && hazeState != null) {
                m.hazeSource(state = hazeState, zIndex = 0f)
            } else m
        }
        .let { m ->
            if (attachHazeSource && chromeHazeState != null) {
                m.hazeSource(state = chromeHazeState, zIndex = 0f)
            } else m
        }

    Box(modifier = baseModifier) {
        when (settings.backdropMode) {
            BackdropMode.SOLID_M3 -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                )
            }

            BackdropMode.CUSTOM_IMAGE -> {
                // Unified wallpaperBlurDp semantics across BOTH SMOOTH_PREBLURRED and REALTIME_HAZE!
                val usePreblurred = !forceCrispCustomWallpaper && settings.wallpaperBlurDp > 0.5f
                val targetFile = remember(
                    settings.customWallpaperVersion,
                    settings.customWallpaperBlurVersion,
                    usePreblurred
                ) {
                    if (usePreblurred && WallpaperRepository.wallpaperBlurredFile(context).isFile) {
                        WallpaperRepository.wallpaperBlurredFile(context)
                    } else {
                        WallpaperRepository.wallpaperFile(context)
                    }
                }
                if (settings.hasCustomWallpaper && targetFile.isFile) {
                    val cacheKey = if (usePreblurred && targetFile.name == WallpaperRepository.wallpaperBlurredFile(context).name) {
                        "custom_bg_wb_${settings.customWallpaperBlurVersion}"
                    } else {
                        "custom_bg_${settings.customWallpaperVersion}"
                    }
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(targetFile)
                            .memoryCacheKey(cacheKey)
                            .diskCacheKey(cacheKey)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = settings.wallpaperScale
                                scaleY = settings.wallpaperScale
                                translationX = settings.wallpaperOffsetX * size.width * 0.25f
                                translationY = settings.wallpaperOffsetY * size.height * 0.25f
                            }
                    )
                    val scrimColor = if (isSystemDark) Color(0xFF070C16) else Color(0xFFF6F9FF)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scrimColor.copy(alpha = scrimAlpha))
                    )
                } else {
                    AlbumFlowBackdrop(accentColor = accentColor, isDark = isDark)
                }
            }

            BackdropMode.ALBUM_FLOW -> {
                AlbumFlowBackdrop(accentColor = accentColor, isDark = isDark)
            }
        }
    }
}

/**
 * Full-screen frosted glass atmosphere backdrop for Player, Lyric, and Queue (Scheme A).
 * Respects global AppearanceSettings.backdropMode so there is zero visual mismatch with the
 * solid control pod, while keeping edges soft and text contrast high in both light & dark themes.
 */
@Composable
fun PlayerFrostedBackdrop(
    settings: AppearanceSettings,
    accentColor: Color,
    artworkUri: String?,
    modifier: Modifier = Modifier,
    isLyricSurface: Boolean = false
) {
    val context = LocalContext.current
    val isDark = LocalEffectiveDarkTheme.current

    val glassBlurFile = remember(settings.customWallpaperVersion, settings.customGlassBlurVersion) {
        WallpaperRepository.glassBlurredFile(context)
    }
    val wallpaperBlurFile = remember(settings.customWallpaperVersion, settings.customWallpaperBlurVersion) {
        WallpaperRepository.wallpaperBlurredFile(context)
    }
    val hasGlassBlur = glassBlurFile.isFile
    val hasWallpaperBlur = wallpaperBlurFile.isFile

    val spec = remember(
        settings.backdropMode,
        settings.hasCustomWallpaper,
        settings.glassBlurDp,
        settings.wallpaperBlurDp,
        artworkUri,
        hasGlassBlur,
        hasWallpaperBlur,
        isDark,
        isLyricSurface
    ) {
        PlayerBackdropPolicy.resolve(
            settings = settings,
            artworkUri = artworkUri,
            hasGlassBlurFile = hasGlassBlur,
            hasWallpaperBlurFile = hasWallpaperBlur,
            isDark = isDark,
            isLyricSurface = isLyricSurface,
            apiLevel = Build.VERSION.SDK_INT
        )
    }

    val veilBase = if (isDark) Color(0xFF0A101C) else Color(0xFFF3F7FD)
    val tintAccent = accentColor.copy(alpha = if (isDark) 0.14f else 0.10f)
    var lastLoadedArtworkUri by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (spec.source) {
            PlayerBackdropPolicy.BackdropSource.SOLID_M3 -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .drawWithCache {
                            val glow = Brush.radialGradient(
                                colors = listOf(tintAccent, Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.28f),
                                radius = size.maxDimension * 0.65f
                            )
                            onDrawBehind { drawRect(brush = glow) }
                        }
                )
            }

            PlayerBackdropPolicy.BackdropSource.CUSTOM_WALLPAPER_FROSTED -> {
                val tier = PlayerBackdropPolicy.pickCustomWallpaperCacheTier(hasGlassBlur, hasWallpaperBlur)
                val targetFile = when (tier) {
                    PlayerBackdropPolicy.CustomWallpaperCacheTier.GLASS_BLURRED -> glassBlurFile
                    PlayerBackdropPolicy.CustomWallpaperCacheTier.WALLPAPER_BLURRED -> wallpaperBlurFile
                    PlayerBackdropPolicy.CustomWallpaperCacheTier.CRISP -> WallpaperRepository.wallpaperFile(context)
                }
                if (targetFile.isFile) {
                    val cacheKey = when (tier) {
                        PlayerBackdropPolicy.CustomWallpaperCacheTier.GLASS_BLURRED ->
                            "player_bg_gb_${settings.customGlassBlurVersion}"
                        PlayerBackdropPolicy.CustomWallpaperCacheTier.WALLPAPER_BLURRED ->
                            "player_bg_wb_${settings.customWallpaperBlurVersion}"
                        PlayerBackdropPolicy.CustomWallpaperCacheTier.CRISP ->
                            "player_bg_raw_${settings.customWallpaperVersion}"
                    }
                    val imgMod = Modifier
                        .fillMaxSize()
                        .let { m ->
                            if (spec.useHardwareBlur) {
                                m.blur(spec.extraBlurDp.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                            } else m
                        }
                        .graphicsLayer {
                            scaleX = settings.wallpaperScale
                            scaleY = settings.wallpaperScale
                            translationX = settings.wallpaperOffsetX * size.width * 0.25f
                            translationY = settings.wallpaperOffsetY * size.height * 0.25f
                        }
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(targetFile)
                            .memoryCacheKey(cacheKey)
                            .diskCacheKey(cacheKey)
                            .crossfade(220)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = imgMod
                    )
                    FrostAtmosphereVeil(
                        veilBase = veilBase,
                        veilAlpha = spec.frostVeilAlpha,
                        tintAccent = tintAccent,
                        isDark = isDark
                    )
                } else {
                    AlbumFlowBackdrop(accentColor = accentColor, isDark = isDark)
                }
            }

            PlayerBackdropPolicy.BackdropSource.ARTWORK_BLURRED -> {
                val blurMod = Modifier
                    .fillMaxSize()
                    .blur(spec.extraBlurDp.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                    .graphicsLayer {
                        scaleX = 1.12f
                        scaleY = 1.12f
                    }
                // Always keep an opaque gradient floor beneath AsyncImage so track changes
                // can NEVER briefly turn transparent and reveal the screen below.
                AlbumFlowBackdrop(accentColor = accentColor, isDark = isDark)
                val previousUri = lastLoadedArtworkUri
                if (!previousUri.isNullOrBlank() && previousUri != artworkUri) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(previousUri)
                            .crossfade(false)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = blurMod
                    )
                }
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(artworkUri)
                        .placeholderMemoryCacheKey(previousUri)
                        .crossfade(280)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = {
                        lastLoadedArtworkUri = artworkUri
                    },
                    modifier = blurMod
                )
                FrostAtmosphereVeil(
                    veilBase = veilBase,
                    veilAlpha = spec.frostVeilAlpha,
                    tintAccent = tintAccent,
                    isDark = isDark
                )
            }

            PlayerBackdropPolicy.BackdropSource.ALBUM_FLOW_FALLBACK -> {
                AlbumFlowBackdrop(accentColor = accentColor, isDark = isDark)
                if (spec.frostVeilAlpha > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(veilBase.copy(alpha = spec.frostVeilAlpha))
                    )
                }
            }
        }
    }
}

@Composable
private fun FrostAtmosphereVeil(
    veilBase: Color,
    veilAlpha: Float,
    tintAccent: Color,
    isDark: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val topGlow = Brush.verticalGradient(
                    colors = listOf(
                        if (isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.28f),
                        Color.Transparent,
                        if (isDark) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.14f)
                    )
                )
                val accentGlow = Brush.radialGradient(
                    colors = listOf(tintAccent, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.26f),
                    radius = size.maxDimension * 0.65f
                )
                onDrawBehind {
                    drawRect(color = veilBase.copy(alpha = veilAlpha))
                    drawRect(brush = accentGlow)
                    drawRect(brush = topGlow)
                }
            }
    )
}

/**
 * Lightweight 120Hz radial gradient mesh derived from the current artwork/wallpaper dominant color.
 * Zero offscreen blur passes — silky smooth on mid-range GPUs.
 */
@Composable
private fun AlbumFlowBackdrop(
    accentColor: Color,
    isDark: Boolean
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 320),
        label = "backdropAccent"
    )
    val baseColor = if (isDark) Color(0xFF08101E) else Color(0xFFEEF5FC)
    val glowPrimary = animatedAccent.copy(alpha = if (isDark) 0.44f else 0.26f)
    val glowSecondary = if (isDark) {
        Color(0xFF1A5A85).copy(alpha = 0.34f)
    } else {
        Color(0xFFB3E5FC).copy(alpha = 0.48f)
    }
    val glowTertiary = animatedAccent.copy(alpha = if (isDark) 0.16f else 0.12f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val p1 = Brush.radialGradient(
                    colors = listOf(glowPrimary, Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.16f),
                    radius = size.maxDimension * 0.62f
                )
                val p2 = Brush.radialGradient(
                    colors = listOf(glowSecondary, Color.Transparent),
                    center = Offset(size.width * 0.86f, size.height * 0.72f),
                    radius = size.maxDimension * 0.68f
                )
                val p3 = Brush.radialGradient(
                    colors = listOf(glowTertiary, Color.Transparent),
                    center = Offset(size.width * 0.50f, size.height * 0.46f),
                    radius = size.maxDimension * 0.48f
                )
                val vignette = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        baseColor.copy(alpha = if (isDark) 0.42f else 0.26f),
                        baseColor.copy(alpha = if (isDark) 0.68f else 0.40f)
                    )
                )
                onDrawBehind {
                    drawRect(color = baseColor)
                    drawRect(brush = p1)
                    drawRect(brush = p2)
                    drawRect(brush = p3)
                    drawRect(brush = vignette)
                }
            }
    )
}
