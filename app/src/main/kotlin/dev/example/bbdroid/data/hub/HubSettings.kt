package dev.example.bbdroid.data.hub

import android.content.Context
import androidx.core.content.edit

/** User options for the Hub, in plain SharedPreferences (read by the listener service too). */
object HubSettings {
    private const val PREFS = "hub"
    private const val KEY_RETENTION_DAYS = "retention_days"
    val RETENTION_CHOICES = listOf(7, 30, 90)
    const val DEFAULT_RETENTION_DAYS = 30

    fun retentionDays(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_RETENTION_DAYS, DEFAULT_RETENTION_DAYS)

    fun setRetentionDays(context: Context, days: Int) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putInt(KEY_RETENTION_DAYS, days) }

    private const val KEY_READ_IN_HUB = "read_in_hub"
    /** Tapping a Hub item opens it inside the Hub (BB10-style) instead of in its app. */
    fun readInHub(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_READ_IN_HUB, true)
    fun setReadInHub(context: Context, value: Boolean) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_READ_IN_HUB, value) }

    // --- Priority Hub (BB10): people and senders whose items are marked and can be shown on their own ---
    private const val KEY_PRIORITY = "priority"

    /** Who an item is from, as stored in the priority list: mail sender address, else app + sender name. */
    fun priorityKey(item: HubItem): String =
        if (dev.example.bbdroid.data.mail.MailAccount.isMailPackage(item.packageName))
            "mail|" + (dev.example.bbdroid.data.mail.MailMeta.decode(item.meta)?.fromAddress?.lowercase()?.ifBlank { null } ?: item.title)
        else item.packageName + "|" + item.title

    fun priority(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY_PRIORITY, emptySet()).orEmpty().toSet()
    fun setPriority(context: Context, keys: Set<String>) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putStringSet(KEY_PRIORITY, keys) }

    fun retentionMs(context: Context): Long = retentionDays(context) * 24L * 60 * 60 * 1000
}
