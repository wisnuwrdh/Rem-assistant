package com.ecosystemku.assistant.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class KronikDateMetaRow(
    val date: String,
    val createdAt: String
)

@Dao
interface KronikDao {
    @Query("SELECT date, createdAt FROM kronik_entries WHERE isArchived = 0 ORDER BY date DESC")
    fun observeVisibleDateMeta(): Flow<List<KronikDateMetaRow>>

    @Query("SELECT * FROM kronik_entries WHERE isArchived = 0 AND date >= :minDate ORDER BY date DESC, updatedAt DESC")
    fun observeVisibleEntriesFromDate(minDate: String): Flow<List<KronikEntryEntity>>

    @Query(
        """
        SELECT * FROM kronik_entries
        WHERE isArchived = 0
        ORDER BY pinned DESC, date DESC, updatedAt DESC
        """
    )
    fun observeVisibleEntries(): Flow<List<KronikEntryEntity>>

    @Query(
        """
        SELECT * FROM kronik_entries
        WHERE isArchived = 0
        ORDER BY pinned DESC, date DESC, updatedAt DESC
        LIMIT :limit
        """
    )
    suspend fun getVisibleEntries(limit: Int = 20): List<KronikEntryEntity>

    @Query("SELECT COUNT(*) FROM kronik_entries WHERE isArchived = 0")
    suspend fun countVisible(): Int

    @Query("SELECT * FROM kronik_entries ORDER BY pinned DESC, date DESC, updatedAt DESC")
    suspend fun getAllEntries(): List<KronikEntryEntity>

    @Query(
        """
        SELECT kronik_entries.* FROM kronik_entries
        JOIN kronik_fts ON kronik_entries.rowid = kronik_fts.rowid
        WHERE kronik_entries.isArchived = 0 AND kronik_fts MATCH :matchQuery
        LIMIT :limit
        """
    )
    suspend fun searchFtsVisible(matchQuery: String, limit: Int = 40): List<KronikEntryEntity>

    @Query("SELECT * FROM kronik_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): KronikEntryEntity?

    @Query("SELECT * FROM kronik_entries WHERE date = :date AND isArchived = 0 ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getByDate(date: String): KronikEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: KronikEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<KronikEntryEntity>)

    @Query("UPDATE kronik_entries SET isArchived = 1, archivedAt = :archivedAt, updatedAt = :updatedAt WHERE id = :id")
    suspend fun archiveById(id: String, archivedAt: String, updatedAt: String)

    @Query("DELETE FROM kronik_entries WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM kronik_entries")
    suspend fun clearAll()
}
