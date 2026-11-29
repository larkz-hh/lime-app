package xyz.larkzhh.lime.navigation.route

import androidx.navigation.NavHostController
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import xyz.larkzhh.swipeback.SwipeBackNavState

private const val AUTHOR_FRAME_DRAWN = "author_swipe_frame_drawn"

/** 保留笔记上的预览，直到新栈条目画出首帧，或用户提前离开该条目 */
suspend fun NavHostController.openAuthorFromSwipe(userId: Long) {
    SwipeBackNavState.suppressForwardEnter = true
    navigate(Screen.UserProfile.createRoute(userId)) { launchSingleTop = true }
    val author = currentBackStackEntry ?: return
    val drawn = author.savedStateHandle.getStateFlow(AUTHOR_FRAME_DRAWN, false)
    combine(drawn, currentBackStackEntryFlow) { ready, current -> ready || current !== author }.first { it }
}

fun NavBackStackEntry.markAuthorFrameDrawn() {
    if (savedStateHandle.get<Boolean>(AUTHOR_FRAME_DRAWN) == false) {
        savedStateHandle[AUTHOR_FRAME_DRAWN] = true
    }
}

/**
 * 导航到指定用户主页。
 * 当该用户主页已经在返回栈中，就返回过去
 * @param userId 用户id
 * @param selfUserId 当前登录用户 id
 * @param suppressEnterAnimation 是否抑制进场动画
 */
fun NavHostController.navigateToUserProfile(
    userId: Long,
    selfUserId: Long? = null,
    suppressEnterAnimation: Boolean = false,
) {
    SwipeBackNavState.suppressForwardEnter = suppressEnterAnimation

    // 目标是登录用户，优先回到栈里的我的页面
    if (selfUserId != null && userId == selfUserId) {
        if (currentBackStackEntry?.destination?.route == Screen.Profile.route) return
        SwipeBackNavState.suppressPopAnim = true
        if (popBackStack(Screen.Profile.route, inclusive = false)) return
        SwipeBackNavState.suppressPopAnim = false
    }

    val targetRoute = Screen.UserProfile.createRoute(userId)
    // 该用户主页已在栈中，弹回到已有实例
    SwipeBackNavState.suppressPopAnim = true
    if (popBackStack(targetRoute, inclusive = false)) return
    SwipeBackNavState.suppressPopAnim = false

    navigate(targetRoute) { launchSingleTop = true }
}
