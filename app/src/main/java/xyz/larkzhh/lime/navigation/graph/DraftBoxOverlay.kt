package xyz.larkzhh.lime.navigation.graph

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import xyz.larkzhh.lime.navigation.route.Screen
import xyz.larkzhh.lime.ui.draft.DraftBoxScreen
import xyz.larkzhh.lime.ui.draft.DraftListRefresh
import xyz.larkzhh.lime.ui.comment.CommentPhotoPickerScreen

private const val DRAFT_LIST_ROUTE = "draft_list"

/**
 * 草稿箱覆盖层。
 */
@Composable
fun DraftBoxOverlay(
    mainNavController: NavHostController,
    onClose: () -> Unit,
) {
    val innerNavController = rememberNavController()
    val close by rememberUpdatedState(onClose)

    BackHandler {
        if (!innerNavController.popBackStack()) onClose()
    }

    NavHost(
        navController = innerNavController,
        startDestination = DRAFT_LIST_ROUTE,
    ) {
        // 草稿列表
        composable(DRAFT_LIST_ROUTE) {
            DraftBoxScreen(navController = innerNavController, onClose = onClose)
        }
        publishGraph(
            navController = innerNavController,
            onPublished = {
                close()
                mainNavController.returnToHomeAfterPublish()
            },
            onDraftSaved = {
                DraftListRefresh.pending = true
                if (!innerNavController.popBackStack(Screen.Publish.route, inclusive = true)) {
                    innerNavController.popBackStack()
                }
            },
        )
        // 图文草稿相册选择页
        composable(Screen.CommentPhotoPicker.route) { CommentPhotoPickerScreen(innerNavController) }
    }
}
