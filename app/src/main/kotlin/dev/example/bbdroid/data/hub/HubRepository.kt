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
import dev.example.bbdroid.data.mail.MailAccount
import dev.example.bbdroid.data.mail.MailException
import dev.example.bbdroid.data.mail.MailMeta
import dev.example.bbdroid.data.mail.MailProvider

private const val TAG = "BBDroid"
private val REMOVING_WORDS = listOf("archive", "delete", "trash", "dismiss")

/** One of the source app's notification buttons, as the Hub reader shows it. */
data class HubAction(val index: Int, val label: String, val removes: Boolean)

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

    private val accounts = dev.example.bbdroid.data.mail.MailAccounts.get(ctx)

    /** Mailbox item (IMAP/Gmail account) rather than a notification: its account, provider and server details. */
    private class Mail(val account: MailAccount, val provider: MailProvider, val meta: MailMeta)
    private fun mail(item: HubItem): Mail? {
        val meta = MailMeta.decode(item.meta) ?: return null
        val account = accounts.get(meta.accountId) ?: return null
        return Mail(account, MailProvider.of(ctx, account), meta)
    }
    fun isMail(item: HubItem) = MailAccount.isMailPackage(item.packageName)

    fun canReply(item: HubItem) = if (isMail(item)) mail(item) != null else item.active && HubLive.handles[item.key]?.reply != null

    /** Mail items open in the account's mail app only when one is linked (hidden notifications app). */
    fun canOpenApp(item: HubItem) = !isMail(item) || mail(item)?.account?.hidePackage != null

    /** The source app's own notification buttons (Archive, Delete, ...), while the notification is live. */
    fun appActions(item: HubItem): List<HubAction> =
        if (isMail(item)) listOf(HubAction(0, "Archive", removes = true))
        else if (!item.active) emptyList()
        else HubLive.handles[item.key]?.others.orEmpty().mapIndexed { i, a ->
            HubAction(i, a.title.toString(), removes = a.semanticAction == android.app.Notification.Action.SEMANTIC_ACTION_DELETE ||
                a.semanticAction == android.app.Notification.Action.SEMANTIC_ACTION_ARCHIVE ||
                REMOVING_WORDS.any { a.title.toString().contains(it, ignoreCase = true) })
        }

    /** Runs an app action from the reader. Archive/Delete-type actions also take the item out of the Hub. */
    suspend fun runAction(item: HubItem, action: HubAction): Boolean {
        mail(item)?.let { m ->
            if (!m.provider.archive(m.meta.ref)) throw MailException("This mail server has no Archive folder.")
            dao.delete(item.key)
            return true
        }
        val native = HubLive.handles[item.key]?.others?.getOrNull(action.index) ?: return false
        val ok = runCatching { native.actionIntent.send(); true }
            .onFailure { Log.w(TAG, "Action ${action.label} failed for ${item.key}", it) }.getOrDefault(false)
        if (ok) { if (action.removes) dao.delete(item.key) else dao.setUnread(item.key, false) }
        return ok
    }

    /** Opened in the Hub reader: read in the Hub only. The source app's mark-read would often dismiss
     *  the notification and take the reply action with it. */
    suspend fun markSeen(item: HubItem) {
        if (!item.unread) return
        dao.setUnread(item.key, false)
        // Mailboxes: reading in the Hub is reading. If the server can't be reached, the next sync shows it unread again.
        mail(item)?.let { m -> runCatching { m.provider.setSeen(m.meta.ref, true) } }
    }

    /** Opens the source: the notification's own intent while it's live, else the app. */
    suspend fun open(item: HubItem, activityContext: Context): Boolean {
        mail(item)?.let { m -> return m.account.hidePackage?.let { launchApp(it, activityContext) } ?: false }
        val pi = HubLive.handles[item.key]?.contentIntent
        val opened = (pi != null && send(pi, activityContext)) || launchApp(item.packageName, activityContext)
        if (opened) dao.setUnread(item.key, false)
        return opened
    }

    suspend fun reply(item: HubItem, text: String): Boolean {
        mail(item)?.let { m ->
            val quoted = item.body.lineSequence().take(200).joinToString("\n") { "> $it" }
            val date = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(item.postedAt))
            m.provider.send(
                to = m.meta.fromAddress,
                subject = dev.example.bbdroid.data.mail.replySubject(m.meta.subject),
                body = "$text\n\nOn $date, ${item.title} wrote:\n$quoted",
                inReplyTo = m.meta.messageId, references = m.meta.references, threadId = m.meta.threadId,
            )
            markSeen(item)
            return true
        }
        val action = HubLive.handles[item.key]?.reply ?: return false
        val input = action.remoteInputs?.firstOrNull { it.allowFreeFormInput } ?: return false
        val fill = Intent()
        RemoteInput.addResultsToIntent(arrayOf(input), fill, Bundle().apply { putCharSequence(input.resultKey, text) })
        return runCatching { action.actionIntent.send(ctx, 0, fill); true }
            .onFailure { Log.w(TAG, "Reply failed for ${item.key}", it) }
            .getOrDefault(false)
            .also { sent ->
                if (!sent) return@also
                // Show the reply in the conversation right away; the app's own copy is merged later without duplicating.
                val current = dao.get(item.key) ?: return@also
                val own = HubMessage("Me", text, System.currentTimeMillis(), self = true)
                val history = HubThread.decode(current.thread).ifEmpty {
                    listOf(HubMessage(current.title, current.text, current.postedAt, self = false))
                }
                dao.upsert(current.copy(unread = false, thread = HubThread.encode(HubThread.merge(history, listOf(own)))))
            }
    }

    /** Marks read in the Hub, and in the source app when it offers a mark-as-read action. */
    suspend fun setRead(item: HubItem, read: Boolean) {
        mail(item)?.let { m -> m.provider.setSeen(m.meta.ref, read); dao.setUnread(item.key, !read); return }
        if (read) HubLive.handles[item.key]?.markRead?.let { runCatching { it.actionIntent.send() } }
        dao.setUnread(item.key, !read)
    }

    /** Removes from the Hub and dismisses the notification from the shade. */
    suspend fun delete(item: HubItem) {
        mail(item)?.let { m -> m.provider.delete(m.meta.ref); dao.delete(item.key); return }
        HubLive.cancel?.invoke(item.key)
        dao.delete(item.key)
    }

    suspend fun markAllRead() {
        val mailItems = dao.unreadMail()
        dao.markAllRead()
        mailItems.forEach { item -> mail(item)?.let { m -> runCatching { m.provider.setSeen(m.meta.ref, true) } } }
    }
    /** Removes an account's mail from the Hub (account removed). */
    suspend fun removeAccountItems(account: MailAccount) = dao.deleteByPackage(account.hubPackage)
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
