package dev.example.bbdroid.data.hub

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.example.bbdroid.R
import dev.example.bbdroid.data.mail.MailAccount
import dev.example.bbdroid.data.mail.MailMeta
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

/**
 * Keys the Hub hides right now. A mail conversation is snoozed as a whole while its newest mail is ([conversationOf]
 * gives the group, null for anything else): otherwise the next older mail would just take its place, and a new reply
 * brings the conversation back. [items] are newest first.
 */
internal fun hiddenBySnooze(
    items: List<HubItem>,
    snoozed: Map<String, Long>,
    now: Long,
    conversationOf: (HubItem) -> String?,
): Set<String> {
    val active = snoozed.filterValues { it > now }.keys
    if (active.isEmpty()) return emptySet()
    val hiddenGroups = mutableMapOf<String, Boolean>()
    return items.filter { item ->
        val group = conversationOf(item) ?: return@filter item.key in active
        hiddenGroups.getOrPut(group) { item.key in active }
    }.mapTo(mutableSetOf()) { it.key }
}

/** Snoozes a newer mail has ended: the conversation is showing again, so they must not count, remind or hide it later. */
internal fun snoozesEndedByReply(
    items: List<HubItem>,
    snoozed: Map<String, Long>,
    now: Long,
    conversationOf: (HubItem) -> String?,
): Set<String> {
    if (snoozed.isEmpty()) return emptySet()
    val hidden = hiddenBySnooze(items, snoozed, now, conversationOf)
    return items.map { it.key }.filterTo(mutableSetOf()) { key -> snoozed[key]?.let { it > now } == true && key !in hidden }
}

/** Account + conversation of a mailbox item, or null for notifications and mails without one. */
internal fun mailConversation(item: HubItem): String? =
    if (!MailAccount.isMailPackage(item.packageName)) null
    else MailMeta.decode(item.meta)?.conversation?.takeIf { it.isNotBlank() }?.let { "${item.packageName}|$it" }

/** Active snoozed item count matching items currently in the Hub. */
internal fun activeSnoozedCount(items: List<HubItem>, snoozed: Map<String, Long>, now: Long): Int =
    items.count { snoozed[it.key]?.let { wakeAt -> wakeAt > now } == true }

private fun sha256Hex(input: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/** Collision-free WorkManager unique work name for a snoozed Hub item. */
internal fun snoozeWorkName(itemKey: String): String = "hub_snooze_${sha256Hex(itemKey)}"

/** Persists snoozed Hub item keys (`itemKey -> wakeAtMillis`) and schedules WorkManager wake-ups. */
object HubSnooze {
    private const val PREFS = "hub_snooze"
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

    fun isSnoozed(context: Context, itemKey: String): Boolean {
        ensureLoaded(context)
        return itemKey in _snoozed.value
    }

    /** [hiddenBySnooze] straight from the database, for the Peek overlay that runs without the Hub loaded. */
    internal suspend fun hiddenKeys(context: Context, dao: HubDao): Set<String> {
        ensureLoaded(context)
        val map = _snoozed.value
        val packages = map.keys.mapNotNull { dao.get(it)?.packageName }.toSet()
        val items = packages.flatMap { dao.byPackage(it) }.sortedByDescending { it.postedAt }
        return hiddenBySnooze(items, map, System.currentTimeMillis(), ::mailConversation)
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
            snoozeWorkName(itemKey),
            ExistingWorkPolicy.REPLACE,
            req,
        )
    }

    fun unsnooze(context: Context, itemKey: String) {
        val ctx = context.applicationContext
        ensureLoaded(ctx)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(itemKey) }
        _snoozed.update { it - itemKey }
        WorkManager.getInstance(ctx).cancelUniqueWork(snoozeWorkName(itemKey))
    }

    fun unsnoozeAll(context: Context) {
        val ctx = context.applicationContext
        ensureLoaded(ctx)
        val keys = _snoozed.value.keys.toList()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() }
        _snoozed.value = emptyMap()
        val wm = WorkManager.getInstance(ctx)
        keys.forEach { wm.cancelUniqueWork(snoozeWorkName(it)) }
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
        val dao = HubDatabase.get(applicationContext).dao()
        // Deleted meanwhile (here, in the mail app, or by the history limit): nothing to be reminded of.
        if (dao.get(key) == null) return Result.success()
        runCatching { dao.setUnread(key, true) }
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
        val pi = PendingIntent.getActivity(
            applicationContext,
            id,
            HomeActivity.hubIntent(applicationContext),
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
