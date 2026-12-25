package com.rcmiku.music.ui.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.rcmiku.music.constants.EmphasizedAccelerateEasing
import com.rcmiku.music.constants.EmphasizedDecelerateEasing
import com.rcmiku.music.ui.screen.AlbumScreen
import com.rcmiku.music.ui.screen.AlbumSublistScreen
import com.rcmiku.music.ui.screen.AppearanceSettingsScreen
import com.rcmiku.music.ui.screen.ArtistScreen
import com.rcmiku.music.ui.screen.CloudSongScreen
import com.rcmiku.music.ui.screen.DislikedTracksScreen
import com.rcmiku.music.ui.screen.ExploreScreen
import com.rcmiku.music.ui.screen.HomeScreen
import com.rcmiku.music.ui.screen.LibraryScreen
import com.rcmiku.music.ui.screen.ListScreen
import com.rcmiku.music.ui.screen.ListeningStatsScreen
import com.rcmiku.music.ui.screen.LocalMusicScreen
import com.rcmiku.music.ui.screen.LoginScreen
import com.rcmiku.music.ui.screen.PlaylistScreen
import com.rcmiku.music.ui.screen.PodcastLibraryScreen
import com.rcmiku.music.ui.screen.ProgramRadioScreen
import com.rcmiku.music.ui.screen.RecognizeScreen
import com.rcmiku.music.ui.screen.RecordScreen
import com.rcmiku.music.ui.screen.SearchScreen
import com.rcmiku.music.ui.screen.SettingsScreen
import com.rcmiku.music.ui.screen.UserPlaylistScreen
import com.rcmiku.music.ui.screen.VideoAudioExtractorScreen
import com.rcmiku.music.ui.screen.WallpaperCropScreen

val LocalBottomContentPadding = staticCompositionLocalOf { 0.dp }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NavGraph(
    navController: NavHostController,
    tabBottomPadding: Dp,
    secondaryBottomPadding: Dp
) {
    CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
        SharedTransitionLayout {
            NavHost(
                navController = navController,
                startDestination = Screen.Home.route,
                enterTransition = {
                    slideInHorizontally(
                        animationSpec = tween(durationMillis = 220, easing = EmphasizedDecelerateEasing),
                        initialOffsetX = { (it * 0.08f).toInt() }
                    ) + fadeIn(
                        animationSpec = tween(durationMillis = 220, easing = EmphasizedDecelerateEasing)
                    )
                },
                exitTransition = {
                    slideOutHorizontally(
                        animationSpec = tween(durationMillis = 200, easing = EmphasizedAccelerateEasing),
                        targetOffsetX = { -(it * 0.04f).toInt() }
                    ) + fadeOut(
                        animationSpec = tween(durationMillis = 160, easing = EmphasizedAccelerateEasing)
                    )
                },
                popEnterTransition = {
                    slideInHorizontally(
                        animationSpec = tween(durationMillis = 220, easing = EmphasizedDecelerateEasing),
                        initialOffsetX = { -(it * 0.04f).toInt() }
                    ) + fadeIn(
                        animationSpec = tween(durationMillis = 220, easing = EmphasizedDecelerateEasing)
                    )
                },
                popExitTransition = {
                    slideOutHorizontally(
                        animationSpec = tween(durationMillis = 200, easing = EmphasizedAccelerateEasing),
                        targetOffsetX = { (it * 0.08f).toInt() }
                    ) + fadeOut(
                        animationSpec = tween(durationMillis = 160, easing = EmphasizedAccelerateEasing)
                    )
                }
            ) {
            composable(Screen.Home.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides tabBottomPadding) {
                    HomeScreen(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                }
            }
            composable(Screen.Explore.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides tabBottomPadding) {
                    ExploreScreen(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                }
            }
            composable(Screen.Library.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides tabBottomPadding) {
                    LibraryScreen(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                }
            }
            composable(Screen.Settings.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    SettingsScreen(navController = navController)
                }
            }
            composable(Screen.Login.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    LoginScreen(navController = navController)
                }
            }
            composable(Screen.Search.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    SearchScreen(navController = navController)
                }
            }
            composable(Screen.LocalMusic.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    LocalMusicScreen(navController = navController)
                }
            }
            composable(Screen.VideoAudioExtractor.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    VideoAudioExtractorScreen(navController = navController)
                }
            }
            composable(Screen.PodcastLibrary.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    PodcastLibraryScreen(navController = navController)
                }
            }
            composable(Screen.Recognize.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    RecognizeScreen(navController = navController)
                }
            }
            composable(Screen.Appearance.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    AppearanceSettingsScreen(navController = navController)
                }
            }
            composable(Screen.WallpaperCrop.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    WallpaperCropScreen(navController = navController)
                }
            }
            composable(Screen.DislikedTracks.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    DislikedTracksScreen(navController = navController)
                }
            }
            composable(Screen.ListeningStats.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    ListeningStatsScreen(navController = navController)
                }
            }
            composable<PlaylistNav> {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    PlaylistScreen(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                }
            }
            composable<AlbumNav> {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    AlbumScreen(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                }
            }
            composable(Screen.TopList.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    ListScreen(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                }
            }
            composable(Screen.AlbumSublist.route) {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    AlbumSublistScreen(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                }
            }
            composable<UserPlayListNav> {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    UserPlaylistScreen(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                }
            }
            composable<RecordNav> {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    RecordScreen(navController = navController)
                }
            }
            composable<CloudSongNav> {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    CloudSongScreen(navController = navController)
                }
            }
            composable<ArtistNav> {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    ArtistScreen(navController = navController)
                }
            }
            composable<RadioNav> {
                CompositionLocalProvider(LocalBottomContentPadding provides secondaryBottomPadding) {
                    ProgramRadioScreen(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                }
            }
            }
        }
    }
}
