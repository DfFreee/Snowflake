package com.rcmiku.music.ui.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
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

// Lightweight clean-room AGSL shader for subtle specular edge sheen and liquid glass depth.
private const val LIQUID_GLASS_AGSL = """
    uniform float2 uSize;
    uniform float4 uHighlight;
    uniform float uStrength;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uSize, float2(1.0));
        // Diagonal crisp top-left to bottom-right refractive sweep
        float diag = smoothstep(0.0, 0.55, 1.0 - (uv.x * 0.65 + uv.y * 0.85));
        float topEdge = exp(-uv.y * 9.0) * 0.65;
        float bottomShade = exp(-(1.0 - uv.y) * 10.0) * 0.18;
        // Subtle radial lens glint near upper-left corner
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
    val baseSurface = tintColor ?: if (isDark) {
        Color(0xFF101828)
    } else {
        Color(0xFFF6FAFF)
    }

    val isLiquid = settings.glassStyle == GlassStyle.LIQUID_GLASS
    val canUseRealBlur = hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && effectiveBlur > 0.dp
    val canUseAgsl = isLiquid && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val clipped = this.clip(shape)

    val blurred = if (canUseRealBlur) {
        val hazeTint = baseSurface.copy(alpha = (effectiveOpacity * 0.92f).coerceIn(0.06f, 0.78f))
        clipped.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = baseSurface,
                tint = HazeTint(hazeTint),
                blurRadius = effectiveBlur,
                noiseFactor = if (isLiquid) 0.04f else 0.08f
            )
        )
    } else {
        // Graceful fallback on API 26-30 or when no haze source is attached
        val fallbackAlpha = (effectiveOpacity + if (isDark) 0.38f else 0.42f).coerceIn(0.35f, 0.92f)
        clipped.background(baseSurface.copy(alpha = fallbackAlpha))
    }

    val withSheen = if (canUseAgsl) {
        val shader = remember { runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull() }
        if (shader != null) {
            val highlightColor = if (isDark) Color(0xFFD8F0FF) else Color.White
            val strength = if (isDark) 0.95f else 0.75f
            blurred.drawWithCache {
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
        } else {
            blurred
        }
    } else if (isLiquid) {
        // Light diagonal specular sheen for API 26-32 liquid mode
        val sheenTop = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.35f)
        blurred.background(
            Brush.linearGradient(
                colors = listOf(sheenTop, Color.Transparent, Color.Black.copy(alpha = 0.05f))
            )
        )
    } else {
        blurred
    }

    val borderBrush = if (isLiquid) {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color(0x99E6F7FF),
                    Color(0x28A7D8F5),
                    Color(0x5575B8E6)
                )
            } else {
                listOf(
                    Color(0xCCFFFFFF),
                    Color(0x44CBE8FA),
                    Color(0x888CC7EA)
                )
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

    return withSheen.border(width = borderWidth, brush = borderBrush, shape = shape)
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
 * Full-bleed root backdrop marked as hazeSource so every floating glass bar, mini player,
 * card, and sheet blurs real live content underneath.
 */
@Composable
fun SnowflakeBackdropLayer(
    settings: AppearanceSettings,
    hazeState: HazeState?,
    accentColor: Color,
    artworkUri: String?,
    modifier: Modifier = Modifier,
    overrideBlurDp: Dp? = null
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val scrimAlpha = WallpaperReadability.resolveScrimAlpha(settings, isDark)
    val blurDp = overrideBlurDp ?: settings.blurRadiusDp.dp

    val baseModifier = if (hazeState != null) {
        modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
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
                val file = remember(settings.customWallpaperVersion) {
                    WallpaperRepository.wallpaperFile(context)
                }
                if (settings.hasCustomWallpaper && file.exists()) {
                    val imageBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        (blurDp * 0.45f)
                    } else {
                        0.dp
                    }
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(file)
                            .memoryCacheKey("custom_bg_${settings.customWallpaperVersion}")
                            .diskCacheKey("custom_bg_${settings.customWallpaperVersion}")
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = settings.wallpaperScale
                                scaleY = settings.wallpaperScale
                                translationX = settings.wallpaperOffsetX * size.width * 0.28f
                                translationY = settings.wallpaperOffsetY * size.height * 0.28f
                            }
                            .then(if (imageBlur > 0.dp) Modifier.blur(imageBlur) else Modifier)
                    )
                    val scrimColor = if (isDark) Color(0xFF070C16) else Color(0xFFF6F9FF)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scrimColor.copy(alpha = scrimAlpha))
                    )
                } else {
                    AlbumFlowBackdrop(accentColor = accentColor, artworkUri = artworkUri, isDark = isDark)
                }
            }

            BackdropMode.ALBUM_FLOW -> {
                AlbumFlowBackdrop(accentColor = accentColor, artworkUri = artworkUri, isDark = isDark)
            }
        }
    }
}

@Composable
private fun AlbumFlowBackdrop(
    accentColor: Color,
    artworkUri: String?,
    isDark: Boolean
) {
    val context = LocalContext.current
    val baseColor = if (isDark) Color(0xFF08101E) else Color(0xFFEEF5FC)
    val glowPrimary = accentColor.copy(alpha = if (isDark) 0.42f else 0.26f)
    val glowSecondary = if (isDark) Color(0xFF1A5A85).copy(alpha = 0.34f) else Color(0xFFB3E5FC).copy(alpha = 0.45f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(baseColor)
    ) {
        if (!artworkUri.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (isDark) 0.34f else 0.20f,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(64.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(glowPrimary, Color.Transparent),
                        center = Offset(0.18f * 1080f, 0.14f * 2400f),
                        radius = 1200f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(glowSecondary, Color.Transparent),
                        center = Offset(0.85f * 1080f, 0.72f * 2400f),
                        radius = 1350f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            baseColor.copy(alpha = if (isDark) 0.48f else 0.32f),
                            baseColor.copy(alpha = if (isDark) 0.72f else 0.46f)
                        )
                    )
                )
        )
    }
}
