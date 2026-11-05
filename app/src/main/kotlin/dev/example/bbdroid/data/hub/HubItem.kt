package dev.example.bbdroid.data.hub

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One Hub entry, normalized from a notification. Stays in app-private storage only; never uploaded.
 * [key] is the StatusBarNotification key, so updates to a conversation replace the same row.
 */
@Entity(tableName = "hub_items", indices = [Index("postedAt"), Index("packageName")])
data class HubItem(
    @PrimaryKey val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val kind: String,          // HubKind name
    val unread: Boolean = true,
    val active: Boolean = true, // still shown in the system shade (live actions available)
    val body: String = "",      // full text (big text / inbox lines) for reading in the Hub
    val account: String = "",   // sub-text, e.g. the mail account
    val thread: String = "",    // conversation history, JSON (see HubThread)
    val meta: String = "",      // mailbox items: account, server ref, reply headers, attachments (JSON, see MailMeta)
)
