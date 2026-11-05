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
    const val EXTRA_HUB_KEY = "dev.example.bbdroid.HUB_KEY"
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

    fun canPost(context: Context) =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun notifyNew(context: Context, account: MailAccount, items: List<HubItem>) {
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
            runCatching { nm.notify(item.key, 0, n) } // SecurityException if the permission was just revoked
        }
        val summary = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_bb_mail)
            .setContentTitle(account.email)
            .setContentText("New email")
            .setGroup(group).setGroupSummary(true).setAutoCancel(true)
            .setContentIntent(openIntent(context, null))
            .build()
        runCatching { nm.notify(group, 0, summary) }
    }

    /** Clears an item's alert once it was read in the Hub. */
    fun cancel(context: Context, key: String) = NotificationManagerCompat.from(context).cancel(key, 0)

    private fun openIntent(context: Context, key: String?): PendingIntent {
        val intent = Intent(context, dev.example.bbdroid.ui.HomeActivity::class.java)
            .setAction(if (key == null) "dev.example.bbdroid.OPEN_HUB" else "dev.example.bbdroid.OPEN_HUB_ITEM")
            .putExtra(EXTRA_HUB_KEY, key)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context, key?.hashCode() ?: 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
