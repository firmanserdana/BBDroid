package dev.example.bbdroid.data.hub

import android.app.Notification
import android.app.PendingIntent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory handles for notifications still in the shade. PendingIntents can't be stored in a database,
 * so tap-to-open, reply and mark-read only work while the source notification is active.
 */
object HubLive {
    data class Handles(
        val contentIntent: PendingIntent?,
        val reply: Notification.Action?,
        val markRead: Notification.Action?,
        val others: List<Notification.Action> = emptyList(),
    )

    val handles = ConcurrentHashMap<String, Handles>()

    private val _connected = MutableStateFlow(false)
    /** True while the system has our listener bound (Notification Access granted and service running). */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()
    internal fun setConnected(value: Boolean) { _connected.value = value }

    /** Set by the service so the UI can dismiss notifications from the shade. */
    @Volatile internal var cancel: ((String) -> Unit)? = null
}
