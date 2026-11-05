package dev.example.bbdroid.data.hub

import android.content.Context

/** User options for the Hub, in plain SharedPreferences (read by the listener service too). */
object HubSettings {
    private const val PREFS = "hub"
    private const val KEY_RETENTION_DAYS = "retention_days"
    val RETENTION_CHOICES = listOf(7, 30, 90)
    const val DEFAULT_RETENTION_DAYS = 30

    fun retentionDays(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_RETENTION_DAYS, DEFAULT_RETENTION_DAYS)

    fun setRetentionDays(context: Context, days: Int) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_RETENTION_DAYS, days).apply()

    fun retentionMs(context: Context): Long = retentionDays(context) * 24L * 60 * 60 * 1000
}
