package com.ecosystemku.assistant.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM (SELECT * FROM chat_messages ORDER BY createdAt DESC, id DESC LIMIT :limit) ORDER BY createdAt ASC, id ASC")
    fun observeRecent(limit: Int): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM (SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt DESC, id DESC LIMIT :limit) ORDER BY createdAt ASC, id ASC")
    fun observeRecentBySession(sessionId: Long, limit: Int): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC, id ASC")
    suspend fun getAll(): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, id ASC")
    suspend fun getBySessionAsc(sessionId: Long): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages ORDER BY createdAt DESC, id DESC LIMIT :limit")
    suspend fun getRecentDesc(limit: Int): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt DESC, id DESC LIMIT :limit")
    suspend fun getRecentBySessionDesc(sessionId: Long, limit: Int): List<ChatMessageEntity>

    @Query(
        """
        SELECT chat_messages.* FROM chat_messages
        JOIN chat_messages_fts ON chat_messages.rowid = chat_messages_fts.rowid
        WHERE chat_messages_fts MATCH :matchQuery
        ORDER BY chat_messages.createdAt DESC
        LIMIT :limit
        """
    )
    suspend fun searchFts(matchQuery: String, limit: Int = 40): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE id = :id LIMIT 1")
    suspend fun getMessageById(id: Long): ChatMessageEntity?

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId AND role = :role ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun getLatestBySessionAndRole(sessionId: Long, role: String): ChatMessageEntity?

    @Query("SELECT contextTraceJson FROM chat_messages WHERE sessionId = :sessionId AND role = :role AND id != :excludeId ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun getLatestContextTraceBySessionAndRoleExcludingId(sessionId: Long, role: String, excludeId: Long): String?

    @Query("SELECT createdAt FROM chat_messages WHERE sessionId = :sessionId AND role = :role AND id != :excludeId ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun getLatestCreatedAtBySessionAndRoleExcludingId(sessionId: Long, role: String, excludeId: Long): Long?

    @Query("SELECT createdAt FROM chat_messages WHERE role = :role AND id != :excludeId ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun getLatestCreatedAtByRoleExcludingId(role: String, excludeId: Long): Long?

    @Query("SELECT MAX(createdAt) FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun getLatestCreatedAtBySession(sessionId: Long): Long?

    @Query("SELECT COUNT(*) FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun countBySession(sessionId: Long): Int

    @Query("SELECT COUNT(*) FROM chat_messages WHERE sessionId = :sessionId AND role = :role")
    suspend fun countBySessionAndRole(sessionId: Long, role: String): Int

    @Query("SELECT COUNT(*) FROM chat_messages WHERE role = :role")
    suspend fun countByRole(role: String): Int

    @Query("SELECT MIN(createdAt) FROM chat_messages WHERE role = :role")
    suspend fun getEarliestCreatedAtByRole(role: String): Long?

    @Query("SELECT attachmentsJson FROM chat_messages WHERE sessionId = :sessionId AND attachmentsJson IS NOT NULL AND attachmentsJson != '' ORDER BY createdAt DESC, id DESC")
    suspend fun getSessionAttachmentsJsonDesc(sessionId: Long): List<String>

    @Query("SELECT attachmentsJson FROM chat_messages WHERE attachmentsJson IS NOT NULL AND attachmentsJson != ''")
    suspend fun getAllAttachmentsJson(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<ChatMessageEntity>)

    @Query("UPDATE chat_messages SET choicesJson = :choicesJson WHERE id = :id")
    suspend fun updateChoicesJson(id: Long, choicesJson: String?)

    @Query("UPDATE chat_messages SET content = :content WHERE id = :id")
    suspend fun updateContent(id: Long, content: String)

    @Query("UPDATE chat_messages SET contextTraceJson = :contextTraceJson WHERE id = :id")
    suspend fun updateContextTraceJson(id: Long, contextTraceJson: String?)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun deleteBySession(sessionId: Long)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()

    // ── Chat Sessions ────────────────────────────────────────────────────
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC, id DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC, id DESC")
    suspend fun getAllSessions(): List<ChatSessionEntity>

    @Query("SELECT * FROM chat_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Long): ChatSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<ChatSessionEntity>)

    @Query("UPDATE chat_sessions SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSession(id: Long, title: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchSession(id: Long, updatedAt: Long)

    @Query("UPDATE chat_sessions SET rollingSummary = :rollingSummary, summarizedCount = :summarizedCount WHERE id = :id")
    suspend fun updateRollingSummary(id: Long, rollingSummary: String?, summarizedCount: Int)

    @Query("UPDATE chat_sessions SET activeSkillIdsJson = :activeSkillIdsJson WHERE id = :id")
    suspend fun updateActiveSkills(id: Long, activeSkillIdsJson: String)

    @Query("DELETE FROM chat_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)

    @Query("DELETE FROM chat_sessions")
    suspend fun clearAllSessions()
}
