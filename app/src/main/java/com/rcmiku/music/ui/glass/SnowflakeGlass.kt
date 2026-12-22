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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.rcmiku.music.appearance.AppearanceSettings
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.appearance.GlassRenderMode
import com.rcmiku.music.appearance.GlassStyle
import com.rcmiku.music.appearance.WallpaperReadability
import com.rcmiku.music.appearance.WallpaperRepository
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

val LocalHazeState = compositionLocalOf<HazeState?> { null }
val LocalAppearanceSettings = compositionLocalOf { AppearanceSettings() }
val LocalArtworkAccentColor = compositionLocalOf { Color(AppearanceSettings.DEFAULT_DOMINANT_ARGB) }

// Clean-room AGSL shader used ONLY in optional flagship REALTIME_HAZE + LIQUID_GLASS mode.
private const val LIQUID_GLASS_AGSL = """
    uniform float2 uSize;
    uniform float4 uHighlight;
    uniform float uStrength;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uSize, float2(1.0));
        float diag = smoothstep(0.0, 0.55, 1.0 - (uv.x * 0.65 + uv.y * 0.85));
        float topEdge = exp(-uv.y * 9.0) * 0.65;
        float bottomShade = exp(-(1.0 - uv.y) * 10.0) * 0.18;
        float dist = length((uv - float2(0.18, 0.08)) * float2(1.0, 1.5));
        float glint = exp(-dist * dist * 12.0) * 0.45;
        float alpha = (diag * 0.14 + topEdge * 0.22 + glint * 0.26) * uStrength;
        half3 col = half3(uHighlight.rgb) * half(alpha) - half3(bottomShade * 0.08 * uStrength);
        return half4(clamp(col, 0.0, 1.0), half(clamp(alpha, 0.0, 0.35)));
    }
"""

@Composable
fun Modifier.snowflakeGlass(
    shape: Shape,
    blurRadiusDp: Dp? = null,
    tintColor: Color? = null,
    opacityOverride: Float? = null,
    borderWidth: Dp = 1.dp,
    enabled: Boolean = true
): Modifier {
    if (!enabled) return this
    val settings = LocalAppearanceSettings.current
    val hazeState = LocalHazeState.current
    val isDark = isSystemInDarkTheme()
    val effectiveBlur = blurRadiusDp ?: settings.blurRadiusDp.dp
    val effectiveOpacity = (opacityOverride ?: settings.glassOpacity).coerceIn(0.06f, 0.85f)
    val baseSurface = tintColor ?: if (isDark) Color(0xFF101828) else Color(0xFFF6FAFF)

    val isLiquid = settings.glassStyle == GlassStyle.LIQUID_GLASS
    val useRealtimeHaze = settings.glassRenderMode == GlassRenderMode.REALTIME_HAZE &&
        hazeState != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        effectiveBlur > 0.dp

    val clipped = this.clip(shape)

    val surfaceMod = if (useRealtimeHaze) {
        val hazeTint = baseSurface.copy(alpha = (effectiveOpacity * 0.92f).coerceIn(0.06f, 0.78f))
        val hazed = clipped.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = baseSurface,
                tint = HazeTint(hazeTint),
                blurRadius = effectiveBlur,
                noiseFactor = if (isLiquid) 0.04f else 0.08f
            )
        )
        if (isLiquid && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shader = remember { runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull() }
            if (shader != null) {
                val highlightColor = if (isDark) Color(0xFFD8F0FF) else Color.White
                val strength = if (isDark) 0.95f else 0.75f
                hazed.drawWithCache {
                    shader.setFloatUniform("uSize", size.width, size.height)
                    shader.setFloatUniform(
                        "uHighlight",
                        highlightColor.red,
                        highlightColor.green,
                        highlightColor.blue,
                        1f
                    )
                    shader.setFloatUniform("uStrength", strength)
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
        // Uses cached gradient sheen + crystalline highlight over pre-blurred wallpaper, with
        // firmer opacity floors on custom wallpapers so text & icons stay razor-sharp (WCAG >= 4.5:1).
        val usingCustomWallpaper = settings.backdropMode == BackdropMode.CUSTOM_IMAGE && settings.hasCustomWallpaper
        val topFloor = if (usingCustomWallpaper) {
            if (isDark) 0.58f else 0.62f
        } else {
            if (isDark) 0.34f else 0.44f
        }
        val bottomFloor = if (usingCustomWallpaper) {
            if (isDark) 0.48f else 0.50f
        } else {
            if (isDark) 0.22f else 0.30f
        }
        val fillTopAlpha = maxOf(topFloor, effectiveOpacity + if (isDark) 0.34f else 0.44f).coerceIn(0.28f, 0.90f)
        val fillBottomAlpha = maxOf(bottomFloor, effectiveOpacity + if (isDark) 0.22f else 0.30f).coerceIn(0.20f, 0.84f)
        val sheenTop = if (isDark) Color.White.copy(alpha = if (isLiquid) 0.14f else 0.07f)
        else Color.White.copy(alpha = if (isLiquid) 0.38f else 0.20f)
        val bottomShade = Color.Black.copy(alpha = if (isDark) 0.10f else 0.04f)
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
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.snowflakeGlass(
            shape = shape,
            blurRadiusDp = blurRadiusDp,
            tintColor = tintColor,
            opacityOverride = opacityOverride,
            borderWidth = borderWidth
        ),
        content = content
    )
}

/**
 * Full-bleed root backdrop running edge-to-edge behind status bar & gesture pill.
 * Only attaches hazeSource when user explicitly switches to REALTIME_HAZE mode.
 */
@Composable
fun SnowflakeBackdropLayer(
    settings: AppearanceSettings,
    hazeState: HazeState?,
    accentColor: Color,
    artworkUri: String?,
    modifier: Modifier = Modifier,
    forceCrispCustomWallpaper: Boolean = false
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val scrimAlpha = WallpaperReadability.resolveScrimAlpha(settings, isDark)
    val attachHazeSource = hazeState != null &&
        settings.glassRenderMode == GlassRenderMode.REALTIME_HAZE &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseModifier = if (attachHazeSource) {
        modifier
            .fillMaxSize()
            .hazeSource(state = hazeState!!)
    } else {
        modifier.fillMaxSize()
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
                val usePreblurred = !forceCrispCustomWallpaper &&
                    settings.glassRenderMode == GlassRenderMode.SMOOTH_PREBLURRED &&
                    settings.blurRadiusDp > 0.5f
                val targetFile = remember(
                    settings.customWallpaperVersion,
                    settings.customBlurVersion,
                    usePreblurred
                ) {
                    if (usePreblurred && WallpaperRepository.blurredFile(context).isFile) {
                        WallpaperRepository.blurredFile(context)
                    } else {
                        WallpaperRepository.wallpaperFile(context)
                    }
                }
                if (settings.hasCustomWallpaper && targetFile.isFile) {
                    val cacheKey = if (usePreblurred) {
                        "custom_bg_blur_${settings.customBlurVersion}"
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
                    val scrimColor = if (isDark) Color(0xFF070C16) else Color(0xFFF6F9FF)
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
