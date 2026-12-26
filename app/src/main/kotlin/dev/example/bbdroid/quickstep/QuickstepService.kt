package dev.example.bbdroid.quickstep

import android.app.ActivityOptions
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.input.InputManagerGlobal
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import android.view.BatchedInputEventReceiver
import android.view.Choreographer
import android.view.Display
import android.view.InputEvent
import android.view.InputMonitor
import android.view.MotionEvent
import android.view.WindowManager
import dev.example.bbdroid.R
import dev.example.bbdroid.data.RecentsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Lightweight Tier 2 (`priv-app` + `config_recentsComponentName`) Quickstep service.
 * Connects to SystemUI's `OverviewProxyService` so Android 15 gesture navigation routes bottom-edge
 * swipe-up (to BBDroid Active Frames) and bottom-edge swipe left/right (quick-switch recent apps)
 * natively when BBDroid replaces NexusLauncher as the recents component.
 */
class QuickstepService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val detector = BottomGestureDetector()
    private val binder = OverviewProxyBinder()

    private lateinit var recents: RecentsRepository
    private lateinit var swipeOverlay: SwipeUpOverlay
    private lateinit var edgePeekOverlay: EdgePeekOverlay
    private var inputMonitor: InputMonitor? = null
    private var inputReceiver: BatchedInputEventReceiver? = null
    private var switchIndex = 0
    @Volatile private var sysUiStateFlags = 0L

    override fun onCreate() {
        super.onCreate()
        recents = RecentsRepository(applicationContext)
        swipeOverlay = SwipeUpOverlay(this)
        edgePeekOverlay = EdgePeekOverlay(this, serviceScope)
        Log.i(TAG, "QuickstepService created")
        startGestureMonitor()
    }

    override fun onBind(intent: Intent?): IBinder {
        Log.i(TAG, "QuickstepService bound")
        return binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "QuickstepService unbound")
        stopGestureMonitor()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stopGestureMonitor()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startGestureMonitor() {
        if (checkSelfPermission(PERM_MONITOR_INPUT) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "MONITOR_INPUT not granted; gesture monitor disabled")
            return
        }
        stopGestureMonitor()
        runCatching {
            val monitor = InputManagerGlobal.getInstance()
                .monitorGestureInput(MONITOR_NAME, Display.DEFAULT_DISPLAY)
            inputMonitor = monitor
            inputReceiver = object : BatchedInputEventReceiver(
                monitor.inputChannel,
                Looper.getMainLooper(),
                Choreographer.getInstance(),
            ) {
                override fun onInputEvent(event: InputEvent) {
                    try {
                        handleInputEvent(event, monitor)
                    } finally {
                        finishInputEvent(event, false)
                    }
                }
            }
            Log.i(TAG, "Quickstep gesture monitor started")
        }.onFailure {
            Log.w(TAG, "Failed to start gesture monitor: ${it.message}", it)
            stopGestureMonitor()
        }
    }

    private fun stopGestureMonitor() {
        runCatching { inputReceiver?.dispose() }
        inputReceiver = null
        runCatching { inputMonitor?.dispose() }
        inputMonitor = null
        detector.reset()
        if (::swipeOverlay.isInitialized) swipeOverlay.dismiss()
        if (::edgePeekOverlay.isInitialized) edgePeekOverlay.dismiss()
    }

    private fun isSystemPeekEnabled(): Boolean =
        getSharedPreferences("home", MODE_PRIVATE).getBoolean(KEY_SYSTEM_PEEK, true)

    private fun handleInputEvent(event: InputEvent, monitor: InputMonitor) {
        val motion = event as? MotionEvent ?: return
        val screenHeight = getSystemService(WindowManager::class.java)
            ?.currentWindowMetrics
            ?.bounds
            ?.height()
            ?: resources.displayMetrics.heightPixels
        val action = detector.onMotionEvent(
            actionMasked = motion.actionMasked,
            x = motion.rawX,
            y = motion.rawY,
            screenHeight = screenHeight,
            density = resources.displayMetrics.density,
            blocked = isBlockedBySysUi(sysUiStateFlags),
            homeResumed = homeResumed,
            systemPeekEnabled = isSystemPeekEnabled(),
        )
        if (!homeResumed && action == GestureAction.NONE) {
            swipeOverlay.update(detector.dragUpProgress)
            edgePeekOverlay.update(detector.peekProgress)
        } else if (action != GestureAction.PEEK_HUB) {
            swipeOverlay.dismiss()
            edgePeekOverlay.dismiss()
        }
        if (action != GestureAction.NONE) {
            Log.i(TAG, "Quickstep gesture: $action (homeResumed=$homeResumed)")
        }
        when (action) {
            GestureAction.NONE -> Unit
            GestureAction.GO_HOME -> {
                runCatching { monitor.pilferPointers() }
                tickHaptic()
                switchIndex = 0
                goHome(fromSwipeUp = true)
            }
            GestureAction.PEEK_HUB -> {
                runCatching { monitor.pilferPointers() }
                tickHaptic()
                swipeOverlay.dismiss()
                edgePeekOverlay.flashAndDismiss()
                openHub()
            }
            GestureAction.SWITCH_PREV -> {
                runCatching { monitor.pilferPointers() }
                tickHaptic()
                switchTask(delta = 1)
            }
            GestureAction.SWITCH_NEXT -> {
                runCatching { monitor.pilferPointers() }
                tickHaptic()
                switchTask(delta = -1)
            }
        }
    }

    private fun tickHaptic() {
        runCatching {
            val vibrator = getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            }
        }
    }

    private fun goHome(fromSwipeUp: Boolean = false) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setPackage(packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            .putExtra(EXTRA_FROM_SWIPE_UP, fromSwipeUp)
        val options = if (!homeResumed) {
            runCatching {
                ActivityOptions.makeCustomAnimation(this, R.anim.bb_home_enter, R.anim.bb_app_minimize_exit).toBundle()
            }.getOrNull()
        } else {
            null
        }
        runCatching {
            startActivity(intent, options)
        }.onFailure {
            Log.w(TAG, "Failed to launch HomeActivity from QuickstepService: ${it.message}")
        }
    }

    private fun openHub() {
        val intent = Intent(this, dev.example.bbdroid.ui.HomeActivity::class.java)
            .setAction("${packageName}.SHOW_HUB")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { startActivity(intent) }
            .onFailure { Log.w(TAG, "Failed to open Hub from Peek: ${it.message}") }
    }

    private fun switchTask(delta: Int) {
        serviceScope.launch {
            val frames = recents.load()
            if (frames.isEmpty()) return@launch
            val targetIdx = if (frames.size == 1) {
                0
            } else {
                val base = if (switchIndex == 0 && delta > 0) 0 else switchIndex
                Math.floorMod(base + delta, frames.size)
            }
            switchIndex = targetIdx
            recents.openTask(frames[targetIdx])
        }
    }

    private inner class OverviewProxyBinder : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == IBinder.INTERFACE_TRANSACTION) {
                return super.onTransact(code, data, reply, flags)
            }
            data.enforceInterface(DESCRIPTOR)
            when (code) {
                TRANSACTION_ON_OVERVIEW_TOGGLE,
                TRANSACTION_ON_OVERVIEW_SHOWN,
                -> mainHandler.post { goHome() }

                TRANSACTION_ON_INITIALIZE -> mainHandler.post { startGestureMonitor() }

                TRANSACTION_ON_SYSTEM_UI_STATE_CHANGED -> {
                    sysUiStateFlags = data.readLong()
                }
            }
            // All IOverviewProxy methods are oneway void.
            return true
        }
    }

    companion object {
        private const val TAG = "BBDroid"
        private const val MONITOR_NAME = "bbdroid-swipe-up"
        private const val PERM_MONITOR_INPUT = "android.permission.MONITOR_INPUT"
        private const val DESCRIPTOR = "com.android.systemui.shared.recents.IOverviewProxy"

        // Verified Android 15 IOverviewProxy$Stub transaction codes.
        private const val TRANSACTION_ON_OVERVIEW_TOGGLE = 7
        private const val TRANSACTION_ON_OVERVIEW_SHOWN = 8
        private const val TRANSACTION_ON_INITIALIZE = 13
        private const val TRANSACTION_ON_SYSTEM_UI_STATE_CHANGED = 17

        const val EXTRA_FROM_SWIPE_UP = "from_swipe_up"
        const val KEY_SYSTEM_PEEK = "system_peek"

        @Volatile
        var homeResumed: Boolean = false
    }
}
