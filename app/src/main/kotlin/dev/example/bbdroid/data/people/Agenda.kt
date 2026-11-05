package dev.example.bbdroid.data.people

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One upcoming calendar event for the Hub's agenda strip. */
data class AgendaEvent(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val location: String)

/**
 * Upcoming events for the top of the Hub (BB10's Hub showed your next meetings above the messages).
 * Read-only, from the calendars on the phone, via CalendarContract.Instances (recurring events expanded).
 * Needs READ_CALENDAR; without it the strip offers to turn it on.
 */
object Agenda {
    const val HOURS_AHEAD = 36

    fun canRead(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun upcoming(context: Context, limit: Int = 5): List<AgendaEvent> = withContext(Dispatchers.IO) {
        if (!canRead(context)) return@withContext emptyList()
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now - 3600_000L) // include what's on right now
            ContentUris.appendId(it, now + HOURS_AHEAD * 3600_000L)
        }.build()
        val cols = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION,
        )
        runCatching {
            context.contentResolver.query(uri, cols, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC")
                ?.use { c ->
                    buildList {
                        while (c.moveToNext()) {
                            val e = AgendaEvent(c.getLong(0), c.getString(1).orEmpty().ifBlank { "(no title)" }, c.getLong(2), c.getLong(3), c.getInt(4) == 1, c.getString(5).orEmpty())
                            if (e.end > now) add(e) // drop ones already over
                        }
                    }
                }.orEmpty().take(limit)
        }.onFailure { android.util.Log.w("BBDroid", "Agenda query failed", it) }.getOrDefault(emptyList())
    }

    /** Opens the event in the calendar app. */
    fun openIntent(event: AgendaEvent): Intent =
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
