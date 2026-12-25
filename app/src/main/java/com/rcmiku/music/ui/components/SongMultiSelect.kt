package com.rcmiku.music.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rcmiku.music.appearance.AdaptiveTopAppBarTitle
import com.rcmiku.music.appearance.rememberAdaptiveTopAppBarColors
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.ui.icons.PlaylistInsert
import com.rcmiku.music.ui.icons.SongListAdd

/**
 * Pure multi-select state controller for song lists (unit-testable).
 */
class MultiSelectController<K> {
    var isActive: Boolean = false
        private set
    private val _selected = LinkedHashSet<K>()
    val selectedKeys: Set<K> get() = _selected.toSet()

    fun enter(initialKey: K? = null) {
        isActive = true
        if (initialKey != null) {
            _selected.add(initialKey)
        }
    }

    fun toggle(key: K) {
        if (!isActive) return
        if (!_selected.add(key)) {
            _selected.remove(key)
        }
    }

    fun selectAll(allKeys: Collection<K>) {
        if (!isActive) return
        _selected.clear()
        _selected.addAll(allKeys)
    }

    fun clear() {
        _selected.clear()
    }

    fun toggleSelectAll(allKeys: Collection<K>) {
        if (!isActive) return
        if (allKeys.isNotEmpty() && _selected.size == allKeys.size && _selected.containsAll(allKeys)) {
            _selected.clear()
        } else {
            _selected.clear()
            _selected.addAll(allKeys)
        }
    }

    fun exit() {
        isActive = false
        _selected.clear()
    }
}

class SongMultiSelectState<K> {
    var isActive by mutableStateOf(false)
        private set
    var selectedKeys by mutableStateOf<Set<K>>(emptySet())
        private set

    fun enter(initialKey: K? = null) {
        isActive = true
        selectedKeys = if (initialKey != null) setOf(initialKey) else emptySet()
    }

    fun toggle(key: K) {
        if (!isActive) return
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
    }

    fun toggleSelectAll(allKeys: Collection<K>) {
        if (!isActive) return
        selectedKeys = if (allKeys.isNotEmpty() && selectedKeys.size == allKeys.size && selectedKeys.containsAll(allKeys)) {
            emptySet()
        } else {
            LinkedHashSet(allKeys)
        }
    }

    fun exit() {
        isActive = false
        selectedKeys = emptySet()
    }
}

@Composable
fun <K> rememberSongMultiSelectState(): SongMultiSelectState<K> =
    remember { SongMultiSelectState() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMultiSelectTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit
) {
    BackHandler(onBack = onClose)
    TopAppBar(
        colors = rememberAdaptiveTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
        ),
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(imageVector = Icons.Default.Close, contentDescription = "退出多选")
            }
        },
        title = {
            AdaptiveTopAppBarTitle(text = "已选 $selectedCount 首")
        },
        actions = {
            TextButton(onClick = onToggleSelectAll) {
                Text(if (allSelected) "取消全选" else "全选")
            }
        }
    )
}

@Composable
fun MultiSelectCheckbox(
    visible: Boolean,
    checked: Boolean,
    onToggle: () -> Unit
) {
    AnimatedVisibility(visible = visible) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            modifier = Modifier.padding(end = 4.dp)
        )
    }
}

@Composable
fun SongMultiSelectActionBar(
    visible: Boolean,
    selectedCount: Int,
    bottomPadding: Dp,
    showAddToPlaylist: Boolean = true,
    showRemoveFromPlaylist: Boolean = false,
    removeFromPlaylistLabel: String = "移出歌单",
    showSecondaryAction: Boolean = false,
    secondaryActionLabel: String = "仅隐藏",
    onAddToPlaylist: () -> Unit = {},
    onPlayNext: () -> Unit = {},
    onSecondaryAction: () -> Unit = {},
    onRemoveFromPlaylist: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(180)) { it } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(160)) { it } + fadeOut(tween(140)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(bottom = bottomPadding.coerceAtLeast(10.dp))
    ) {
        val enabled = selectedCount > 0
        SnowflakeGlassSurface(
            shape = RoundedCornerShape(24.dp),
            opacityOverride = 0.72f,
            borderWidth = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showAddToPlaylist) {
                    MultiSelectBarAction(
                        icon = SongListAdd,
                        label = "加歌单",
                        enabled = enabled,
                        onClick = onAddToPlaylist,
                        modifier = Modifier.weight(1f)
                    )
                }
                MultiSelectBarAction(
                    icon = PlaylistInsert,
                    label = "下一首",
                    enabled = enabled,
                    onClick = onPlayNext,
                    modifier = Modifier.weight(1f)
                )
                if (showSecondaryAction) {
                    MultiSelectBarAction(
                        icon = androidx.compose.material.icons.Icons.Default.Close,
                        label = secondaryActionLabel,
                        enabled = enabled,
                        tint = MaterialTheme.colorScheme.secondary,
                        onClick = onSecondaryAction,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (showRemoveFromPlaylist) {
                    MultiSelectBarAction(
                        icon = Icons.Outlined.Delete,
                        label = removeFromPlaylistLabel,
                        enabled = enabled,
                        tint = MaterialTheme.colorScheme.error,
                        onClick = onRemoveFromPlaylist,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiSelectBarAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1
        )
    }
}
