package dev.example.bbdroid.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlin.math.abs

/**
 * Drag towards the right only. A drag to the left is never claimed, so the pager underneath still gets it
 * (detectHorizontalDragGestures takes both directions, which blocks paging). [onDrag] gets the change in x.
 */
suspend fun PointerInputScope.detectRightDrag(onDrag: (Float) -> Unit, onEnd: () -> Unit, onCancel: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var over = 0f
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
            if (overSlop > 0f) { change.consume(); over = overSlop }
        } ?: return@awaitEachGesture
        onDrag(over)
        val completed = horizontalDrag(start.id) { change ->
            onDrag(change.positionChange().x)
            change.consume()
        }
        if (completed) onEnd() else onCancel()
    }
}

/**
 * Pull down from the top edge of this element (within [zonePx]) to drive a panel.
 * Watches in the Initial pass and only consumes once a clear downward drag starts,
 * so taps, horizontal paging and widget touches underneath keep working.
 * [onDrag] gets the total downward distance in px; [onEnd] fires on release.
 */
fun Modifier.topEdgePull(
    enabled: Boolean,
    zonePx: Float,
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: () -> Unit,
): Modifier = pointerInput(enabled, zonePx) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.position.y > zonePx) return@awaitEachGesture
        val slop = viewConfiguration.touchSlop
        var dragging = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val dx = change.position.x - down.position.x
            val dy = change.position.y - down.position.y
            if (!dragging) {
                if (abs(dx) > slop && abs(dx) > dy) return@awaitEachGesture // horizontal: leave to the pager
                if (dy > slop) { dragging = true; onStart() }
            }
            if (dragging) {
                change.consume()
                onDrag(dy.coerceAtLeast(0f))
            }
        }
        if (dragging) onEnd()
    }
}
