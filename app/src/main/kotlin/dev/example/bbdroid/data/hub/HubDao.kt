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
    /** Keep the table bounded. */
    @Query("DELETE FROM hub_items WHERE postedAt < :before") suspend fun deleteOlderThan(before: Long)
}
