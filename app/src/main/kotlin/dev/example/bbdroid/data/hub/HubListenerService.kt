package dev.example.bbdroid.data.hub

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import dev.example.bbdroid.domain.HubKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val TAG = "BBDroid"
private const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000 // keep 30 days of Hub history

/**
 * Feeds the Hub. Needs the user to grant Notification Access in Android settings.
 * Data stays on the device (Room, app-private storage).
 */
class HubListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dao by lazy { HubDatabase.get(this).dao() }

    override fun onListenerConnected() {
        Log.i(TAG, "Hub listener connected")
        HubLive.setConnected(true)
        HubLive.cancel = { key -> runCatching { cancelNotification(key) } }
        val active = runCatching { activeNotifications }.getOrNull().orEmpty()
        scope.launch {
            HubLive.handles.clear()
            dao.setAllInactive()
            active.forEach { ingest(it) }
            dao.deleteOlderThan(System.currentTimeMillis() - RETENTION_MS)
        }
    }

    override fun onListenerDisconnected() {
        Log.i(TAG, "Hub listener disconnected")
        HubLive.setConnected(false)
        HubLive.cancel = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        scope.launch { ingest(sbn) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        HubLive.handles.remove(sbn.key)
        scope.launch {
            dao.setInactive(sbn.key)
            // Opening it from the shade, or swiping it away, means the user has seen it.
            if (reason == REASON_CLICK || reason == REASON_CANCEL || reason == REASON_CANCEL_ALL) {
                dao.setUnread(sbn.key, false)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun ingest(sbn: StatusBarNotification) {
        val n = sbn.notification
        if (!isHubWorthy(sbn)) return
        val extras = n.extras
        val isMessaging = n.extras.getString(Notification.EXTRA_TEMPLATE) == Notification.MessagingStyle::class.java.name
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES, android.os.Parcelable::class.java)
        val lastMessage = messages?.let { Notification.MessagingStyle.Message.getMessagesFromBundleArray(it).lastOrNull() }

        val title = (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: lastMessage?.senderPerson?.name)?.toString().orEmpty()
        val text = (lastMessage?.text
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val actions = n.actions.orEmpty()
        HubLive.handles[sbn.key] = HubLive.Handles(
            contentIntent = n.contentIntent,
            reply = actions.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true },
            markRead = actions.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ },
        )

        val previous = dao.get(sbn.key)
        val changed = previous == null || previous.text != text || previous.title != title
        dao.upsert(
            HubItem(
                key = sbn.key,
                packageName = sbn.packageName,
                title = title,
                text = text,
                postedAt = sbn.postTime,
                kind = HubKind.classify(n.category, isMessaging).name,
                unread = if (changed) true else previous!!.unread,
                active = true,
            ),
        )
        Log.d(TAG, "Hub ingest ${sbn.packageName} latency=${System.currentTimeMillis() - sbn.postTime}ms")
    }

    /** Skip ongoing/system noise: our own, ongoing, foreground-service, group summaries, media. */
    private fun isHubWorthy(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (sbn.packageName == packageName) return false
        if (sbn.isOngoing) return false
        if (n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return false
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (n.category == Notification.CATEGORY_TRANSPORT || n.category == Notification.CATEGORY_PROGRESS ||
            n.category == Notification.CATEGORY_SERVICE || n.category == Notification.CATEGORY_SYSTEM) return false
        return true
    }
}
