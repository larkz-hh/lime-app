package xyz.larkzhh.lime.navigation.graph

import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.navArgument
import xyz.larkzhh.lime.navigation.route.Screen
import xyz.larkzhh.lime.ui.publish.CoverPickerScreen
import xyz.larkzhh.lime.ui.publish.PhotoPickerScreen
import xyz.larkzhh.lime.ui.publish.PublishScreen
import xyz.larkzhh.lime.ui.publish.VideoPublishScreen
import xyz.larkzhh.lime.ui.publish.viewmodel.PublishViewModel
import xyz.larkzhh.lime.ui.publish.viewmodel.VideoPublishViewModel

internal fun NavGraphBuilder.publishGraph(
    navController: NavHostController,
    onPublished: () -> Unit,
    onDraftSaved: () -> Unit = onPublished,
) {
    navigation(startDestination = Screen.PhotoPicker.route, route = Screen.Publish.route) {
        composable(
            route = Screen.PhotoPicker.ROUTE,
            arguments = listOf(
                navArgument(Screen.PhotoPicker.ARG_REPLACE) {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) { entry ->
            val parentEntry = remember(entry) {
                navController.getBackStackEntry(Screen.Publish.route)
            }
            val viewModel: PublishViewModel = hiltViewModel(parentEntry)
            val videoViewModel: VideoPublishViewModel = hiltViewModel(parentEntry)
            PhotoPickerScreen(
                navController = navController,
                viewModel = viewModel,
                videoViewModel = videoViewModel,
                replaceMode = entry.arguments?.getBoolean(Screen.PhotoPicker.ARG_REPLACE) ?: false,
            )
        }
        composable(Screen.NotePublish.route) { entry ->
            val parentEntry = remember(entry) {
                navController.getBackStackEntry(Screen.Publish.route)
            }
            PublishScreen(
                navController = navController,
                viewModel = hiltViewModel(parentEntry),
                onPublished = onPublished,
                onDraftSaved = onDraftSaved,
            )
        }
        composable(Screen.VideoPublish.route) { entry ->
            val parentEntry = remember(entry) {
                navController.getBackStackEntry(Screen.Publish.route)
            }
            VideoPublishScreen(
                navController = navController,
                viewModel = hiltViewModel(parentEntry),
                onPublished = onPublished,
                onDraftSaved = onDraftSaved,
            )
        }
        composable(Screen.CoverPicker.route) { entry ->
            val parentEntry = remember(entry) {
                navController.getBackStackEntry(Screen.Publish.route)
            }
            CoverPickerScreen(navController = navController, viewModel = hiltViewModel(parentEntry))
        }
    }
}

internal fun NavHostController.returnToHomeAfterPublish() {
    navigate(Screen.Home.route) {
        popUpTo(Screen.Home.route) { inclusive = false }
        launchSingleTop = true
    }
}
