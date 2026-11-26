package xyz.larkzhh.lime.navigation.graph

import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.createGraph
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.FutureTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import xyz.larkzhh.lime.navigation.route.Screen

@RunWith(AndroidJUnit4::class)
class VideoNavigationTest {
    @Test
    fun followListsReturnToTheAuthorProfile() = runOnMainThread {
        val navController = createVideoNavController()
        navController.navigate(Screen.UserProfile.createRoute(1L))
        val profile = navController.currentBackStackEntry

        for (tab in listOf(Screen.FollowList.TAB_FOLLOWING, Screen.FollowList.TAB_FOLLOWERS)) {
            navController.navigate(Screen.FollowList.createRoute(1L, tab))

            val list = checkNotNull(navController.currentBackStackEntry)
            assertEquals(Screen.FollowList.ROUTE, list.destination.route)
            assertEquals(1L, list.arguments?.getLong("userId"))
            assertEquals(tab, list.arguments?.getString("tab"))
            assertTrue(navController.popBackStack())
            assertSame(profile, navController.currentBackStackEntry)
        }

        assertTrue(navController.popBackStack())
        assertEquals(Screen.VideoFeed.ROUTE, navController.currentDestination?.route)
    }

    @Test
    fun privateChatReturnsToTheAuthorProfile() = runOnMainThread {
        val navController = createVideoNavController()
        navController.navigate(Screen.UserProfile.createRoute(1L))
        val profile = navController.currentBackStackEntry

        val conversationId = "c2c_user/1"
        navController.navigate(Screen.ImChat.createRoute(conversationId))

        val chat = checkNotNull(navController.currentBackStackEntry)
        assertEquals(Screen.ImChat.ROUTE, chat.destination.route)
        assertEquals(conversationId, chat.arguments?.getString("conversationId"))
        assertTrue(navController.popBackStack())
        assertSame(profile, navController.currentBackStackEntry)
    }

    private fun runOnMainThread(test: () -> Unit) {
        val task = FutureTask { test() }
        InstrumentationRegistry.getInstrumentation().runOnMainSync(task)
        task.get()
    }

    private fun createVideoNavController(): NavHostController {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val navController = NavHostController(context)
        navController.navigatorProvider.addNavigator(ComposeNavigator())
        navController.graph = navController.createGraph(
            startDestination = Screen.VideoFeed.createRoute(123L, Screen.VideoFeed.SOURCE_RECOMMENDATION),
        ) {
            videoDestinations(navController, onExit = {}, videoFeed = {})
        }
        return navController
    }
}
