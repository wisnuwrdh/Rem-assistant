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
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AssistantDatabase::class.java
    )

    @Test
    @Throws(IOException::class)
    fun createV22AndVerifyFts4Triggers() = runBlocking {
        helper.createDatabase(TEST_DB, 22).close()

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
            db.kontenKuDao().upsertItem(
                ContentItemEntity(
                    title = "Tips Hemat Kopi",
                    pillar = "Finansial",
                    hook = "Stop jajan impulsif",
                    body = "Catat setiap pengeluaran",
                    learningNote = "Hook pendek lebih menarik"
                )
            )

            assertEquals(1, db.chatDao().searchFts("tubruk").size)
            assertEquals(1, db.kronikDao().searchFtsVisible("optimasi").size)
            assertEquals(1, db.idekuDao().searchFts("Piper").size)
            assertEquals(1, db.kontenKuDao().searchItemsFts("impulsif").size)
        } finally {
            db.close()
            context.deleteDatabase(TEST_DB)
        }
    }

    @Test
    fun runAllMigrationsFromV1ToV22PreservesLegacyChatData() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val legacyDbName = "assistant_v1_to_v22_test.db"
        context.deleteDatabase(legacyDbName)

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

        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(legacyDbName)
                .callback(callback)
                .build()
        )

        try {
            val rawDb = openHelper.writableDatabase
            AssistantDatabase.ALL_MIGRATIONS.forEach { migration ->
                migration.migrate(rawDb)
            }
            rawDb.query("SELECT COUNT(*) FROM `chat_messages` WHERE `sessionId` = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
            rawDb.query("SELECT `name` FROM `sqlite_master` WHERE `type` = 'table' AND `name` = 'content_items_fts'").use { c ->
                assertTrue("Expected FTS4 content_items_fts after v1..v22 migrations", c.moveToFirst())
            }
        } finally {
            openHelper.close()
            context.deleteDatabase(legacyDbName)
        }
    }
}
