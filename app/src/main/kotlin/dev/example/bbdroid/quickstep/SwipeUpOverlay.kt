package dev.example.bbdroid.quickstep

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Lightweight, non-touchable BB10-style bottom swipe-up feedback overlay shown only while dragging
 * up from the bottom edge inside another app. Requires `INTERNAL_SYSTEM_WINDOW` (Tier 2 priv-app);
 * cleanly no-ops when unprivileged or idle.
 */
class SwipeUpOverlay(private val context: Context) {

    private val wm: WindowManager? = context.getSystemService(WindowManager::class.java)
    private var view: HandleView? = null
    private var attached = false

    private val hasPermission: Boolean
        get() = context.checkSelfPermission(PERM_INTERNAL_SYSTEM_WINDOW) == PackageManager.PERMISSION_GRANTED

    fun update(progress: Float) {
        if (progress <= 0.01f) {
            dismiss()
            return
        }
        if (!hasPermission) return
        val windowManager = wm ?: return
        if (!attached) {
            val v = HandleView(context)
            val heightPx = (HEIGHT_DP * context.resources.displayMetrics.density).toInt()
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                heightPx,
                TYPE_NAVIGATION_BAR_PANEL,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.BOTTOM
                title = "BBDroidSwipeOverlay"
            }
            val added = runCatching {
                windowManager.addView(v, params)
                true
            }.getOrDefault(false)
            if (!added) return
            view = v
            attached = true
        }
        view?.apply {
            visibility = View.VISIBLE
            setProgress(progress.coerceIn(0f, 1.5f))
        }
    }

    fun dismiss() {
        val v = view ?: return
        v.setProgress(0f)
        v.visibility = View.GONE
        if (attached) {
            runCatching { wm?.removeViewImmediate(v) }
            attached = false
        }
        view = null
    }

    private class HandleView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val barRect = RectF()
        private var progress = 0f
        private var lastGlowHeight = -1

        fun setProgress(value: Float) {
            if (progress == value) return
            progress = value
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val p = progress.coerceIn(0f, 1f)
            if (p <= 0f) return

            val w = width.toFloat()
            val h = height.toFloat()

            // Soft bottom glow that fades in as the thumb drags up.
            val glowHeight = h.toInt()
            if (glowHeight != lastGlowHeight && glowHeight > 0) {
                lastGlowHeight = glowHeight
                glowPaint.shader = LinearGradient(
                    0f, h, 0f, 0f,
                    intArrayOf(COLOR_ACCENT, Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            glowPaint.alpha = (p * 95f).toInt().coerceIn(0, 95)
            canvas.drawRect(0f, 0f, w, h, glowPaint)

            // Sleek rising pill: 108dp -> 156dp wide, white -> cyan at >= 0.75.
            val barWidth = (108f + (156f - 108f) * p) * density
            val barHeight = 4.5f * density
            val rise = (6f + 50f * p) * density
            val left = (w - barWidth) / 2f
            val bottom = h - rise
            barRect.set(left, bottom - barHeight, left + barWidth, bottom)

            val armed = progress >= 0.75f
            barPaint.color = if (armed) COLOR_ACCENT else Color.WHITE
            barPaint.alpha = ((0.55f + 0.45f * p) * 255f).toInt().coerceIn(0, 255)
            val radius = barHeight / 2f
            canvas.drawRoundRect(barRect, radius, radius, barPaint)
        }
    }

    companion object {
        private const val PERM_INTERNAL_SYSTEM_WINDOW = "android.permission.INTERNAL_SYSTEM_WINDOW"
        private const val TYPE_NAVIGATION_BAR_PANEL = 2024
        private const val HEIGHT_DP = 96f
        private const val COLOR_ACCENT = 0xFF00A8DF.toInt()
    }
}
