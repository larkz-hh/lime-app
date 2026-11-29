package xyz.larkzhh.lime.navigation.graph

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.OnBackPressedDispatcher
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.swipe
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import xyz.larkzhh.lime.ui.profile.AuthorSwipeScaffold
import xyz.larkzhh.lime.navigation.route.Screen
import xyz.larkzhh.lime.navigation.route.openAuthorFromSwipe
import xyz.larkzhh.lime.navigation.route.markAuthorFrameDrawn
import kotlinx.coroutines.CompletableDeferred
import xyz.larkzhh.swipeback.SwipeBackScaffold

class AuthorSwipeTest {
    @get:Rule val compose = createComposeRule()
    private val opened = mutableListOf<Long>()
    private var backs = 0

    private fun showPages(awaitDestination: suspend () -> Unit = {}) {
        compose.setContent {
            BackHandler { backs++ }
            Box(Modifier.fillMaxSize().testTag("viewport")) {
                AuthorSwipeScaffold(
                    authorId = 42L,
                    backEnabled = true,
                    revealEntryId = { null },
                    onOpenAuthor = { opened.add(it); awaitDestination() },
                    authorPage = { Box(Modifier.fillMaxSize().testTag("author")) },
                    excludeRegion = { pos, size -> pos.y > size.height * 0.8f },
                ) { Box(Modifier.fillMaxSize().testTag("note")) }
            }
        }
    }

    @Test fun shortDragMovesBothPagesThenReturnsToNote() {
        showPages()
        val viewport = compose.onNodeWithTag("viewport")
        val width = viewport.fetchSemanticsNode().size.width
        viewport.performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.18f, 0f), delayMillis = 200)
        }
        assertEquals(-width * 0.18f * 0.35f, compose.onNodeWithTag("note").fetchSemanticsNode().positionInRoot.x, 2f)
        assertEquals(width * 0.82f, compose.onNodeWithTag("author").fetchSemanticsNode().positionInRoot.x, 2f)
        viewport.performTouchInput { advanceEventTime(250); up() }
        compose.onNodeWithTag("author").assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<Long>(), opened) }
    }

    @Test fun forwardDragOpensTheAuthorOnce() {
        val firstFrame = CompletableDeferred<Unit>()
        showPages { firstFrame.await() }
        compose.onNodeWithTag("viewport").performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.4f, 0f), delayMillis = 200)
            up()
        }
        compose.runOnIdle { assertEquals(listOf(42L), opened) }
        compose.onNodeWithTag("author").assertIsDisplayed()
        assertEquals(0f, compose.onNodeWithTag("author").fetchSemanticsNode().positionInRoot.x, 1f)
        compose.runOnIdle { firstFrame.complete(Unit) }
        compose.onNodeWithTag("author").assertDoesNotExist()
        assertEquals(0f, compose.onNodeWithTag("note").fetchSemanticsNode().positionInRoot.x, 1f)
    }

    @Test fun fastProfileBackRevealsOriginalNote() = returnFromProfile(duration = 64)

    @Test fun slowProfileBackRevealsOriginalNote() = returnFromProfile(duration = 640)

    private fun returnFromProfile(duration: Long) {
        lateinit var nav: NavHostController
        lateinit var back: OnBackPressedDispatcher
        compose.setContent {
            nav = rememberNavController()
            back = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            NavHost(nav, startDestination = "home") {
                composable("home") {
                    Box(Modifier.fillMaxSize().testTag("home").clickable { nav.navigate("note") })
                }
                composable("note") {
                    AuthorSwipeScaffold(
                        authorId = 42L, backEnabled = true,
                        revealEntryId = { nav.previousBackStackEntry?.id },
                        onOpenAuthor = nav::openAuthorFromSwipe,
                        authorPage = { Box(Modifier.fillMaxSize().testTag("preview")) },
                    ) { Box(Modifier.fillMaxSize().testTag("note")) }
                }
                composable(
                    Screen.UserProfile.ROUTE,
                    arguments = listOf(navArgument("userId") { type = NavType.LongType }),
                    enterTransition = { EnterTransition.None },
                ) { entry ->
                    SwipeBackScaffold(backEnabled = true, tabContentRegion = { false }) {
                        Box(Modifier.fillMaxSize().testTag("profile").drawWithContent {
                            drawContent()
                            entry.markAuthorFrameDrawn()
                        })
                    }
                }
            }
        }
        compose.onNodeWithTag("home").performClick()
        compose.waitForIdle()
        val noteEntry = compose.runOnIdle { nav.currentBackStackEntry }
        compose.onNodeWithTag("note").performTouchInput {
            swipe(Offset(width * 0.85f, centerY), Offset(width * 0.15f, centerY), durationMillis = 240)
        }
        compose.onNodeWithTag("profile").assertIsDisplayed().performTouchInput {
            // 快速短滑靠速度触发返回，慢滑靠距离触发返回。
            val endX = if (duration == 64L) 0.35f else 0.9f
            swipe(Offset(width * 0.1f, centerY), Offset(width * endX, centerY), durationMillis = duration)
        }
        compose.onNodeWithTag("note").assertIsDisplayed()
        compose.onNodeWithTag("preview").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(noteEntry, nav.currentBackStackEntry)
            back.onBackPressed()
        }
        compose.onNodeWithTag("home").assertIsDisplayed()
    }

    @Test fun excludedDragAndBackSwipeDoNotOpenAuthor() {
        showPages()
        compose.onNodeWithTag("viewport").performTouchInput {
            down(Offset(width * 0.8f, height * 0.9f))
            moveBy(Offset(-width * 0.5f, 0f))
            up()
            down(Offset(width * 0.1f, height * 0.5f))
            moveBy(Offset(width * 0.7f, 0f))
            up()
        }
        compose.runOnIdle {
            assertEquals(emptyList<Long>(), opened)
            assertEquals(1, backs)
        }
    }
}
