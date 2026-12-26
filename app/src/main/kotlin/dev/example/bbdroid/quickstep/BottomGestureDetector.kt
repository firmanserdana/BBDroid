package dev.example.bbdroid.quickstep

import android.view.MotionEvent
import kotlin.math.abs

enum class GestureAction {
    NONE,
    GO_HOME,
    PEEK_HUB,
    SWITCH_PREV,
    SWITCH_NEXT,
}

// Verified Android 15 QuickStepContract sysui state flags.
private const val SYSUI_STATE_SCREEN_PINNING = 1L
private const val SYSUI_STATE_NOTIFICATION_PANEL_EXPANDED = 4L
private const val SYSUI_STATE_BOUNCER_SHOWING = 8L
private const val SYSUI_STATE_STATUS_BAR_KEYGUARD_SHOWING = 64L
private const val SYSUI_STATE_HOME_DISABLED = 256L
private const val SYSUI_STATE_QUICK_SETTINGS_EXPANDED = 2048L
private const val SYSUI_STATE_DIALOG_SHOWING = 32768L
private const val SYSUI_STATE_DEVICE_DOZING = 2097152L

private const val BLOCKED_SYSUI_MASK =
    SYSUI_STATE_SCREEN_PINNING or
        SYSUI_STATE_NOTIFICATION_PANEL_EXPANDED or
        SYSUI_STATE_BOUNCER_SHOWING or
        SYSUI_STATE_STATUS_BAR_KEYGUARD_SHOWING or
        SYSUI_STATE_HOME_DISABLED or
        SYSUI_STATE_QUICK_SETTINGS_EXPANDED or
        SYSUI_STATE_DIALOG_SHOWING or
        SYSUI_STATE_DEVICE_DOZING

fun isBlockedBySysUi(flags: Long): Boolean = (flags and BLOCKED_SYSUI_MASK) != 0L

/**
 * Pure gesture detector for Android 15 gesture navigation (`QuickstepService`).
 * Tracks touches starting strictly inside the bottom edge zone without ever triggering on ACTION_DOWN.
 * Supports:
 *  - Swipe up -> GO_HOME
 *  - Swipe up (>= 28 dp) then right (>= 36 dp) outside Home -> PEEK_HUB (BB10 system-wide Peek)
 *  - Horizontal bottom-edge swipe outside Home -> SWITCH_PREV / SWITCH_NEXT
 */
class BottomGestureDetector {
    /** True while following a touch that started in the bottom edge zone. */
    var tracking = false
        private set
    private var decided = false
    private var downX = 0f
    private var downY = 0f
    private var sawUpwardForPeek = false

    /** Normalized upward drag progress (0f..1.5f) while tracking outside Home, for live overlay feedback. */
    var dragUpProgress: Float = 0f
        private set

    /** Normalized rightward Peek progress (0f..1f) after dragging up outside Home. */
    var peekProgress: Float = 0f
        private set

    fun onMotionEvent(
        actionMasked: Int,
        x: Float,
        y: Float,
        screenHeight: Int,
        density: Float,
        blocked: Boolean,
        homeResumed: Boolean,
        systemPeekEnabled: Boolean = true,
    ): GestureAction {
        val edgeHeightPx = (if (homeResumed) HOME_EDGE_HEIGHT_DP else EDGE_HEIGHT_DP) * density
        val swipeUpThresholdPx = SWIPE_UP_THRESHOLD_DP * density
        val peekUpThresholdPx = PEEK_UP_THRESHOLD_DP * density
        val peekRightThresholdPx = PEEK_RIGHT_THRESHOLD_DP * density
        val horizontalThresholdPx = HORIZONTAL_THRESHOLD_DP * density

        return when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                decided = false
                sawUpwardForPeek = false
                dragUpProgress = 0f
                peekProgress = 0f
                if (!blocked && screenHeight > 0 && y >= screenHeight - edgeHeightPx) {
                    tracking = true
                    downX = x
                    downY = y
                } else {
                    tracking = false
                }
                GestureAction.NONE
            }

            MotionEvent.ACTION_MOVE -> {
                if (!tracking) return GestureAction.NONE
                if (decided) {
                    // Home is opening: keep the rising bar from being drawn again until the finger lifts.
                    dragUpProgress = 0f
                    return GestureAction.NONE
                }
                val dx = x - downX
                val dy = y - downY
                if (!homeResumed) {
                    if (systemPeekEnabled && dy <= -peekUpThresholdPx) {
                        sawUpwardForPeek = true
                    }
                    if (sawUpwardForPeek && dx > 0f && dx > abs(dy) * PEEK_RIGHT_SLOPE) {
                        peekProgress = (dx / peekRightThresholdPx).coerceIn(0f, 1f)
                        dragUpProgress = 0f
                        if (dx >= peekRightThresholdPx) {
                            decided = true
                            return GestureAction.PEEK_HUB
                        }
                        return GestureAction.NONE
                    } else {
                        peekProgress = 0f
                    }
                    dragUpProgress = if (dy < 0f && abs(dy) > abs(dx) * 0.7f) {
                        ((-dy) / swipeUpThresholdPx).coerceIn(0f, 1.5f)
                    } else {
                        0f
                    }
                    when {
                        dy <= -swipeUpThresholdPx && abs(dy) > abs(dx) -> {
                            decided = true
                            GestureAction.GO_HOME
                        }
                        abs(dx) >= horizontalThresholdPx && abs(dx) > abs(dy) * HORIZONTAL_SLOPE -> {
                            decided = true
                            dragUpProgress = 0f
                            if (dx > 0f) GestureAction.SWITCH_PREV else GestureAction.SWITCH_NEXT
                        }
                        else -> GestureAction.NONE
                    }
                } else {
                    dragUpProgress = 0f
                    peekProgress = 0f
                    if (dy <= -swipeUpThresholdPx && abs(dy) > abs(dx) * HOME_VERTICAL_SLOPE) {
                        decided = true
                        GestureAction.GO_HOME
                    } else {
                        GestureAction.NONE
                    }
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_POINTER_DOWN,
            -> {
                reset()
                GestureAction.NONE
            }

            else -> GestureAction.NONE
        }
    }

    fun reset() {
        tracking = false
        decided = false
        sawUpwardForPeek = false
        dragUpProgress = 0f
        peekProgress = 0f
    }

    companion object {
        const val EDGE_HEIGHT_DP = 48f
        const val HOME_EDGE_HEIGHT_DP = 32f
        const val SWIPE_UP_THRESHOLD_DP = 36f
        const val PEEK_UP_THRESHOLD_DP = 28f
        const val PEEK_RIGHT_THRESHOLD_DP = 36f
        const val HORIZONTAL_THRESHOLD_DP = 56f
        private const val HORIZONTAL_SLOPE = 1.4f
        private const val PEEK_RIGHT_SLOPE = 0.6f
        private const val HOME_VERTICAL_SLOPE = 1.8f
    }
}
