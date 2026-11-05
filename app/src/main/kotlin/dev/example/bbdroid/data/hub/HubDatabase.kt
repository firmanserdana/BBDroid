package dev.example.bbdroid.data.hub

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [HubItem::class], version = 3, exportSchema = false)
abstract class HubDatabase : RoomDatabase() {
    abstract fun dao(): HubDao

    companion object {
        /** v2: full body, account and conversation thread for the in-Hub reader. Keeps existing items. */
        /** v3: mailbox items (IMAP/Gmail) stored alongside notifications. */
        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE hub_items ADD COLUMN `meta` TEXT NOT NULL DEFAULT ''")
            }
        }
        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                listOf("body", "account", "thread").forEach {
                    db.execSQL("ALTER TABLE hub_items ADD COLUMN `$it` TEXT NOT NULL DEFAULT ''")
                }
            }
        }

        @Volatile private var instance: HubDatabase? = null
        fun get(context: Context): HubDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HubDatabase::class.java, "hub.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build().also { instance = it }
        }
    }
}
