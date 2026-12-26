package dev.example.bbdroid.data.hub

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.example.bbdroid.R
import dev.example.bbdroid.ui.HomeActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Calendar
import java.util.concurrent.TimeUnit

enum class SnoozeDuration(val id: String, val label: String) {
    ONE_HOUR("1h", "1 hour"),
    TONIGHT("tonight", "Tonight (20:00)"),
    TOMORROW("tomorrow", "Tomorrow (09:00)"),
}

/** Pure helper so snooze wake-up calculations can be unit-tested without Android. */
internal fun computeSnoozeWakeAt(nowMillis: Long, duration: SnoozeDuration): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return when (duration) {
        SnoozeDuration.ONE_HOUR -> nowMillis + TimeUnit.HOURS.toMillis(1)
        SnoozeDuration.TONIGHT -> {
            cal.set(Calendar.HOUR_OF_DAY, 20)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            if (cal.timeInMillis <= nowMillis + TimeUnit.MINUTES.toMillis(15)) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            cal.timeInMillis
        }
        SnoozeDuration.TOMORROW -> {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.set(Calendar.HOUR_OF_DAY, 9)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }
    }
}

/** Persists snoozed Hub item keys (`itemKey -> wakeAtMillis`) and schedules WorkManager wake-ups. */
object HubSnooze {
    private const val PREFS = "hub_snooze"
    private const val WORK_PREFIX = "hub_snooze_"
    const val CHANNEL_ID = "bbdroid_snooze"
    const val KEY_ITEM_KEY = "item_key"
    const val KEY_TITLE = "title"

    @Volatile private var loaded = false
    private val _snoozed = MutableStateFlow<Map<String, Long>>(emptyMap())
    val snoozed: StateFlow<Map<String, Long>> = _snoozed.asStateFlow()

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val active = mutableMapOf<String, Long>()
            prefs.all.forEach { (k, v) ->
                val wake = v as? Long ?: return@forEach
                if (wake > now) active[k] = wake
            }
            _snoozed.value = active
            loaded = true
        }
    }

    fun snooze(context: Context, itemKey: String, title: String, duration: SnoozeDuration) {
        val ctx = context.applicationContext
        ensureLoaded(ctx)
        val wakeAt = computeSnoozeWakeAt(System.currentTimeMillis(), duration)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putLong(itemKey, wakeAt) }
        _snoozed.update { it + (itemKey to wakeAt) }

        val delayMs = (wakeAt - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val req = OneTimeWorkRequestBuilder<HubSnoozeWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putString(KEY_ITEM_KEY, itemKey).putString(KEY_TITLE, title).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "$WORK_PREFIX${itemKey.hashCode()}",
            ExistingWorkPolicy.REPLACE,
            req,
        )
    }

    fun unsnooze(context: Context, itemKey: String) {
        val ctx = context.applicationContext
        ensureLoaded(ctx)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(itemKey) }
        _snoozed.update { it - itemKey }
        WorkManager.getInstance(ctx).cancelUniqueWork("$WORK_PREFIX${itemKey.hashCode()}")
    }

    fun unsnoozeAll(context: Context) {
        val ctx = context.applicationContext
        ensureLoaded(ctx)
        val keys = _snoozed.value.keys.toList()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() }
        _snoozed.value = emptyMap()
        val wm = WorkManager.getInstance(ctx)
        keys.forEach { wm.cancelUniqueWork("$WORK_PREFIX${it.hashCode()}") }
    }

    fun purgeExpired(context: Context, now: Long = System.currentTimeMillis()) {
        val ctx = context.applicationContext
        ensureLoaded(ctx)
        val expired = _snoozed.value.filterValues { it <= now }.keys
        if (expired.isEmpty()) return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { expired.forEach(::remove) }
        _snoozed.update { it - expired }
    }
}

class HubSnoozeWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val key = inputData.getString(HubSnooze.KEY_ITEM_KEY) ?: return Result.success()
        val title = inputData.getString(HubSnooze.KEY_TITLE).orEmpty().ifBlank { "Snoozed item" }
        HubSnooze.unsnooze(applicationContext, key)
        runCatching {
            HubDatabase.get(applicationContext).dao().setUnread(key, true)
        }
        runCatching { postReminder(title, key.hashCode()) }
        return Result.success()
    }

    private fun postReminder(title: String, id: Int) {
        val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            HubSnooze.CHANNEL_ID,
            "Hub reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        nm.createNotificationChannel(channel)
        val open = Intent(applicationContext, HomeActivity::class.java)
            .setAction("${applicationContext.packageName}.SHOW_HUB")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(
            applicationContext,
            id,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, HubSnooze.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bb_hub)
            .setContentTitle("Reminder: $title")
            .setContentText("Back in your BBDroid Hub")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(id, notification)
    }
}
