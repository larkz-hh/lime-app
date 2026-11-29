package xyz.larkzhh.lime.navigation.graph

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import xyz.larkzhh.lime.navigation.route.Screen
import xyz.larkzhh.lime.navigation.route.markAuthorFrameDrawn
import xyz.larkzhh.lime.ui.detail.DetailScreen
import xyz.larkzhh.lime.ui.follow.FollowListScreen
import xyz.larkzhh.lime.ui.profile.ProfileScreen
import xyz.larkzhh.lime.ui.profile.state.AuthorProfileStore
import xyz.larkzhh.swipeback.ScrimBox
import xyz.larkzhh.swipeback.SwipeBackNavState

internal fun NavGraphBuilder.profileDestinations(navController: NavHostController) {
    composable(
        route = Screen.UserProfile.ROUTE,
        arguments = listOf(navArgument("userId") { type = NavType.LongType }),
        enterTransition = {
            if (SwipeBackNavState.suppressForwardEnter) {
                EnterTransition.None
            } else {
                slideInHorizontally(initialOffsetX = { it })
            }
        },
        popEnterTransition = {
            if (SwipeBackNavState.suppressPopAnim) {
                EnterTransition.None
            } else {
                slideInHorizontally(animationSpec = tween(220), initialOffsetX = { -it / 4 })
            }
        },
        popExitTransition = {
            if (SwipeBackNavState.suppressPopAnim) {
                ExitTransition.None
            } else {
                slideOutHorizontally(animationSpec = tween(220), targetOffsetX = { it })
            }
        },
    ) { entry ->
        val userId = entry.arguments?.getLong("userId") ?: return@composable
        val session = AuthorProfileStore.get(userId)
        Box(Modifier.drawWithContent {
            drawContent()
            entry.markAuthorFrameDrawn()
        }) {
            ScrimBox(entry.id) {
                if (session != null) {
                    ProfileScreen(
                        navController = navController,
                        userId = userId,
                        viewModel = session.profileViewModel,
                        notesViewModel = session.notesViewModel,
                        session = session,
                    )
                } else {
                    ProfileScreen(navController = navController, userId = userId)
                }
            }
        }
    }
    composable(
        route = Screen.FollowList.ROUTE,
        arguments = listOf(
            navArgument("userId") { type = NavType.LongType },
            navArgument("tab") {
                type = NavType.StringType
                defaultValue = Screen.FollowList.TAB_FOLLOWING
            },
        ),
        enterTransition = {
            if (SwipeBackNavState.suppressForwardEnter) {
                EnterTransition.None
            } else {
                slideInHorizontally(initialOffsetX = { it })
            }
        },
        popEnterTransition = {
            if (SwipeBackNavState.suppressPopAnim) EnterTransition.None
            else slideInHorizontally(
                animationSpec = tween(220),
                initialOffsetX = { -it / 4 })
        },
        popExitTransition = {
            if (SwipeBackNavState.suppressPopAnim) ExitTransition.None
            else slideOutHorizontally(
                animationSpec = tween(220),
                targetOffsetX = { it })
        },
    ) {
        FollowListScreen(navController)
    }
}

internal fun NavGraphBuilder.noteDetailDestination(navController: NavHostController) {
    composable(
        route = Screen.Detail.ROUTE,
        arguments = listOf(navArgument("noteId") { type = NavType.StringType }),
    ) { entry ->
        ScrimBox(entry.id) {
            DetailScreen(
                navController = navController,
                noteId = entry.arguments?.getString("noteId") ?: "",
            )
        }
    }
}
