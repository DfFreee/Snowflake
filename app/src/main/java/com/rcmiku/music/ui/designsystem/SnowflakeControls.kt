package com.rcmiku.music.ui.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import com.rcmiku.music.ui.glass.LocalEffectiveDarkTheme
import com.rcmiku.music.ui.glass.LocalUiStyleMode
import com.rcmiku.music.ui.glass.snowflakeGlass

/**
 * Shared list-row surface container used identically by Item.kt and custom rows
 * (such as Bilibili favorite tracks in PlaylistScreen) so complex wallpapers never leave naked rows.
 */
@Composable
fun Modifier.snowflakeListRowContainer(): Modifier {
    val appearance = LocalAppearanceSettings.current
    val uiStyle = LocalUiStyleMode.current
    val hasCustomWallpaper = appearance.backdropMode == BackdropMode.CUSTOM_IMAGE &&
        appearance.hasCustomWallpaper
    val useReadabilityBackdrop = hasCustomWallpaper && appearance.listTextReadabilityBackdrop
    if (!useReadabilityBackdrop) return this

    val shape = RoundedCornerShape(14.dp)
    return if (uiStyle == UiStyleMode.MATERIAL_3) {
        this
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f))
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = shape
            )
    } else {
        this
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f))
            .border(
                width = 0.6.dp,
                color = if (LocalEffectiveDarkTheme.current) {
                    Color.White.copy(alpha = 0.14f)
                } else {
                    Color.White.copy(alpha = 0.55f)
                },
                shape = shape
            )
    }
}

/**
 * Unified Slider primitive:
 * - MATERIAL_3: standard Material 3 Slider.
 * - LIQUID_GLASS: slim 4dp translucent track, glowing active fill, elastic pearl thumb.
 */
@Composable
fun SnowflakeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors? = null,
    activeColorOverride: Color? = null
) {
    val uiStyle = LocalUiStyleMode.current
    if (uiStyle == UiStyleMode.MATERIAL_3) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            enabled = enabled,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished,
            colors = colors ?: SliderDefaults.colors()
        )
        return
    }

    val isDark = LocalEffectiveDarkTheme.current
    val activeColor = activeColorOverride ?: MaterialTheme.colorScheme.primary
    val inactiveColor = if (isDark) {
        Color.White.copy(alpha = 0.22f)
    } else {
        Color.Black.copy(alpha = 0.14f)
    }
    var isDragging by remember { mutableStateOf(false) }
    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isDragging) 9.dp else 7.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sliderThumbRadius"
    )
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun mapOffsetToValue(x: Float, totalWidth: Float): Float {
        val rawFrac = (x / totalWidth.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val rawVal = valueRange.start + rawFrac * span
        return if (steps > 0) {
            val stepCount = steps + 1
            val snapped = kotlin.math.round(rawFrac * stepCount) / stepCount
            (valueRange.start + snapped * span).coerceIn(valueRange.start, valueRange.endInclusive)
        } else {
            rawVal.coerceIn(valueRange.start, valueRange.endInclusive)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .let { base ->
                if (!enabled) base else base
                    .pointerInput(valueRange, steps) {
                        detectTapGestures { offset ->
                            latestOnChange(mapOffsetToValue(offset.x, size.width.toFloat()))
                            latestOnFinished?.invoke()
                        }
                    }
                    .pointerInput(valueRange, steps) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                latestOnChange(mapOffsetToValue(offset.x, size.width.toFloat()))
                            },
                            onDragEnd = {
                                isDragging = false
                                latestOnFinished?.invoke()
                            },
                            onDragCancel = {
                                isDragging = false
                                latestOnFinished?.invoke()
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                latestOnChange(mapOffsetToValue(change.position.x, size.width.toFloat()))
                            }
                        )
                    }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
        ) {
            val trackH = 4.dp.toPx()
            val padH = 9.dp.toPx()
            val usableW = (size.width - padH * 2f).coerceAtLeast(1f)
            val cy = size.height * 0.5f
            val corner = CornerRadius(trackH * 0.5f, trackH * 0.5f)
            val alphaScale = if (enabled) 1f else 0.42f

            drawRoundRect(
                color = inactiveColor.copy(alpha = inactiveColor.alpha * alphaScale),
                topLeft = Offset(padH, cy - trackH * 0.5f),
                size = Size(usableW, trackH),
                cornerRadius = corner
            )

            val thumbX = padH + usableW * fraction
            if (fraction > 0f) {
                drawRoundRect(
                    color = activeColor.copy(alpha = 0.28f * alphaScale),
                    topLeft = Offset(padH, cy - trackH * 0.9f),
                    size = Size((usableW * fraction).coerceAtLeast(trackH), trackH * 1.8f),
                    cornerRadius = CornerRadius(trackH, trackH)
                )
                drawRoundRect(
                    color = activeColor.copy(alpha = alphaScale),
                    topLeft = Offset(padH, cy - trackH * 0.5f),
                    size = Size((usableW * fraction).coerceAtLeast(trackH), trackH),
                    cornerRadius = corner
                )
            }

            val rPx = thumbRadiusDp.toPx()
            if (isDragging) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.24f),
                    radius = rPx * 1.55f,
                    center = Offset(thumbX, cy)
                )
            }
            drawCircle(
                color = Color.Black.copy(alpha = if (isDark) 0.35f else 0.16f),
                radius = rPx + 0.8.dp.toPx(),
                center = Offset(thumbX, cy + 1.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = alphaScale),
                radius = rPx,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = activeColor.copy(alpha = 0.32f * alphaScale),
                radius = rPx * 0.42f,
                center = Offset(thumbX, cy)
            )
        }
    }
}

