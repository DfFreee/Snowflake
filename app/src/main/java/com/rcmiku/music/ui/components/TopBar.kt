package com.rcmiku.music.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rcmiku.music.R
import com.rcmiku.music.appearance.BackdropMode
import com.rcmiku.music.ui.glass.LocalAppearanceSettings
import com.rcmiku.music.ui.glass.snowflakeGlass
import com.rcmiku.music.ui.navigation.Screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(navController: NavHostController, @StringRes titleRes: Int) {
    val appearance = LocalAppearanceSettings.current
    val useGlass = appearance.backdropMode != BackdropMode.SOLID_M3

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = if (useGlass) Color.Transparent else Color.Unspecified
        ),
        modifier = if (useGlass) {
            Modifier
                .fillMaxWidth()
                .snowflakeGlass(
                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                    opacityOverride = (appearance.glassOpacity * 0.65f).coerceAtLeast(0.08f),
                    borderWidth = 0.5.dp
                )
        } else {
            Modifier.fillMaxWidth()
        },
        title = { Text(stringResource(titleRes)) },
        actions = {
            IconButton(onClick = {
                navController.navigate(Screen.Search.route)
            }) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.search)
                )
            }
            IconButton(onClick = {
                navController.navigate(Screen.Settings.route)
            }) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.settings)
                )
            }
        }
    )
}
