package com.ecosystemku.assistant.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface KontenKuDao {
    @Query("SELECT * FROM content_profiles ORDER BY id ASC LIMIT 1")
    fun observeProfile(): Flow<ContentProfileEntity?>

    @Query("SELECT * FROM content_profiles ORDER BY id ASC LIMIT 1")
    suspend fun getProfileOnce(): ContentProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: ContentProfileEntity)

    @Query("DELETE FROM content_profiles")
    suspend fun deleteAllProfiles()

    @Query("SELECT * FROM content_items ORDER BY updatedAt DESC, id DESC")
    fun observeItems(): Flow<List<ContentItemEntity>>

    @Query("SELECT * FROM content_items ORDER BY updatedAt DESC, id DESC")
    suspend fun getAllItemsOnce(): List<ContentItemEntity>

    @Query("SELECT * FROM content_items WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: Long): ContentItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: ContentItemEntity): Long

    @Update
    suspend fun updateItem(item: ContentItemEntity)

    @Query("DELETE FROM content_items WHERE id = :id")
    suspend fun deleteItemById(id: Long)

    @Query("DELETE FROM content_items")
    suspend fun deleteAllItems()

    @Query(
        """
        SELECT content_items.* FROM content_items
        JOIN content_items_fts ON content_items.rowid = content_items_fts.rowid
        WHERE content_items_fts MATCH :ftsQuery
        LIMIT :limit
        """
    )
    suspend fun searchItemsFts(ftsQuery: String, limit: Int = 25): List<ContentItemEntity>

    @Query("SELECT * FROM content_hooks ORDER BY createdAt DESC, id DESC")
    fun observeHooks(): Flow<List<ContentHookEntity>>

    @Query("SELECT * FROM content_hooks ORDER BY createdAt DESC, id DESC")
    suspend fun getAllHooksOnce(): List<ContentHookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHook(hook: ContentHookEntity): Long

    @Query("DELETE FROM content_hooks WHERE id = :id")
    suspend fun deleteHookById(id: Long)

    @Query("DELETE FROM content_hooks")
    suspend fun deleteAllHooks()
}