/**
 * Unified Switch primitive:
 * - MATERIAL_3: standard Material 3 Switch.
 * - LIQUID_GLASS: sleek 48x28dp borderless glass pill with spring-animated pearl thumb.
 */
@Composable
fun SnowflakeSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val uiStyle = LocalUiStyleMode.current
    if (uiStyle == UiStyleMode.MATERIAL_3) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled
        )
        return
    }

    val isDark = LocalEffectiveDarkTheme.current
    val primary = MaterialTheme.colorScheme.primary
    val trackColor by animateColorAsState(
        targetValue = when {
            checked -> primary.copy(alpha = if (enabled) 0.90f else 0.45f)
            isDark -> Color.White.copy(alpha = if (enabled) 0.16f else 0.08f)
            else -> Color.Black.copy(alpha = if (enabled) 0.10f else 0.05f)
        },
        animationSpec = tween(180),
        label = "glassSwitchTrack"
    )
    val borderColor = when {
        checked -> Color.White.copy(alpha = 0.38f)
        isDark -> Color.White.copy(alpha = 0.24f)
        else -> Color.Black.copy(alpha = 0.12f)
    }
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "glassSwitchThumb"
    )
    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .width(48.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(width = 0.8.dp, color = borderColor, shape = CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .shadow(elevation = if (checked) 3.dp else 1.5.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.White, Color(0xFFF0F5FC))
                    )
                )
        )
    }
}

/**
 * Unified segmented selector primitive:
 * - MATERIAL_3: standard Material 3 SingleChoiceSegmentedButtonRow.
 * - LIQUID_GLASS: unified seamless glass capsule slot with raised active pill (no divider lines).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SnowflakeSegmentedRow(
    items: List<T>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier
) {
    val uiStyle = LocalUiStyleMode.current
    if (uiStyle == UiStyleMode.MATERIAL_3) {
        SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = index == selectedIndex,
                    onClick = { onSelectedIndexChange(index) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = items.size),
                    label = {
                        Text(
                            text = label(item),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
        return
    }

    val isDark = LocalEffectiveDarkTheme.current
    val slotBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val slotBorder = if (isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.65f)
    val activeBg = if (isDark) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
    } else {
        Color.White.copy(alpha = 0.88f)
    }
    val activeBorder = if (isDark) {
        Color.White.copy(alpha = 0.36f)
    } else {
        Color.White.copy(alpha = 0.96f)
    }
    val activeText = if (isDark) Color(0xFFF6FAFF) else MaterialTheme.colorScheme.onSurface
    val inactiveText = if (isDark) Color(0xFFD6E2F0).copy(alpha = 0.86f) else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(slotBg)
            .border(0.8.dp, slotBorder, RoundedCornerShape(50))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) activeBg else Color.Transparent,
                animationSpec = tween(160),
                label = "segPillBg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .then(
                        if (selected) {
                            Modifier.border(0.8.dp, activeBorder, RoundedCornerShape(50))
                        } else Modifier
                    )
                    .clickable { onSelectedIndexChange(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label(item),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) activeText else inactiveText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
        }
    }
}

/**
 * Primary action button aligned with UiStyleMode.
 */
@Composable
fun SnowflakeActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit
) {
    val uiStyle = LocalUiStyleMode.current
    if (uiStyle == UiStyleMode.MATERIAL_3) {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            contentPadding = contentPadding,
            colors = colors ?: ButtonDefaults.filledTonalButtonColors(),
            content = content
        )
        return
    }

    val isDark = LocalEffectiveDarkTheme.current
    val primary = MaterialTheme.colorScheme.primary
    val bg = if (enabled) {
        primary.copy(alpha = if (isDark) 0.80f else 0.88f)
    } else {
        primary.copy(alpha = 0.30f)
    }
    val fg = MaterialTheme.colorScheme.onPrimary
    val border = Brush.linearGradient(
        colors = listOf(Color.White.copy(alpha = 0.55f), primary.copy(alpha = 0.35f))
    )
    CompositionLocalProvider(LocalContentColor provides fg) {
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(50))
                .background(bg)
                .border(0.9.dp, border, RoundedCornerShape(50))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * Secondary action button that NEVER looks invisible or naked over complex wallpapers:
 * - MATERIAL_3: standard OutlinedButton.
 * - LIQUID_GLASS: translucent frosted glass pill with crisp border and high-contrast content.
 */
@Composable
fun SnowflakeSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
    border: BorderStroke? = null,
    content: @Composable RowScope.() -> Unit
) {
    val uiStyle = LocalUiStyleMode.current
    if (uiStyle == UiStyleMode.MATERIAL_3) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            border = border ?: BorderStroke(
                width = if (highlighted) 2.dp else 1.dp,
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            ),
            contentPadding = contentPadding,
            content = content
        )
        return
    }

    val isDark = LocalEffectiveDarkTheme.current
    val fg = when {
        highlighted -> if (isDark) Color(0xFFB5E0FF) else MaterialTheme.colorScheme.primary
        isDark -> Color(0xFFF3F8FF)
        else -> Color(0xFF101925)
    }
    val tint = if (highlighted) {
        MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.30f else 0.16f)
    } else null
    val effectiveOpacity = if (highlighted) 0.38f else 0.34f
    val borderW = if (highlighted) 1.5.dp else 0.9.dp
    CompositionLocalProvider(LocalContentColor provides if (enabled) fg else fg.copy(alpha = 0.45f)) {
        Row(
            modifier = modifier
                .snowflakeGlass(
                    shape = RoundedCornerShape(50),
                    tintColor = tint,
                    opacityOverride = effectiveOpacity,
                    borderWidth = borderW
                )
                .clickable(enabled = enabled, onClick = onClick)
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}
