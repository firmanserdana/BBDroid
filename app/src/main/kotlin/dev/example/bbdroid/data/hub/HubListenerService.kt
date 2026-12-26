package dev.example.bbdroid.data.hub

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.os.BundleCompat
import dev.example.bbdroid.domain.HubKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val TAG = "BBDroid"

/**
 * Feeds the Hub. Needs the user to grant Notification Access in Android settings.
 * Data stays on the device (Room, app-private storage).
 */
class HubListenerService : NotificationListenerService() {

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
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
            dao.deleteOlderThan(System.currentTimeMillis() - HubSettings.retentionMs(this@HubListenerService))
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
        scope.launch {
            HubLive.handles.remove(sbn.key)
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
        val isMessaging = extras.getString(Notification.EXTRA_TEMPLATE) == Notification.MessagingStyle::class.java.name
        val selfName = BundleCompat.getParcelable(extras, Notification.EXTRA_MESSAGING_PERSON, android.app.Person::class.java)?.name?.toString()
        val messages = (messagesOf(extras, Notification.EXTRA_HISTORIC_MESSAGES) + messagesOf(extras, Notification.EXTRA_MESSAGES))
            .mapNotNull { m ->
                val body = m.text?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                // A message without a sender is from the phone's owner (MessagingStyle convention).
                val self = m.senderPerson == null
                HubMessage(sender = if (self) selfName ?: "Me" else m.senderPerson?.name?.toString().orEmpty(), text = body, time = m.timestamp, self = self)
            }
        val lastMessage = messages.lastOrNull()

        val title = (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: lastMessage?.sender)?.toString().orEmpty()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n")
        val text = (lastMessage?.text
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty()
        // Full text for the reader: big text (mail apps put the message start here), else inbox lines.
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: lines ?: text)
        val account = (extras.getCharSequence(Notification.EXTRA_SUB_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val actions = n.actions.orEmpty()
        val reply = actions.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        val markRead = actions.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ }
        HubLive.handles[sbn.key] = HubLive.Handles(
            contentIntent = n.contentIntent,
            reply = reply,
            markRead = markRead,
            // The app's own buttons (Archive, Delete, Like, Call back...) to show in the Hub reader.
            others = actions.filter { it !== reply && it !== markRead && it.remoteInputs.isNullOrEmpty() && !it.title.isNullOrBlank() },
        )

        val previous = dao.get(sbn.key)
        val thread = if (messages.isEmpty()) previous?.thread.orEmpty()
            else HubThread.encode(HubThread.merge(HubThread.decode(previous?.thread.orEmpty()), messages))
        val changed = previous == null || previous.text != text || previous.title != title
        // The app re-posting our own reply is not something new to read.
        val newForUser = changed && lastMessage?.self != true
        // A new message in a snoozed chat is news: bring it back (the notification key stays the same).
        if (newForUser && previous != null && HubSnooze.isSnoozed(this, sbn.key)) HubSnooze.unsnooze(this, sbn.key)
        dao.upsert(
            HubItem(
                key = sbn.key,
                packageName = sbn.packageName,
                title = title,
                text = text,
                postedAt = sbn.postTime,
                kind = HubKind.classify(n.category, isMessaging).name,
                unread = if (newForUser) true else previous?.unread ?: false,
                active = true,
                body = body,
                account = account,
                thread = thread,
            ),
        )
        Log.d(TAG, "Hub ingest ${sbn.packageName} latency=${System.currentTimeMillis() - sbn.postTime}ms")
    }

    private fun messagesOf(extras: android.os.Bundle, key: String): List<Notification.MessagingStyle.Message> =
        BundleCompat.getParcelableArray(extras, key, android.os.Parcelable::class.java)
            ?.let { Notification.MessagingStyle.Message.getMessagesFromBundleArray(it) }.orEmpty()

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
