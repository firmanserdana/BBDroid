package dev.example.bbdroid.quickstep

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import dev.example.bbdroid.data.hub.HubDatabase
import dev.example.bbdroid.data.hub.HubItem
import dev.example.bbdroid.data.hub.HubSnooze
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Lightweight, non-focusable left-edge Peek sidebar drawn over other apps when the user
 * performs BB10's bottom-up-then-right Peek gesture via [QuickstepService].
 */
class EdgePeekOverlay(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var view: LinearLayout? = null
    private var headerView: TextView? = null
    private val itemViews = mutableListOf<TextView>()
    private val hideRunnable = Runnable { dismiss() }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).toInt()

    fun update(progress: Float) {
        if (progress <= 0.02f) {
            dismiss()
            return
        }
        handler.removeCallbacks(hideRunnable)
        val panel = ensureView() ?: return
        val clamped = progress.coerceIn(0f, 1f)
        panel.alpha = (0.35f + 0.65f * clamped).coerceIn(0f, 1f)
        panel.translationX = -(1f - clamped) * dp(180f)
    }

    fun flashAndDismiss(delayMs: Long = 650L) {
        val panel = ensureView() ?: return
        panel.alpha = 1f
        panel.translationX = 0f
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, delayMs)
    }

    fun dismiss() {
        handler.removeCallbacks(hideRunnable)
        val existing = view ?: return
        view = null
        headerView = null
        itemViews.clear()
        runCatching { wm?.removeViewImmediate(existing) }
    }

    private val hasPermission: Boolean
        get() = context.checkSelfPermission(PERM_INTERNAL_SYSTEM_WINDOW) == PackageManager.PERMISSION_GRANTED

    private fun ensureView(): LinearLayout? {
        if (!hasPermission) return null
        view?.let { return it }
        val w = wm ?: return null
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(42f), dp(14f), dp(24f))
            background = GradientDrawable().apply {
                setColor(0xE0101215.toInt())
                cornerRadii = floatArrayOf(0f, 0f, dp(18f).toFloat(), dp(18f).toFloat(), dp(18f).toFloat(), dp(18f).toFloat(), 0f, 0f)
                setStroke(dp(1f), 0x6600A8DF)
            }
        }
        val header = TextView(context).apply {
            text = context.getString(dev.example.bbdroid.R.string.peek_hub_title)
            setTextColor(0xFF00A8DF.toInt())
            textSize = 18f
            setPadding(0, 0, 0, dp(10f))
        }
        panel.addView(header)
        headerView = header
        itemViews.clear()
        repeat(ITEMS) {
            val tv = TextView(context).apply {
                textSize = 12f
                setTextColor(Color.WHITE)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(6f), 0, dp(6f))
            }
            panel.addView(tv)
            itemViews.add(tv)
        }

        val lp = WindowManager.LayoutParams(
            dp(220f),
            WindowManager.LayoutParams.WRAP_CONTENT,
            TYPE_NAVIGATION_BAR_PANEL,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            title = "BBDroidEdgePeek"
        }
        val added = runCatching {
            w.addView(panel, lp)
            true
        }.getOrDefault(false)
        if (!added) return null
        view = panel
        loadPreview()
        return panel
    }

    private fun loadPreview() {
        scope.launch(Dispatchers.IO) {
            val (items, unreadTotal) = runCatching {
                val dao = HubDatabase.get(context).dao()
                val snoozed = HubSnooze.hiddenKeys(context, dao)
                dao.newestUnread(ITEMS + snoozed.size).filterNot { it.key in snoozed }.take(ITEMS) to
                    dao.unreadKeys().count { it !in snoozed }
            }.getOrDefault(emptyList<HubItem>() to 0)
            handler.post {
                headerView?.text = if (unreadTotal > 0) {
                    context.getString(dev.example.bbdroid.R.string.peek_hub_unread, unreadTotal)
                } else {
                    context.getString(dev.example.bbdroid.R.string.peek_hub_title)
                }
                itemViews.forEachIndexed { idx, tv ->
                    val item = items.getOrNull(idx)
                    if (item != null) {
                        tv.text = context.getString(dev.example.bbdroid.R.string.peek_item_preview, item.title, item.text)
                    } else if (idx == 0 && items.isEmpty()) {
                        tv.text = context.getString(dev.example.bbdroid.R.string.peek_all_caught_up)
                    } else {
                        tv.text = ""
                    }
                }
            }
        }
    }

    companion object {
        private const val ITEMS = 4
        private const val TYPE_NAVIGATION_BAR_PANEL = 2024
        private const val PERM_INTERNAL_SYSTEM_WINDOW = "android.permission.INTERNAL_SYSTEM_WINDOW"
    }
}
