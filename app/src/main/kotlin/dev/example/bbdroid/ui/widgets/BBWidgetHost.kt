package dev.example.bbdroid.ui.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs

/** Widget host that creates [LongPressWidgetHostView]s so a long-press on a widget enters edit mode. */
class BBWidgetHost(context: Context, hostId: Int) : AppWidgetHost(context, hostId) {
    override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
        LongPressWidgetHostView(context)
}

/**
 * Widgets consume their own touches, so Compose never sees a long-press on them.
 * This view watches touches before the widget does (same approach as AOSP Launcher3) and, after the
 * long-press timeout without movement, fires [onLongPress] and swallows the rest of the gesture.
 */
class LongPressWidgetHostView(context: Context) : AppWidgetHostView(context) {
    var onLongPress: (() -> Unit)? = null

    private val timeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var fired = false
    private var tracking = false

    init { live[this] = Unit }
    private val trigger = Runnable {
        fired = true
        cancelChildren()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onLongPress?.invoke()
    }

    /**
     * Track in dispatchTouchEvent, not onInterceptTouchEvent: when no child of the widget handles the
     * touch, CANCEL/UP go straight to onTouchEvent and the long-press timer would otherwise survive
     * (e.g. when Compose takes the gesture over for the quick settings pull).
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracking = true
                removeCallbacks(trigger)
                fired = false; downX = ev.x; downY = ev.y
                postDelayed(trigger, timeout)
            }
            MotionEvent.ACTION_MOVE ->
                if (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop) removeCallbacks(trigger)
            MotionEvent.ACTION_POINTER_DOWN -> removeCallbacks(trigger)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                tracking = false
                removeCallbacks(trigger)
                if (fired) { fired = false; return true } // swallow the end of a long-press gesture
            }
        }
        if (fired) return true
        return super.dispatchTouchEvent(ev)
    }

    /** Tell the widget's own views the gesture is over (like an intercepting parent would). */
    private fun cancelChildren() {
        val now = android.os.SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    /** A parent gesture took over: drop the pending long-press and release the widget's pressed state. */
    fun abortGesture() {
        removeCallbacks(trigger)
        if (tracking && !fired) cancelChildren()
        tracking = false
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(trigger)
        super.onDetachedFromWindow()
    }

    override fun cancelLongPress() {
        super.cancelLongPress()
        removeCallbacks(trigger)
    }

    companion object {
        private val live = java.util.WeakHashMap<LongPressWidgetHostView, Unit>()

        /**
         * Compose's view interop stops sending events to a widget once a parent consumes the gesture,
         * without a CANCEL, so the long-press timer would still fire. Parent gestures call this when they start.
         */
        fun abortAllGestures() = live.keys.toList().forEach { it.abortGesture() }
    }
}
