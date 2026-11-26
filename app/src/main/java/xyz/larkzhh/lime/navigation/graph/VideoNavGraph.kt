package xyz.larkzhh.lime.navigation.graph

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import xyz.larkzhh.lime.navigation.route.Screen
import xyz.larkzhh.lime.ui.comment.CommentPhotoPickerScreen
import xyz.larkzhh.lime.ui.profile.edit.EditProfileScreen
import xyz.larkzhh.lime.ui.profile.history.BrowseHistoryScreen
import xyz.larkzhh.lime.ui.qrscan.QrScanScreen
import xyz.larkzhh.lime.ui.video.feed.VideoFeedScreen
import xyz.larkzhh.lime.ui.video.feed.VideoFeedViewModel
import xyz.larkzhh.lime.ui.video.player.SyncPiPPlayState
import xyz.larkzhh.lime.ui.video.player.VideoPage
import xyz.larkzhh.lime.ui.video.player.VideoPlayerManager

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoNavGraph(
    noteId: Long,
    source: String,
    isInPip: Boolean,
    playerManager: VideoPlayerManager,
    onEnterMiniPlayer: (videoWidth: Int, videoHeight: Int) -> Unit,
    onPipPausedChanged: (paused: Boolean) -> Unit = {},
    onExit: () -> Unit,
) {
    val navController = rememberNavController()
    val exit by rememberUpdatedState(onExit)

    BackHandler {
        if (!navController.popBackStack()) onExit()
    }

    NavHost(
        navController = navController,
        startDestination = Screen.VideoFeed.createRoute(noteId, source),
    ) {
        videoDestinations(navController, onExit = { exit() }) {
            if (isInPip) {
                val viewModel: VideoFeedViewModel = hiltViewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val item = uiState.items.getOrNull(uiState.currentIndex)
                if (item != null) {
                    // 小窗与 app 内视频状态同步
                    SyncPiPPlayState(
                        noteId = item.id,
                        playerManager = playerManager,
                        onPausedChanged = { paused ->
                            viewModel.setPaused(item.id, paused)
                            onPipPausedChanged(paused)
                        },
                    )
                    VideoPage(
                        noteId = item.id,
                        playUrl = item.video.playUrl,
                        width = item.video.width,
                        height = item.video.height,
                        isActive = true,
                        userPaused = item.id in uiState.pausedNoteIds,
                        playerManager = playerManager,
                        onTogglePlay = {},
                        title = item.title,
                        showPauseIcon = false,
                    )
                }
            } else {
                VideoFeedScreen(
                    navController = navController,
                    playerManager = playerManager,
                    onEnterMiniPlayer = onEnterMiniPlayer,
                    onExit = onExit,
                )
            }
        }
    }
}

internal fun NavGraphBuilder.videoDestinations(
    navController: NavHostController,
    onExit: () -> Unit,
    videoFeed: @Composable () -> Unit,
) {
    composable(
        route = Screen.VideoFeed.ROUTE,
        arguments = listOf(
            navArgument("noteId") { type = NavType.LongType },
            navArgument("source") {
                type = NavType.StringType
                defaultValue = Screen.VideoFeed.SOURCE_RECOMMENDATION
            },
        ),
    ) { videoFeed() }

    profileDestinations(navController)
    chatDestinations(navController)
    noteDetailDestination(navController)
    composable(Screen.BrowseHistory.route) { BrowseHistoryScreen(navController) }
    composable(Screen.EditProfile.route) { EditProfileScreen(navController) }
    composable(Screen.QrScan.route) { QrScanScreen(navController) }
    composable(Screen.CommentPhotoPicker.route) { CommentPhotoPickerScreen(navController) }
    publishGraph(navController, onPublished = onExit)
}
