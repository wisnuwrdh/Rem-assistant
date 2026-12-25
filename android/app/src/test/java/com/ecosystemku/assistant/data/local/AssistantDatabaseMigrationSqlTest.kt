package com.ecosystemku.assistant.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class AssistantDatabaseMigrationSqlTest {

    private val expectedEntityIndexes: List<Pair<String, List<String>>> = listOf(
        "cuci_transactions" to listOf("bookId", "date", "createdAt"),
        "cuci_transactions" to listOf("bookId", "accountId", "date"),
        "cuci_transactions" to listOf("bookId", "categoryId"),
        "cuci_transactions" to listOf("transferPair"),
        "cuci_transactions" to listOf("accountId"),
        "cuci_master_budgets" to listOf("bookId", "year", "month"),
        "dailyos_todos" to listOf("done", "deadline", "sortOrder"),
        "kronik_entries" to listOf("isArchived", "date"),
        "kronik_entries" to listOf("isArchived", "pinned", "date"),
        "linkku_links" to listOf("isPrivate", "ts"),
        "ideku_ideas" to listOf("type", "status"),
        "content_items" to listOf("scheduledDate", "status"),
        "content_items" to listOf("updatedAt")
    )

    private fun roomDefaultIndexName(tableName: String, columns: List<String>): String =
        "index_${tableName}_${columns.joinToString("_")}"

    private fun roomDefaultCreateIndexSql(tableName: String, columns: List<String>): String {
        val indexName = roomDefaultIndexName(tableName, columns)
        val quotedColumns = columns.joinToString(", ") { "`$it`" }
        return "CREATE INDEX IF NOT EXISTS `$indexName` ON `$tableName` ($quotedColumns)"
    }

    @Test
    fun migration22To23StatementsMatchEntityIndexAnnotations() {
        val sqls = AssistantDatabase.MIGRATION_22_23_INDEX_SQL
        assertEquals(13, sqls.size)
        assertTrue(sqls.all { it.startsWith("CREATE INDEX IF NOT EXISTS ") })
        assertTrue(sqls.any { it.contains("`index_cuci_transactions_bookId_date_createdAt`") })
        assertTrue(sqls.any { it.contains("`index_cuci_transactions_bookId_accountId_date`") })
        assertTrue(sqls.any { it.contains("`index_cuci_transactions_bookId_categoryId`") })
        assertTrue(sqls.any { it.contains("`index_cuci_transactions_transferPair`") })
        assertTrue(sqls.any { it.contains("`index_cuci_transactions_accountId`") })
        assertTrue(sqls.any { it.contains("`index_cuci_master_budgets_bookId_year_month`") })
        assertTrue(sqls.any { it.contains("`index_dailyos_todos_done_deadline_sortOrder`") })
        assertTrue(sqls.any { it.contains("`index_kronik_entries_isArchived_date`") })
        assertTrue(sqls.any { it.contains("`index_kronik_entries_isArchived_pinned_date`") })
        assertTrue(sqls.any { it.contains("`index_linkku_links_isPrivate_ts`") })
        assertTrue(sqls.any { it.contains("`index_ideku_ideas_type_status`") })
        assertTrue(sqls.any { it.contains("`index_content_items_scheduledDate_status`") })
        assertTrue(sqls.any { it.contains("`index_content_items_updatedAt`") })
        assertEquals(22, AssistantDatabase.ALL_MIGRATIONS.size)
        assertEquals(22, AssistantDatabase.ALL_MIGRATIONS.last().startVersion)
        assertEquals(23, AssistantDatabase.ALL_MIGRATIONS.last().endVersion)
    }

    @Test
    fun migration22To23UsesExactRoomDefaultSqlAndUniqueNames() {
        val expectedSqls = expectedEntityIndexes.map { (table, cols) ->
            roomDefaultCreateIndexSql(table, cols)
        }
        val expectedNames = expectedEntityIndexes.map { (table, cols) ->
            roomDefaultIndexName(table, cols)
        }
        assertEquals(expectedNames.size, expectedNames.toSet().size)
        assertEquals(expectedSqls, AssistantDatabase.MIGRATION_22_23_INDEX_SQL)
    }

    @Test
    fun allMigrationsFormContiguousChainAndMigration22To23ExecutesAllIndexSql() {
        val migrations = AssistantDatabase.ALL_MIGRATIONS
        assertEquals(22, migrations.size)
        migrations.forEachIndexed { idx, migration ->
            assertEquals(idx + 1, migration.startVersion)
            assertEquals(idx + 2, migration.endVersion)
        }

        val executedSql = mutableListOf<String>()
        val recordingDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL") {
                val sql = args?.singleOrNull() as? String
                if (sql != null) {
                    executedSql.add(sql)
                }
            }
            null
        } as SupportSQLiteDatabase

        migrations.last().migrate(recordingDb)
        assertEquals(AssistantDatabase.MIGRATION_22_23_INDEX_SQL, executedSql)
    }
}
