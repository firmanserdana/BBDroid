package dev.example.bbdroid.data.hub

import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.Flow

private const val TAG = "BBDroid"

/** Hub reads/writes plus the actions a Hub item allows. */
class HubRepository(context: Context) {
    private val ctx = context.applicationContext
    private val dao = HubDatabase.get(ctx).dao()

    val items: Flow<List<HubItem>> = dao.observeAll()

    fun hasAccess(): Boolean = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /** Opens the per-app Notification Access screen for BBDroid. */
    fun accessSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(ctx, HubListenerService::class.java).flattenToString(),
            )

    fun canReply(item: HubItem) = item.active && HubLive.handles[item.key]?.reply != null

    /** Opens the source: the notification's own intent while it's live, else the app. */
    suspend fun open(item: HubItem, activityContext: Context): Boolean {
        val pi = HubLive.handles[item.key]?.contentIntent
        val opened = (pi != null && send(pi, activityContext)) || launchApp(item.packageName, activityContext)
        if (opened) dao.setUnread(item.key, false)
        return opened
    }

    suspend fun reply(item: HubItem, text: String): Boolean {
        val action = HubLive.handles[item.key]?.reply ?: return false
        val input = action.remoteInputs?.firstOrNull { it.allowFreeFormInput } ?: return false
        val fill = Intent()
        RemoteInput.addResultsToIntent(arrayOf(input), fill, Bundle().apply { putCharSequence(input.resultKey, text) })
        return runCatching { action.actionIntent.send(ctx, 0, fill); true }
            .onFailure { Log.w(TAG, "Reply failed for ${item.key}", it) }
            .getOrDefault(false)
            .also { if (it) dao.setUnread(item.key, false) }
    }

    /** Marks read in the Hub, and in the source app when it offers a mark-as-read action. */
    suspend fun setRead(item: HubItem, read: Boolean) {
        if (read) HubLive.handles[item.key]?.markRead?.let { runCatching { it.actionIntent.send() } }
        dao.setUnread(item.key, !read)
    }

    /** Removes from the Hub and dismisses the notification from the shade. */
    suspend fun delete(item: HubItem) {
        HubLive.cancel?.invoke(item.key)
        dao.delete(item.key)
    }

    suspend fun markAllRead() = dao.markAllRead()
    suspend fun clear() = dao.clear()
    suspend fun trimOlderThan(ageMs: Long) = dao.deleteOlderThan(System.currentTimeMillis() - ageMs)

    private fun send(pi: PendingIntent, activityContext: Context): Boolean = runCatching {
        val options = if (Build.VERSION.SDK_INT >= 34) {
            @Suppress("DEPRECATION")
            ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                .toBundle()
        } else null
        pi.send(activityContext, 0, null, null, null, null, options)
        true
    }.onFailure { Log.w(TAG, "PendingIntent send failed", it) }.getOrDefault(false)

    private fun launchApp(pkg: String, activityContext: Context): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return runCatching { activityContext.startActivity(intent); true }.getOrDefault(false)
    }
}
