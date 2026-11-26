package xyz.larkzhh.lime.navigation.graph

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import xyz.larkzhh.lime.navigation.route.Screen
import xyz.larkzhh.lime.ui.group.CreateGroupScreen
import xyz.larkzhh.lime.ui.group.GroupListScreen
import xyz.larkzhh.lime.ui.group.GroupManageScreen
import xyz.larkzhh.lime.ui.im.ChatScreen

internal fun NavGraphBuilder.chatDestinations(navController: NavHostController) {
    composable(
        route = Screen.CreateGroup.route,
        enterTransition = {
            slideInHorizontally(animationSpec = tween(280), initialOffsetX = { it })
        },
        exitTransition = {
            slideOutHorizontally(animationSpec = tween(280), targetOffsetX = { it })
        },
        popEnterTransition = {
            slideInHorizontally(animationSpec = tween(280), initialOffsetX = { -it })
        },
        popExitTransition = {
            slideOutHorizontally(animationSpec = tween(280), targetOffsetX = { it })
        },
    ) {
        CreateGroupScreen(navController)
    }
    composable(
        route = Screen.GroupList.route,
        enterTransition = {
            slideInHorizontally(animationSpec = tween(280), initialOffsetX = { it })
        },
        exitTransition = {
            slideOutHorizontally(animationSpec = tween(280), targetOffsetX = { it })
        },
        popEnterTransition = {
            slideInHorizontally(animationSpec = tween(280), initialOffsetX = { -it })
        },
        popExitTransition = {
            slideOutHorizontally(animationSpec = tween(280), targetOffsetX = { it })
        },
    ) {
        GroupListScreen(navController)
    }
    composable(
        route = Screen.GroupManage.ROUTE,
        arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
        enterTransition = {
            slideInHorizontally(animationSpec = tween(280), initialOffsetX = { it })
        },
        exitTransition = {
            slideOutHorizontally(animationSpec = tween(280), targetOffsetX = { it })
        },
        popEnterTransition = {
            slideInHorizontally(animationSpec = tween(280), initialOffsetX = { -it })
        },
        popExitTransition = {
            slideOutHorizontally(animationSpec = tween(280), targetOffsetX = { it })
        },
    ) { backStackEntry ->
        val groupId = backStackEntry.arguments?.getString("groupId") ?: return@composable
        GroupManageScreen(groupId = groupId, navController = navController)
    }
    composable(
        route = Screen.ImChat.ROUTE,
        arguments = listOf(navArgument("conversationId") { type = NavType.StringType }),
        enterTransition = {
            slideInHorizontally(animationSpec = tween(280), initialOffsetX = { it })
        },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = {
            slideOutHorizontally(animationSpec = tween(280), targetOffsetX = { it })
        },
    ) { backStackEntry ->
        val conversationId =
            backStackEntry.arguments?.getString("conversationId") ?: return@composable
        ChatScreen(
            conversationId = conversationId,
            onBack = { navController.popBackStack() },
            navController = navController,
        )
    }
}
