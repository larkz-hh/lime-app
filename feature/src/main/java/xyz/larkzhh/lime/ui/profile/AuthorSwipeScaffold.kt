package xyz.larkzhh.lime.ui.profile

import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import xyz.larkzhh.swipeback.SwipeBackDefaults
import xyz.larkzhh.swipeback.SwipeBackScaffold
import kotlin.math.abs

@Composable
fun AuthorSwipeScaffold(
    authorId: Long?,
    backEnabled: Boolean,
    revealEntryId: () -> String?,
    onOpenAuthor: suspend (Long) -> Unit,
    authorPage: @Composable (Long) -> Unit,
    excludeRegion: ((Offset, IntSize) -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    var width by remember { mutableIntStateOf(0) }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) -1f else 1f
    val state = remember(authorId, width, direction) {
        AnchoredDraggableState(false, DraggableAnchors {
            false at 0f
            if (width > 0) true at width.toFloat()
        })
    }
    val showAuthor by remember(state) { derivedStateOf { state.requireOffset() > 0f } }
    var settleTo by remember(state) { mutableStateOf<Boolean?>(null) }
    val openAuthor by rememberUpdatedState(onOpenAuthor)
    val excluded by rememberUpdatedState(excludeRegion)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(state, settleTo) {
        val open = settleTo ?: return@LaunchedEffect
        state.animateTo(open, tween(SwipeBackDefaults.ForwardAnimationMillis))
        if (open && authorId != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            openAuthor(authorId)
            // 作者页已绘制首帧，或用户已返回
            state.snapTo(false)
            settleTo = null
        } else if (open) {
            settleTo = false
        } else {
            settleTo = null
        }
    }

    SwipeBackScaffold(backEnabled = backEnabled && settleTo == null, revealEntryId = revealEntryId, excludeRegion = excludeRegion) {
        Box(
            Modifier.fillMaxSize().clipToBounds().onSizeChanged { width = it.width }
                .pointerInput(state) {
                    if (authorId == null || width == 0) return@pointerInput
                    val flingSpeed = SwipeBackDefaults.FlingVelocity.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (settleTo != null || excluded?.invoke(down.position, size) == true) return@awaitEachGesture
                        val velocity = VelocityTracker()
                        velocity.addPosition(down.uptimeMillis, down.position)
                        var dragging = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.singleOrNull()
                            if (change == null || change.id != down.id || change.isConsumed) {
                                if (dragging) settleTo = false
                                break
                            }
                            velocity.addPosition(change.uptimeMillis, change.position)
                            if (!change.pressed) {
                                if (dragging) {
                                    change.consume()
                                    val speed = direction * velocity.calculateVelocity().x
                                    settleTo = when {
                                        speed >= flingSpeed -> true
                                        speed <= -flingSpeed -> false
                                        else -> state.requireOffset() >= size.width * SwipeBackDefaults.ForwardThreshold
                                    }
                                }
                                break
                            }
                            val delta = change.positionChange()
                            val travel = change.position - down.position
                            if (!dragging) {
                                if (abs(travel.y) > viewConfiguration.touchSlop && abs(travel.y) >= abs(travel.x)) break
                                if (abs(travel.x) <= viewConfiguration.touchSlop) continue
                                if (travel.x * direction <= 0f) break
                                dragging = true
                                state.dispatchRawDelta(travel.x * direction)
                            } else {
                                state.dispatchRawDelta(delta.x * direction)
                            }
                            change.consume()
                        }
                    }
                },
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = direction * state.requireOffset() * 0.35f }) {
                content()
            }
            if (authorId != null && showAuthor) {
                Box(Modifier.fillMaxSize().graphicsLayer { translationX = -direction * (width - state.requireOffset()) }) {
                    authorPage(authorId)
                    // 切换期间由预览拦截触摸，新手势交给正式作者页处理
                    Box(Modifier.matchParentSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        }
                    })
                }
            }
        }
    }
}
