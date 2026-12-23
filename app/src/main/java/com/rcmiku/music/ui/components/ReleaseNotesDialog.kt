package com.rcmiku.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.rcmiku.music.appearance.UiStyleMode
import com.rcmiku.music.ui.designsystem.SnowflakeActionButton
import com.rcmiku.music.ui.glass.LocalUiStyleMode
import com.rcmiku.music.ui.glass.SnowflakeGlassSurface
import com.rcmiku.music.update.ReleaseNoteEntry

/**
 * Post-upgrade What's New dialog honoring both pure UI modes (Material 3 / Liquid Glass).
 */
@Composable
fun ReleaseNotesDialog(
    entry: ReleaseNoteEntry,
    onDismiss: () -> Unit
) {
    val uiStyle = LocalUiStyleMode.current
    if (uiStyle == UiStyleMode.MATERIAL_3) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    text = entry.title,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                ReleaseNotesBulletList(entry.highlights)
            },
            confirmButton = {
                SnowflakeActionButton(onClick = onDismiss) {
                    Text("知道了")
                }
            }
        )
        return
    }

    Dialog(onDismissRequest = onDismiss) {
        SnowflakeGlassSurface(
            shape = RoundedCornerShape(28.dp),
            opacityOverride = 0.56f,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "v${entry.versionName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "更新内容",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                ReleaseNotesBulletList(entry.highlights)

                Spacer(Modifier.height(2.dp))
                SnowflakeActionButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("知道了", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ReleaseNotesBulletList(highlights: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        highlights.forEach { item ->
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
