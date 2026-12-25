package com.rcmiku.music.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import com.rcmiku.music.constants.dynamicThemeColorKey
import com.rcmiku.music.constants.themeSeedColorKey
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.utils.rememberEnumPreference

@Composable
fun SnowflakeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    darkThemeOverride: Boolean? = null,
    customAccentSeed: Color? = null,
    content: @Composable () -> Unit
) {
    val effectiveDark = darkThemeOverride ?: darkTheme
    val context = LocalContext.current
    val useDynamicColor by rememberPreference(dynamicThemeColorKey, false)
    val themeSeed by rememberEnumPreference(themeSeedColorKey, defaultValue = AppThemeSeed.PURPLE)
    val dynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = remember(themeSeed, effectiveDark, useDynamicColor, dynamicColorAvailable, customAccentSeed, context) {
        when {
            customAccentSeed != null -> {
                if (effectiveDark) createDarkScheme(customAccentSeed) else createLightScheme(customAccentSeed)
            }

            useDynamicColor && dynamicColorAvailable -> {
                if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            effectiveDark -> createDarkScheme(themeSeed.seedColor)
            else -> createLightScheme(themeSeed.seedColor)
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography
    ) {
        CompositionLocalProvider(LocalContentColor provides colorScheme.onSurface) {
            content()
        }
    }
}

private val LIGHT_GLASS_BASE = Color(0xFFEEF5FC)
private val DARK_GLASS_BASE = Color(0xFF121A2B)
private val LIGHT_CONTRAST_ANCHOR = Color(0xFF0E1624)
private val DARK_CONTRAST_ANCHOR = Color(0xFFF4F9FF)

/**
 * Pure Kotlin WCAG 2.1 contrast ratio (1.0 .. 21.0) using sRGB relative luminance.
 * Works identically on Android runtime and pure JVM unit tests.
 */
fun wcagContrastRatio(foreground: Color, background: Color): Double {
    val l1 = wcagRelativeLuminance(foreground)
    val l2 = wcagRelativeLuminance(background)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

private fun wcagRelativeLuminance(color: Color): Double {
    fun linearize(channel: Float): Double {
        val c = channel.toDouble().coerceIn(0.0, 1.0)
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * linearize(color.red) +
        0.7152 * linearize(color.green) +
        0.0722 * linearize(color.blue)
}

/**
 * Smoothly darkens (for light backgrounds) or lightens (for dark backgrounds) [color]
 * via binary search toward a deep navy-charcoal or icy-white anchor until WCAG contrast
 * against [background] reaches at least [minRatio], preserving hue and aesthetic balance.
 */
fun ensureContrast(
    color: Color,
    background: Color,
    minRatio: Double = 4.8
): Color {
    if (wcagContrastRatio(color, background) >= minRatio) return color
    val target = if (wcagRelativeLuminance(background) >= 0.5) {
        LIGHT_CONTRAST_ANCHOR
    } else {
        DARK_CONTRAST_ANCHOR
    }
    if (wcagContrastRatio(target, background) < minRatio) return target
    var low = 0f
    var high = 1f
    var best = target
    repeat(18) {
        val mid = (low + high) * 0.5f
        val candidate = lerpRgb(color, target, mid)
        if (wcagContrastRatio(candidate, background) >= minRatio) {
            best = candidate
            high = mid
        } else {
            low = mid
        }
    }
    return best
}

private fun lerpRgb(a: Color, b: Color, t: Float): Color {
    val k = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * k,
        green = a.green + (b.green - a.green) * k,
        blue = a.blue + (b.blue - a.blue) * k,
        alpha = a.alpha
    )
}

fun createLightScheme(seed: Color): ColorScheme {
    val rawPrimary = lerpRgb(seed, Color.Black, 0.06f)
    val rawSecondary = seed.shiftHue(18f, saturationScale = 0.58f, valueScale = 0.92f)
        .let { lerpRgb(it, Color(0xFF5A6575), 0.22f) }
    val rawTertiary = seed.shiftHue(54f, saturationScale = 0.64f, valueScale = 0.96f)

    val primary = ensureContrast(rawPrimary, LIGHT_GLASS_BASE, minRatio = 4.8)
    val secondary = ensureContrast(rawSecondary, LIGHT_GLASS_BASE, minRatio = 4.8)
    val tertiary = ensureContrast(rawTertiary, LIGHT_GLASS_BASE, minRatio = 4.8)
    val background = lerpRgb(Color(0xFFFFFBFF), seed, 0.035f)
    val surface = lerpRgb(Color(0xFFFFFBFF), seed, 0.025f)
    val surfaceVariant = lerpRgb(Color(0xFFF3EDF7), seed, 0.10f)
    val outline = lerpRgb(Color(0xFF6B7280), seed, 0.18f)

    val primaryContainer = lerpRgb(seed, Color.White, 0.78f)
    val secondaryContainer = lerpRgb(secondary, Color.White, 0.82f)
    val tertiaryContainer = lerpRgb(tertiary, Color.White, 0.80f)

    return lightColorScheme(
        primary = primary,
        onPrimary = contentColorFor(primary),
        primaryContainer = primaryContainer,
        onPrimaryContainer = Color(0xFF0F1620),
        secondary = secondary,
        onSecondary = contentColorFor(secondary),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = Color(0xFF131B26),
        tertiary = tertiary,
        onTertiary = contentColorFor(tertiary),
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = Color(0xFF1A1618),
        background = background,
        onBackground = Color(0xFF0F1620),
        surface = surface,
        onSurface = Color(0xFF0F1620),
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = Color(0xFF2F3A48),
        outline = outline,
        outlineVariant = lerpRgb(outline, Color.White, 0.34f),
        surfaceTint = primary,
        inverseSurface = Color(0xFF262D38),
        inverseOnSurface = Color(0xFFF2F5FA),
        inversePrimary = lerpRgb(primary, Color.White, 0.42f),
        surfaceBright = lerpRgb(surface, Color.White, 0.18f),
        surfaceDim = lerpRgb(surface, Color.Black, 0.03f),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = lerpRgb(surface, seed, 0.03f),
        surfaceContainer = lerpRgb(surface, seed, 0.06f),
        surfaceContainerHigh = lerpRgb(surface, seed, 0.09f),
        surfaceContainerHighest = lerpRgb(surface, seed, 0.12f),
    )
}

fun createDarkScheme(seed: Color): ColorScheme {
    val rawPrimary = lerpRgb(seed, Color.White, 0.26f)
    val rawSecondary = seed.shiftHue(18f, saturationScale = 0.56f, valueScale = 1.05f)
        .let { lerpRgb(it, Color(0xFFA7B3C4), 0.18f) }
    val rawTertiary = seed.shiftHue(54f, saturationScale = 0.62f, valueScale = 1.10f)

    val primary = ensureContrast(rawPrimary, DARK_GLASS_BASE, minRatio = 4.8)
    val secondary = ensureContrast(rawSecondary, DARK_GLASS_BASE, minRatio = 4.8)
    val tertiary = ensureContrast(rawTertiary, DARK_GLASS_BASE, minRatio = 4.8)
    val background = lerpRgb(Color(0xFF101520), seed, 0.11f)
    val surface = lerpRgb(Color(0xFF101520), seed, 0.09f)
    val surfaceVariant = lerpRgb(Color(0xFF3E4656), seed, 0.22f).let { lerpRgb(it, Color.Black, 0.24f) }
    val outline = lerpRgb(Color(0xFF8C96A8), seed, 0.20f)

    val primaryContainer = lerpRgb(seed, Color.Black, 0.48f)
    val secondaryContainer = lerpRgb(secondary, Color.Black, 0.44f)
    val tertiaryContainer = lerpRgb(tertiary, Color.Black, 0.46f)

    return darkColorScheme(
        primary = primary,
        onPrimary = Color(0xFF0E1624),
        primaryContainer = primaryContainer,
        onPrimaryContainer = lerpRgb(seed, Color.White, 0.78f),
        secondary = secondary,
        onSecondary = Color(0xFF0E1624),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = lerpRgb(secondary, Color.White, 0.74f),
        tertiary = tertiary,
        onTertiary = Color(0xFF141218),
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = lerpRgb(tertiary, Color.White, 0.74f),
        background = background,
        onBackground = Color(0xFFF3F7FC),
        surface = surface,
        onSurface = Color(0xFFF3F7FC),
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = Color(0xFFCFD9E6),
        outline = outline,
        outlineVariant = lerpRgb(outline, Color.Black, 0.32f),
        surfaceTint = primary,
        inverseSurface = Color(0xFFF3F7FC),
        inverseOnSurface = Color(0xFF262D38),
        inversePrimary = lerpRgb(seed, Color.Black, 0.10f),
        surfaceBright = lerpRgb(surface, Color.White, 0.08f),
        surfaceDim = lerpRgb(surface, Color.Black, 0.14f),
        surfaceContainerLowest = lerpRgb(surface, Color.Black, 0.10f),
        surfaceContainerLow = lerpRgb(surface, seed, 0.06f),
        surfaceContainer = lerpRgb(surface, seed, 0.10f),
        surfaceContainerHigh = lerpRgb(surface, seed, 0.14f),
        surfaceContainerHighest = lerpRgb(surface, seed, 0.18f),
    )
}

private fun Color.blend(other: Color, ratio: Float): Color =
    Color(ColorUtils.blendARGB(toArgb(), other.toArgb(), ratio.coerceIn(0f, 1f)))

private fun Color.shiftHue(
    degrees: Float,
    saturationScale: Float = 1f,
    valueScale: Float = 1f,
): Color {
    // Pure Kotlin RGB <-> HSV conversion so createLightScheme/createDarkScheme work in pure JVM tests
    val r = red.coerceIn(0f, 1f)
    val g = green.coerceIn(0f, 1f)
    val b = blue.coerceIn(0f, 1f)
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    var h = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    if (h < 0f) h += 360f
    val s = if (max == 0f) 0f else delta / max
    val v = max

    val nh = (h + degrees + 360f) % 360f
    val ns = (s * saturationScale).coerceIn(0f, 1f)
    val nv = (v * valueScale).coerceIn(0f, 1f)

    val c = nv * ns
    val x = c * (1f - kotlin.math.abs((nh / 60f) % 2f - 1f))
    val m = nv - c
    val (rp, gp, bp) = when {
        nh < 60f -> Triple(c, x, 0f)
        nh < 120f -> Triple(x, c, 0f)
        nh < 180f -> Triple(0f, c, x)
        nh < 240f -> Triple(0f, x, c)
        nh < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (rp + m).coerceIn(0f, 1f),
        green = (gp + m).coerceIn(0f, 1f),
        blue = (bp + m).coerceIn(0f, 1f),
        alpha = alpha
    )
}

private fun contentColorFor(background: Color): Color =
    if (background.luminance() > 0.42f) Color(0xFF17171B) else Color.White
