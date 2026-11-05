package dev.example.bbdroid.data.hub

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HubDao {
    @Query("SELECT * FROM hub_items ORDER BY postedAt DESC LIMIT 500")
    fun observeAll(): Flow<List<HubItem>>

    @Upsert suspend fun upsert(item: HubItem)

    @Query("SELECT * FROM hub_items WHERE `key` = :key") suspend fun get(key: String): HubItem?

    @Query("UPDATE hub_items SET unread = :unread WHERE `key` = :key") suspend fun setUnread(key: String, unread: Boolean)
    @Query("UPDATE hub_items SET unread = 0") suspend fun markAllRead()
    @Query("UPDATE hub_items SET active = 0 WHERE `key` = :key") suspend fun setInactive(key: String)
    @Query("UPDATE hub_items SET active = 0") suspend fun setAllInactive()
    @Query("DELETE FROM hub_items WHERE `key` = :key") suspend fun delete(key: String)
    @Query("DELETE FROM hub_items") suspend fun clear()
    @Query("SELECT * FROM hub_items WHERE unread = 1 AND packageName LIKE 'mail:%'") suspend fun unreadMail(): List<HubItem>
    @Query("SELECT * FROM hub_items WHERE packageName = :pkg") suspend fun byPackage(pkg: String): List<HubItem>
    @Query("DELETE FROM hub_items WHERE packageName = :pkg") suspend fun deleteByPackage(pkg: String)
    @Query("DELETE FROM hub_items WHERE `key` IN (:keys)") suspend fun deleteKeys(keys: List<String>)
    /** Keep the table bounded. */
    // Mailbox items follow their account's window, not the Hub's age limit.
    @Query("DELETE FROM hub_items WHERE postedAt < :before AND packageName NOT LIKE 'mail:%'") suspend fun deleteOlderThan(before: Long)
}
