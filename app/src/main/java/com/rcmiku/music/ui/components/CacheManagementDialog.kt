package com.rcmiku.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.rcmiku.music.R
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.playback.CacheLimitPolicy
import com.rcmiku.music.playback.CacheLimitValidation
import com.rcmiku.music.playback.CacheSizeUnit
import com.rcmiku.music.ui.designsystem.SnowflakeActionButton
import com.rcmiku.music.ui.designsystem.SnowflakeSegmentedRow
import com.rcmiku.music.ui.designsystem.SnowflakeSlider
import com.rcmiku.music.ui.glass.LocalEffectiveDarkTheme
import com.rcmiku.music.ui.glass.LocalUiStyleMode
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import java.util.Locale
import kotlin.math.roundToLong

val AudioCacheSizeOptions: List<Long> = CacheLimitPolicy.PRESET_SIZES_BYTES

@Composable
fun CacheManagementDialog(
    cacheSpaceBytes: Long,
    currentMaxBytes: Long,
    onMaxSizeSelected: (Long) -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit,
    availableStorageBytes: Long? = null,
) {
    val uiStyle = LocalUiStyleMode.current
    val isDark = LocalEffectiveDarkTheme.current
    val initiallyCustom = !CacheLimitPolicy.isPresetSize(currentMaxBytes)
    val (initialText, initialUnit) = remember(currentMaxBytes) {
        CacheLimitPolicy.toInitialDraft(currentMaxBytes)
    }

    var customSelected by remember(currentMaxBytes) { mutableStateOf(initiallyCustom) }
    var customUnit by remember(currentMaxBytes) { mutableStateOf(initialUnit) }
    var customInputText by remember(currentMaxBytes) { mutableStateOf(initialText) }
    var pendingShrinkBytes by remember { mutableStateOf<Long?>(null) }

    val validation = remember(customInputText, customUnit, cacheSpaceBytes, availableStorageBytes) {
        CacheLimitPolicy.validateCustomLimit(
            rawInput = customInputText,
            unit = customUnit,
            currentUsedBytes = cacheSpaceBytes,
            availableDeviceBytes = availableStorageBytes
        )
    }

    fun requestApplyLimit(targetBytes: Long) {
        val evictBytes = CacheLimitPolicy.computeEvictionEstimateBytes(cacheSpaceBytes, targetBytes)
        if (evictBytes > 0L) {
            pendingShrinkBytes = targetBytes
        } else {
            onMaxSizeSelected(targetBytes)
            customSelected = !CacheLimitPolicy.isPresetSize(targetBytes)
        }
    }

    val sliderRange = if (customUnit == CacheSizeUnit.GB) 1f..32f else 128f..2048f
    val sliderFloatValue = remember(customInputText, customUnit) {
        val parsed = customInputText.trim().toFloatOrNull()
        (parsed ?: sliderRange.start).coerceIn(sliderRange.start, sliderRange.endInclusive)
    }

    Dialog(onDismissRequest = onDismiss) {
        val content: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 18.dp)
            ) {
                Text(
                    text = stringResource(R.string.cache_management),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                Text(
                    text = "当前已用：${formatCacheSize(cacheSpaceBytes)} · 当前上限：${formatCacheSize(currentMaxBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                )
                if (availableStorageBytes != null && availableStorageBytes > 0L) {
                    Text(
                        text = "设备剩余可用存储：${formatCacheSize(availableStorageBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = "这里设置的是缓存上限，不会立即占用对应空间；缓存保存在系统缓存目录，并非永久离线下载。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                )

                Text(
                    text = stringResource(R.string.cache_limit),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp),
                )
                Column(modifier = Modifier.selectableGroup()) {
                    AudioCacheSizeOptions.forEach { sizeBytes ->
                        val selected = !customSelected && currentMaxBytes == sizeBytes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .selectable(
                                    selected = selected,
                                    onClick = {
                                        if (sizeBytes != currentMaxBytes) {
                                            requestApplyLimit(sizeBytes)
                                        } else {
                                            customSelected = false
                                        }
                                    },
                                    role = Role.RadioButton,
                                )
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = formatCacheSize(sizeBytes),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .selectable(
                                selected = customSelected,
                                onClick = {
                                    customSelected = true
                                },
                                role = Role.RadioButton,
                            )
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = customSelected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        val customLabel = if (initiallyCustom) {
                            "自定义（当前 ${formatCacheSize(currentMaxBytes)}）"
                        } else {
                            "自定义"
                        }
                        Text(
                            text = customLabel,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                AnimatedVisibility(
                    visible = customSelected,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val units = listOf(CacheSizeUnit.GB, CacheSizeUnit.MB)
                        SnowflakeSegmentedRow(
                            items = units,
                            selectedIndex = units.indexOf(customUnit).coerceAtLeast(0),
                            onSelectedIndexChange = { index ->
                                val targetUnit = units[index]
                                if (targetUnit != customUnit) {
                                    val validBytes = (validation as? CacheLimitValidation.Valid)?.bytes
                                    customUnit = targetUnit
                                    if (validBytes != null) {
                                        customInputText = if (targetUnit == CacheSizeUnit.GB) {
                                            val gbTenths = ((validBytes.toDouble() / CacheLimitPolicy.BYTES_PER_GB) * 10.0).roundToLong() / 10.0
                                            if (gbTenths % 1.0 == 0.0) gbTenths.toLong().toString()
                                            else String.format(Locale.US, "%.1f", gbTenths)
                                        } else {
                                            (validBytes.toDouble() / CacheLimitPolicy.BYTES_PER_MB).roundToLong().toString()
                                        }
                                    }
                                }
                            },
                            label = { it.label }
                        )

                        OutlinedTextField(
                            value = customInputText,
                            onValueChange = { customInputText = it },
                            label = { Text("上限数值（${customUnit.label}）") },
                            placeholder = {
                                Text(if (customUnit == CacheSizeUnit.GB) "如 4 或 8.5" else "如 1536")
                            },
                            singleLine = true,
                            isError = validation is CacheLimitValidation.Invalid,
                            supportingText = {
                                when (validation) {
                                    is CacheLimitValidation.Invalid -> {
                                        Text(validation.errorMessage)
                                    }
                                    is CacheLimitValidation.Valid -> {
                                        Text("设为 ${formatCacheSize(validation.bytes)}（最低 128 MB，最高 64 GB）")
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        SnowflakeSlider(
                            value = sliderFloatValue,
                            onValueChange = { raw ->
                                customInputText = if (customUnit == CacheSizeUnit.GB) {
                                    val halfStep = (raw * 2f).roundToLong() / 2.0
                                    if (halfStep % 1.0 == 0.0) halfStep.toLong().toString()
                                    else String.format(Locale.US, "%.1f", halfStep)
                                } else {
                                    val snapped = ((raw / 64f).roundToLong() * 64L)
                                        .coerceIn(128L, 2048L)
                                    snapped.toString()
                                }
                            },
                            valueRange = sliderRange
                        )

                        if (validation is CacheLimitValidation.Valid) {
                            if (validation.exceedsFreeSpace) {
                                Text(
                                    text = "提示：所设上限超过当前设备剩余可用空间，实际缓存仍会受手机存储限制。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            if (validation.estimatedEvictBytes > 0L) {
                                Text(
                                    text = "将自动清理约 ${formatCacheSize(validation.estimatedEvictBytes)} 的旧缓存以释放空间。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            SnowflakeActionButton(
                                onClick = {
                                    val target = (validation as? CacheLimitValidation.Valid)?.bytes ?: return@SnowflakeActionButton
                                    requestApplyLimit(target)
                                },
                                enabled = validation is CacheLimitValidation.Valid
                            ) {
                                Text("确认应用")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onClearCache) {
                        Text(stringResource(R.string.clear_cache))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.done))
                    }
                }
            }
        }

        if (uiStyle == UiStyleMode.LIQUID_GLASS) {
            SnowflakeGlassSurface(
                shape = MaterialTheme.shapes.extraLarge,
                opacityOverride = if (isDark) 0.72f else 0.88f,
                borderWidth = 1.dp,
                content = { content() }
            )
        } else {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                content()
            }
        }
    }

    pendingShrinkBytes?.let { targetBytes ->
        val evictBytes = CacheLimitPolicy.computeEvictionEstimateBytes(cacheSpaceBytes, targetBytes)
        Dialog(
            onDismissRequest = { pendingShrinkBytes = null },
            onConfirmation = {
                pendingShrinkBytes = null
                customSelected = !CacheLimitPolicy.isPresetSize(targetBytes)
                onMaxSizeSelected(targetBytes)
            },
            dialogTitle = "确认调小缓存上限？",
            dialogText = "新上限为 ${formatCacheSize(targetBytes)}，将自动清理约 ${formatCacheSize(evictBytes)} 的旧缓存以释放空间。"
        )
    }
}

fun formatCacheSize(bytes: Long): String = CacheLimitPolicy.formatBytes(bytes)
