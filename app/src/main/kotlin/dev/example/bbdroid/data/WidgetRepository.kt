package dev.example.bbdroid.data

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.pm.LauncherApps
import android.util.Log
import androidx.core.content.edit
import dev.example.bbdroid.domain.moved
import dev.example.bbdroid.ui.widgets.BBWidgetHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "BBDroid"

/**
 * Widget frames: the ordered list of AppWidget ids pinned to Active Frames.
 * Ids are owned by our [BBWidgetHost]; the system keeps them across reboots, we keep the order.
 * One instance per process (the host must be shared by the activity and the view model).
 */
class WidgetRepository private constructor(context: Context) {

    private val ctx = context.applicationContext
    val manager: AppWidgetManager = AppWidgetManager.getInstance(ctx)
    val host = BBWidgetHost(ctx, HOST_ID)
    private val prefs = ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    private val _ids = MutableStateFlow(load())
    val ids: StateFlow<List<Int>> = _ids.asStateFlow()

    init { cleanOrphans() }

    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    /** All widget providers across the user's profiles, sorted by label. */
    fun providers(): List<AppWidgetProviderInfo> {
        val profiles = ctx.getSystemService(LauncherApps::class.java).profiles
        val pm = ctx.packageManager
        return profiles.flatMap { manager.getInstalledProvidersForProfile(it) }
            .sortedBy { it.loadLabel(pm).lowercase() }
    }

    fun allocate(): Int = host.allocateAppWidgetId()

    fun bindIfAllowed(id: Int, info: AppWidgetProviderInfo): Boolean =
        manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)

    fun add(id: Int) {
        if (id !in _ids.value) save(_ids.value + id)
        Log.i(TAG, "Widget frame added: $id ${info(id)?.provider}")
    }

    /** Remove a pinned widget frame and release its id. */
    fun remove(id: Int) {
        save(_ids.value - id)
        host.deleteAppWidgetId(id)
        Log.i(TAG, "Widget frame removed: $id")
    }

    /** Release an id that never became a frame (bind/configure cancelled). */
    fun discard(id: Int) = host.deleteAppWidgetId(id)

    fun move(id: Int, delta: Int) = save(_ids.value.moved(id, delta))

    /** Drop ids the host no longer knows (provider uninstalled) and free ids we no longer reference. */
    private fun cleanOrphans() {
        val hostIds = host.appWidgetIds.toSet()
        hostIds.filter { it !in _ids.value }.forEach { host.deleteAppWidgetId(it) }
        val valid = _ids.value.filter { it in hostIds && info(it) != null }
        if (valid != _ids.value) save(valid)
    }

    private fun load(): List<Int> =
        prefs.getString(KEY, "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }

    private fun save(list: List<Int>) {
        _ids.value = list
        prefs.edit { putString(KEY, list.joinToString(",")) }
    }

    companion object {
        private const val HOST_ID = 0xBB10
        private const val KEY = "ids"
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile private var instance: WidgetRepository? = null
        fun get(context: Context): WidgetRepository =
            instance ?: synchronized(this) { instance ?: WidgetRepository(context).also { instance = it } }
    }
}
