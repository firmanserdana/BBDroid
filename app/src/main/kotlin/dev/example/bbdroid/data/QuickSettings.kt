package dev.example.bbdroid.data

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.net.wifi.WifiManager
import androidx.core.net.toUri
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Snapshot of everything the quick settings panel shows. */
data class QsState(
    val wifiOn: Boolean = false,
    val bluetoothOn: Boolean = false,
    val airplaneOn: Boolean = false,
    val torchAvailable: Boolean = false,
    val torchOn: Boolean = false,
    val autoRotate: Boolean = true,
    val dndOn: Boolean = false,
    val canWriteSettings: Boolean = false,
    val canControlDnd: Boolean = false,
    val autoBrightness: Boolean = false,
    /** 0..1 from Settings.System.SCREEN_BRIGHTNESS (0..255). Vendors may map this non-linearly. */
    val brightness: Float = 0.5f,
    val batteryPercent: Int = -1,
    val charging: Boolean = false,
)

/**
 * Quick settings without system privileges. What a normal app may do on Android 12+:
 * - Flashlight: CameraManager.setTorchMode (no permission).
 * - Brightness, auto-rotate: Settings.System, after the user grants "Modify system settings".
 * - Do Not Disturb: NotificationManager, allowed for apps with notification policy access
 *   (enabled notification listeners such as the Hub are included).
 * - Wi-Fi, Bluetooth, airplane mode, mobile data: apps can no longer toggle these;
 *   the tiles open the system Settings panels instead.
 */
class QuickSettings(private val context: Context) {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val camera = context.getSystemService(CameraManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val torchId: String? = try {
        camera.cameraIdList.firstOrNull {
            camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (e: Exception) {
        Log.w(TAG, "Camera query failed", e); null
    }

    private val _state = MutableStateFlow(QsState(torchAvailable = torchId != null))
    val state: StateFlow<QsState> = _state.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchId) _state.update { it.copy(torchOn = enabled) }
        }
    }

    init {
        if (torchId != null) camera.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        refresh()
    }

    fun close() {
        scope.cancel()
        if (torchId != null) camera.unregisterTorchCallback(torchCallback)
    }

    /** Reads system state off the UI thread so pulling down the panel never blocks frames on Binder IPCs. */
    fun refresh() {
        scope.launch { refreshNow() }
    }

    private fun refreshNow() {
        val resolver = context.contentResolver
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        _state.update {
            it.copy(
                wifiOn = runCatching { context.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrDefault(false),
                bluetoothOn = runCatching {
                    context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
                }.getOrDefault(false),
                airplaneOn = Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1,
                autoRotate = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1,
                dndOn = notifications.currentInterruptionFilter.let {
                    it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
                },
                canWriteSettings = Settings.System.canWrite(context),
                canControlDnd = notifications.isNotificationPolicyAccessGranted,
                autoBrightness = Settings.System.getInt(
                    resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0,
                ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                brightness = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f,
                batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else -1,
                charging = plugged,
            )
        }
    }

    fun setTorch(on: Boolean) {
        val id = torchId ?: return
        try {
            camera.setTorchMode(id, on)
        } catch (e: Exception) { // camera in use by another app
            Log.w(TAG, "Torch failed", e)
        }
    }

    /** Returns false if the user must first allow "Modify system settings". */
    fun setBrightness(fraction: Float): Boolean {
        if (!Settings.System.canWrite(context)) return false
        val resolver = context.contentResolver
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, (fraction.coerceIn(0f, 1f) * 255).toInt().coerceAtLeast(1))
        _state.update { it.copy(brightness = fraction, autoBrightness = false) }
        return true
    }

    fun setAutoBrightness(on: Boolean): Boolean = writeSystem(
        Settings.System.SCREEN_BRIGHTNESS_MODE,
        if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
    )

    fun setAutoRotate(on: Boolean): Boolean = writeSystem(Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)

    /** Returns false if the app has no notification policy access. */
    fun setDnd(on: Boolean): Boolean {
        if (!notifications.isNotificationPolicyAccessGranted) return false
        notifications.setInterruptionFilter(
            if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL,
        )
        refresh()
        return true
    }

    private fun writeSystem(key: String, value: Int): Boolean {
        if (!Settings.System.canWrite(context)) return false
        Settings.System.putInt(context.contentResolver, key, value)
        refresh()
        return true
    }

    fun writeSettingsIntent() =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}".toUri())

    private companion object { const val TAG = "BBDroid" }
}
