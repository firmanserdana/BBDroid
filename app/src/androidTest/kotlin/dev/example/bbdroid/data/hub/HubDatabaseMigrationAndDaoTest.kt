package dev.example.bbdroid.data.hub

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HubDatabaseMigrationAndDaoTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val createdDbs = mutableListOf<String>()

    private fun newDbName(prefix: String): String = "$prefix-${System.nanoTime()}.db".also { createdDbs += it }

    @After
    fun cleanup() {
        createdDbs.forEach { context.deleteDatabase(it) }
    }

    @Test
    fun migrateFromV1ThroughV4PreservesItemsAndValidatesSchema() = runBlocking {
        val dbName = newDbName("hub-migrate")
        // Create authentic v1 schema (pre-body/account/thread/meta, pre-mail_html/outbox).
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hub_items` (" +
                        "`key` TEXT NOT NULL, `packageName` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, `postedAt` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                        "`unread` INTEGER NOT NULL, `active` INTEGER NOT NULL, PRIMARY KEY(`key`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hub_items_postedAt` ON `hub_items` (`postedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hub_items_packageName` ON `hub_items` (`packageName`)")
                db.execSQL(
                    "INSERT INTO `hub_items` (`key`, `packageName`, `title`, `text`, `postedAt`, `kind`, `unread`, `active`) " +
                        "VALUES ('v1-k1', 'com.example.msg', 'Alice', 'Hello from v1', 123456, 'MESSAGES', 1, 1)",
                )
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        FrameworkSQLiteOpenHelperFactory()
            .create(SupportSQLiteOpenHelper.Configuration.builder(context).name(dbName).callback(callback).build())
            .use { it.writableDatabase }

        val roomDb = Room.databaseBuilder(context, HubDatabase::class.java, dbName)
            .addMigrations(HubDatabase.MIGRATION_1_2, HubDatabase.MIGRATION_2_3, HubDatabase.MIGRATION_3_4)
            .build()
        try {
            val dao = roomDb.dao()
            val migrated = dao.get("v1-k1")
            assertNotNull(migrated)
            assertEquals("Alice", migrated!!.title)
            assertEquals("Hello from v1", migrated.text)
            assertEquals("", migrated.body)
            assertEquals("", migrated.account)
            assertEquals("", migrated.thread)
            assertEquals("", migrated.meta)

            // Verify new v4 tables work cleanly post-migration.
            dao.upsertHtml(MailHtml("v1-k1", "<p>ok</p>"))
            assertEquals("<p>ok</p>", dao.html("v1-k1"))
            val id = dao.queue(OutboxEntry(accountId = "acct1", payload = "{}"))
            assertTrue(id > 0)
            assertEquals(1, dao.outbox().size)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun daoCrudAndRetentionRules() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, HubDatabase::class.java).build()
        try {
            val dao = db.dao()
            val oldNotif = HubItem("n-old", "com.example.chat", "Bob", "old", postedAt = 100L, kind = "MESSAGES", unread = true)
            val newNotif = HubItem("n-new", "com.example.chat", "Bob", "new", postedAt = 9_000L, kind = "MESSAGES", unread = true)
            val oldMail = HubItem("mail:a1:1", "mail:a1", "Carol", "mail", postedAt = 50L, kind = "MAIL", unread = true)

            dao.upsert(oldNotif)
            dao.upsert(newNotif)
            dao.upsert(oldMail)
            dao.upsertHtml(MailHtml("mail:a1:1", "<b>mail</b>"))

            // Retention trims old notifications only, never mailbox items.
            dao.deleteOlderThan(before = 5_000L)
            assertNull(dao.get("n-old"))
            assertNotNull(dao.get("n-new"))
            assertNotNull(dao.get("mail:a1:1"))

            // Unread/read state.
            assertEquals(1, dao.unreadMail().size)
            dao.markAllRead()
            assertEquals(0, dao.unreadMail().size)
            dao.setUnread("n-new", true)
            assertTrue(dao.get("n-new")!!.unread)

            // Delete removes both hub_item and linked mail_html.
            dao.deleteByPackage("mail:a1")
            assertNull(dao.get("mail:a1:1"))
            assertNull(dao.html("mail:a1:1"))

            // Outbox lifecycle.
            val oid = dao.queue(OutboxEntry(accountId = "a1", payload = "{\"to\":\"x@y.z\"}"))
            assertEquals(1, dao.outboxCount().first())
            dao.failed(oid, "!bad address")
            val failed = dao.outbox().single()
            assertEquals(1, failed.attempts)
            assertEquals("!bad address", failed.lastError)
            dao.unqueue(oid)
            assertEquals(0, dao.outboxCount().first())
        } finally {
            db.close()
        }
    }
}
