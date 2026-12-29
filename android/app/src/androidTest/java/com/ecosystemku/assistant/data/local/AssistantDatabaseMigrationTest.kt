package com.ecosystemku.assistant.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class AssistantDatabaseMigrationTest {

    private companion object {
        const val TEST_DB = "assistant_migration_test.db"
        val EXPECTED_V23_INDEXES = listOf(
            "index_cuci_transactions_bookId_date_createdAt",
            "index_cuci_transactions_bookId_accountId_date",
            "index_cuci_transactions_bookId_categoryId",
            "index_cuci_transactions_transferPair",
            "index_cuci_transactions_accountId",
            "index_cuci_master_budgets_bookId_year_month",
            "index_dailyos_todos_done_deadline_sortOrder",
            "index_kronik_entries_isArchived_date",
            "index_kronik_entries_isArchived_pinned_date",
            "index_linkku_links_isPrivate_ts",
            "index_ideku_ideas_type_status",
            "index_content_items_scheduledDate_status",
            "index_content_items_updatedAt"
        )
        val EXPECTED_FTS4_TABLES = listOf(
            "kronik_fts",
            "ideku_fts",
            "chat_messages_fts",
            "kg_nodes_fts",
            "user_memories_fts",
            "skill_reference_fts"
        )
        val EXPECTED_V24_INDEXES = listOf(
            "index_cuci_transactions_bookId_date_createdAt",
            "index_cuci_transactions_bookId_accountId_date",
            "index_cuci_transactions_bookId_categoryId",
            "index_cuci_transactions_transferPair",
            "index_cuci_transactions_accountId",
            "index_cuci_master_budgets_bookId_year_month",
            "index_dailyos_todos_done_deadline_sortOrder",
            "index_kronik_entries_isArchived_date",
            "index_kronik_entries_isArchived_pinned_date",
            "index_linkku_links_isPrivate_ts",
            "index_ideku_ideas_type_status"
        )
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AssistantDatabase::class.java
    )

    private fun createLegacyV1OpenHelper(dbName: String): SupportSQLiteOpenHelper {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(dbName)
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `role` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `expressionTag` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT INTO `chat_messages` (`role`, `content`, `createdAt`) VALUES ('user', 'Halo Rem v1', 1700000000000)"
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
    }

    private fun querySqliteMasterNames(db: SupportSQLiteDatabase, type: String): Set<String> {
        val names = mutableSetOf<String>()
        db.query("SELECT `name` FROM `sqlite_master` WHERE `type` = '$type'").use { c ->
            while (c.moveToNext()) {
                names.add(c.getString(0))
            }
        }
        return names
    }

    @Test
    @Throws(IOException::class)
    fun createV24AndVerifyFts4TriggersAndMaxTodoSortOrder() = runBlocking {
        helper.createDatabase(TEST_DB, 24).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, AssistantDatabase::class.java, TEST_DB)
            .addMigrations(*AssistantDatabase.ALL_MIGRATIONS)
            .build()

        try {
            val sessionId = db.chatDao().insertSession(
                ChatSessionEntity(title = "Uji Migrasi")
            )
            db.chatDao().insert(
                ChatMessageEntity(
                    sessionId = sessionId,
                    role = "user",
                    content = "Catatan pengeluaran kopi tubruk"
                )
            )
            db.kronikDao().upsert(
                KronikEntryEntity(
                    id = "kronik_1",
                    date = "2026-12-13",
                    title = "Refleksi Pagi",
                    content = "Belajar optimasi database Room"
                )
            )
            db.idekuDao().upsert(
                IdekuIdeaEntity(
                    id = 10L,
                    type = "Idea",
                    title = "Asisten Suara Offline",
                    notes = "Pakai Piper lokal"
                )
            )

            assertEquals(1, db.chatDao().searchFts("tubruk").size)
            assertEquals(1, db.kronikDao().searchFtsVisible("optimasi").size)
            assertEquals(1, db.idekuDao().searchFts("Piper").size)

            assertEquals(-1, db.dailyOsDao().getMaxTodoSortOrder())
            db.dailyOsDao().upsertTodo(DailyOsTodoEntity(id = "todo_1", title = "Pertama", sortOrder = 5))
            db.dailyOsDao().upsertTodo(DailyOsTodoEntity(id = "todo_2", title = "Kedua", sortOrder = 2))
            assertEquals(5, db.dailyOsDao().getMaxTodoSortOrder())
        } finally {
            db.close()
            context.deleteDatabase(TEST_DB)
        }
    }

    @Test
    fun migrateV22ToV23CreatesAll13SecondaryIndexes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "assistant_v22_to_v23_test.db"
        val openHelper = createLegacyV1OpenHelper(dbName)

        try {
            val rawDb = openHelper.writableDatabase
            AssistantDatabase.ALL_MIGRATIONS
                .filter { it.endVersion <= 22 }
                .forEach { migration -> migration.migrate(rawDb) }

            val indexesBefore = querySqliteMasterNames(rawDb, "index")
            EXPECTED_V23_INDEXES.forEach { indexName ->
                assertTrue("Unexpected index before v22->v23: $indexName", indexName !in indexesBefore)
            }

            val migration22To23 = AssistantDatabase.ALL_MIGRATIONS.first {
                it.startVersion == 22 && it.endVersion == 23
            }
            migration22To23.migrate(rawDb)

            val indexesAfter = querySqliteMasterNames(rawDb, "index")
            EXPECTED_V23_INDEXES.forEach { indexName ->
                assertTrue("Missing index after v22->v23: $indexName", indexName in indexesAfter)
            }
        } finally {
            openHelper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun runAllMigrationsFromV1ToV24PreservesLegacyChatDataAndDropsKontenKu() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val legacyDbName = "assistant_v1_to_v24_test.db"
        val openHelper = createLegacyV1OpenHelper(legacyDbName)

        try {
            val rawDb = openHelper.writableDatabase
            AssistantDatabase.ALL_MIGRATIONS.forEach { migration ->
                migration.migrate(rawDb)
            }
            rawDb.query("SELECT COUNT(*) FROM `chat_messages` WHERE `sessionId` = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }

            val tables = querySqliteMasterNames(rawDb, "table")
            EXPECTED_FTS4_TABLES.forEach { ftsTable ->
                assertTrue("Expected FTS4 table $ftsTable after v1..v24 migrations", ftsTable in tables)
            }
            assertTrue("content_items" !in tables)
            assertTrue("content_hooks" !in tables)
            assertTrue("content_profiles" !in tables)
            assertTrue("content_items_fts" !in tables)

            rawDb.query(
                "SELECT COUNT(*) FROM `sqlite_master` WHERE `type` = 'trigger' AND `name` LIKE 'room_fts_content_sync_%'"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(24, c.getInt(0))
            }

            val indexes = querySqliteMasterNames(rawDb, "index")
            EXPECTED_V24_INDEXES.forEach { indexName ->
                assertTrue("Expected index $indexName after v1..v24 migrations", indexName in indexes)
            }
            assertTrue("index_content_items_scheduledDate_status" !in indexes)
            assertTrue("index_content_items_updatedAt" !in indexes)
        } finally {
            openHelper.close()
            context.deleteDatabase(legacyDbName)
        }
    }
}
