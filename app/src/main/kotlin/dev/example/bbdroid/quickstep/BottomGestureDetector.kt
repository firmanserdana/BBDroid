package dev.example.bbdroid.quickstep

import android.view.MotionEvent
import kotlin.math.abs

enum class GestureAction {
    NONE,
    GO_HOME,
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
 */
class BottomGestureDetector {
    private var tracking = false
    private var decided = false
    private var downX = 0f
    private var downY = 0f

    /** Normalized upward drag progress (0f..1.5f) while tracking outside Home, for live overlay feedback. */
    var dragUpProgress: Float = 0f
        private set

    fun onMotionEvent(
        actionMasked: Int,
        x: Float,
        y: Float,
        screenHeight: Int,
        density: Float,
        blocked: Boolean,
        homeResumed: Boolean,
    ): GestureAction {
        val edgeHeightPx = (if (homeResumed) HOME_EDGE_HEIGHT_DP else EDGE_HEIGHT_DP) * density
        val swipeUpThresholdPx = SWIPE_UP_THRESHOLD_DP * density
        val horizontalThresholdPx = HORIZONTAL_THRESHOLD_DP * density

        return when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                decided = false
                dragUpProgress = 0f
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
                if (!tracking || decided) return GestureAction.NONE
                val dx = x - downX
                val dy = y - downY
                if (!homeResumed) {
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
        dragUpProgress = 0f
    }

    companion object {
        const val EDGE_HEIGHT_DP = 48f
        const val HOME_EDGE_HEIGHT_DP = 32f
        const val SWIPE_UP_THRESHOLD_DP = 36f
        const val HORIZONTAL_THRESHOLD_DP = 56f
        private const val HORIZONTAL_SLOPE = 1.4f
        private const val HOME_VERTICAL_SLOPE = 1.8f
    }
}
