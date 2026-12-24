package dev.example.bbdroid.data.mail

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.example.bbdroid.R
import dev.example.bbdroid.data.hub.HubItem

/**
 * New-mail alerts for accounts connected to the Hub. Accounts whose mail app is linked ([MailAccount.hidePackage])
 * stay quiet, because that app already notifies. The Hub's notification listener ignores BBDroid's own notifications,
 * so these don't come back into the Hub as duplicates.
 */
object MailNotifier {
    const val CHANNEL = "mail"
    val ACTION_OPEN_HUB = "${dev.example.bbdroid.BuildConfig.APPLICATION_ID}.OPEN_HUB"
    val ACTION_OPEN_HUB_ITEM = "${dev.example.bbdroid.BuildConfig.APPLICATION_ID}.OPEN_HUB_ITEM"
    val EXTRA_HUB_KEY = "${dev.example.bbdroid.BuildConfig.APPLICATION_ID}.HUB_KEY"
    private const val MAX_INDIVIDUAL = 5

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "New email", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Mail arriving in accounts connected to the Hub"
                },
            )
        }
    }

    /** Notifications allowed. POST_NOTIFICATIONS only exists from Android 13; on 12 (Note10 stock) the app setting decides. */
    fun canPost(context: Context) =
        (android.os.Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Android 13+ asks; earlier versions have no runtime permission for this. */
    fun needsRuntimePermission(context: Context) = android.os.Build.VERSION.SDK_INT >= 33 && !canPost(context)

    /** True while the Hub is on screen: new mail shows up there, so no alert sound or popup. */
    @Volatile var hubOnScreen = false

    fun notifyNew(context: Context, account: MailAccount, items: List<HubItem>) {
        if (hubOnScreen) return
        if (!account.notify || account.hidePackage != null || !canPost(context)) return
        ensureChannel(context)
        val nm = NotificationManagerCompat.from(context)
        val group = "mail-${account.id}"
        items.sortedBy { it.postedAt }.takeLast(MAX_INDIVIDUAL).forEach { item ->
            val subject = item.text.substringBefore('\n')
            val preview = item.text.substringAfter('\n', "")
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_bb_mail)
                .setContentTitle(item.title)
                .setContentText(subject)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$subject\n$preview"))
                .setSubText(account.email)
                .setWhen(item.postedAt).setShowWhen(true)
                .setCategory(NotificationCompat.CATEGORY_EMAIL)
                .setGroup(group)
                .setAutoCancel(true)
                .setContentIntent(openIntent(context, item.key))
                .build()
            try { nm.notify(item.key, 0, n) } catch (_: SecurityException) { return } // permission revoked meanwhile
        }
        val summary = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_bb_mail)
            .setContentTitle(account.email)
            .setContentText("New email")
            .setGroup(group).setGroupSummary(true).setAutoCancel(true)
            .setContentIntent(openIntent(context, null))
            .build()
        try { nm.notify(group, 0, summary) } catch (_: SecurityException) { }
    }

    /** Clears an item's alert once it was read in the Hub. */
    fun cancel(context: Context, key: String) = NotificationManagerCompat.from(context).cancel(key, 0)

    private fun openIntent(context: Context, key: String?): PendingIntent {
        val intent = Intent(context, dev.example.bbdroid.ui.HomeActivity::class.java)
            .setAction(if (key == null) ACTION_OPEN_HUB else ACTION_OPEN_HUB_ITEM)
            .putExtra(EXTRA_HUB_KEY, key)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context, key?.hashCode() ?: 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
