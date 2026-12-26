package dev.example.bbdroid.data.hub

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HubDao {
    // Room: up to 400 mails per account plus notifications.
    @Query("SELECT * FROM hub_items ORDER BY postedAt DESC LIMIT 1500")
    fun observeAll(): Flow<List<HubItem>>

    @Upsert suspend fun upsert(item: HubItem)

    @Query("SELECT * FROM hub_items WHERE `key` = :key") suspend fun get(key: String): HubItem?

    @Query("UPDATE hub_items SET unread = :unread WHERE `key` = :key") suspend fun setUnread(key: String, unread: Boolean)
    @Query("UPDATE hub_items SET unread = 0") suspend fun markAllRead()
    @Query("UPDATE hub_items SET active = 0 WHERE `key` = :key") suspend fun setInactive(key: String)
    @Query("UPDATE hub_items SET active = 0") suspend fun setAllInactive()
    @Query("DELETE FROM hub_items WHERE `key` = :key") suspend fun deleteItem(key: String)
    @Query("DELETE FROM mail_html WHERE `key` = :key") suspend fun deleteHtml(key: String)
    @androidx.room.Transaction suspend fun delete(key: String) { deleteItem(key); deleteHtml(key) }
    @Query("DELETE FROM hub_items") suspend fun clearItems()
    @Query("DELETE FROM mail_html") suspend fun clearHtml()
    @androidx.room.Transaction suspend fun clear() { clearItems(); clearHtml() }
    @Query("SELECT * FROM hub_items WHERE unread = 1 AND packageName LIKE 'mail:%'") suspend fun unreadMail(): List<HubItem>
    /** Keys only / newest few: for the system-wide Peek preview, which must not load every mail body. */
    @Query("SELECT `key` FROM hub_items WHERE unread = 1") suspend fun unreadKeys(): List<String>
    @Query("SELECT * FROM hub_items WHERE unread = 1 ORDER BY postedAt DESC LIMIT :limit") suspend fun newestUnread(limit: Int): List<HubItem>
    @Query("SELECT * FROM hub_items WHERE packageName = :pkg") suspend fun byPackage(pkg: String): List<HubItem>
    @Query("DELETE FROM hub_items WHERE packageName = :pkg") suspend fun deleteItemsByPackage(pkg: String)
    @Query("DELETE FROM mail_html WHERE `key` LIKE :prefix || '%'") suspend fun deleteHtmlByPrefix(prefix: String)
    @androidx.room.Transaction suspend fun deleteByPackage(pkg: String) { deleteItemsByPackage(pkg); deleteHtmlByPrefix("$pkg:") }
    @Query("DELETE FROM hub_items WHERE `key` IN (:keys)") suspend fun deleteItemKeys(keys: List<String>)
    @Query("DELETE FROM mail_html WHERE `key` IN (:keys)") suspend fun deleteHtmlKeys(keys: List<String>)
    @androidx.room.Transaction suspend fun deleteKeys(keys: List<String>) { keys.chunked(500).forEach { deleteItemKeys(it); deleteHtmlKeys(it) } }

    @Upsert suspend fun upsertHtml(html: MailHtml)
    @Query("SELECT html FROM mail_html WHERE `key` = :key") suspend fun html(key: String): String?

    // Outbox (mail waiting for the network)
    @androidx.room.Insert suspend fun queue(entry: OutboxEntry): Long
    @Query("SELECT * FROM outbox ORDER BY id") suspend fun outbox(): List<OutboxEntry>
    @Query("SELECT COUNT(*) FROM outbox") fun outboxCount(): Flow<Int>
    @Query("DELETE FROM outbox WHERE id = :id") suspend fun unqueue(id: Long)
    @Query("UPDATE outbox SET attempts = attempts + 1, lastError = :error WHERE id = :id") suspend fun failed(id: Long, error: String)
    /** Keep the table bounded. */
    // Mailbox items follow their account's window, not the Hub's age limit.
    @Query("DELETE FROM hub_items WHERE postedAt < :before AND packageName NOT LIKE 'mail:%'") suspend fun deleteOlderThan(before: Long)
}
