package com.ecosystemku.assistant.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SkillDao {
    @Query("SELECT * FROM skills ORDER BY sourceType ASC, title COLLATE NOCASE ASC")
    fun observeAllSkills(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skill_reference_chunks ORDER BY skillId ASC, fileName ASC, chunkIndex ASC")
    fun observeAllReferenceChunks(): Flow<List<SkillReferenceChunkEntity>>

    @Query("SELECT * FROM skills ORDER BY sourceType ASC, title COLLATE NOCASE ASC")
    suspend fun getAllSkills(): List<SkillEntity>

    @Query("SELECT * FROM skills WHERE enabled = 1")
    suspend fun getEnabledSkills(): List<SkillEntity>

    @Query("SELECT * FROM skills WHERE id = :id LIMIT 1")
    suspend fun getSkillById(id: String): SkillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkill(skill: SkillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkills(skills: List<SkillEntity>)

    @Query("UPDATE skills SET enabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setSkillEnabled(id: String, enabled: Boolean, updatedAt: Long)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteSkillById(id: String)

    @Query("DELETE FROM skills WHERE sourceType = :sourceType")
    suspend fun deleteAllSkillsBySource(sourceType: String)

    @Query("SELECT * FROM skill_reference_chunks WHERE skillId = :skillId ORDER BY fileName ASC, chunkIndex ASC")
    suspend fun getChunksForSkill(skillId: String): List<SkillReferenceChunkEntity>

    @Query("SELECT * FROM skill_reference_chunks WHERE skillId IN (:skillIds) ORDER BY fileName ASC, chunkIndex ASC")
    suspend fun getChunksForSkills(skillIds: List<String>): List<SkillReferenceChunkEntity>

    @Query("SELECT * FROM skill_reference_chunks WHERE skillId = :skillId AND sourceOrigin = :origin ORDER BY fileName ASC, chunkIndex ASC")
    suspend fun getChunksBySkillAndOrigin(skillId: String, origin: String): List<SkillReferenceChunkEntity>

    @Query("SELECT * FROM skill_reference_chunks")
    suspend fun getAllChunks(): List<SkillReferenceChunkEntity>

    @Query("SELECT COUNT(*) FROM skill_reference_chunks WHERE skillId IN (:skillIds)")
    suspend fun countChunksForSkills(skillIds: List<String>): Int

    @Query("SELECT COUNT(*) FROM skill_reference_chunks WHERE skillId = :skillId AND sourceOrigin = :origin")
    suspend fun countChunksForSkillByOrigin(skillId: String, origin: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<SkillReferenceChunkEntity>)

    @Query("DELETE FROM skill_reference_chunks WHERE skillId = :skillId AND fileName = :fileName AND sourceOrigin = :sourceOrigin")
    suspend fun deleteFileChunks(skillId: String, fileName: String, sourceOrigin: String)

    @Query("DELETE FROM skill_reference_chunks WHERE skillId = :skillId AND sourceOrigin = :sourceOrigin")
    suspend fun deleteChunksBySkillAndOrigin(skillId: String, sourceOrigin: String)

    @Query("DELETE FROM skill_reference_chunks WHERE skillId = :skillId")
    suspend fun deleteAllChunksForSkill(skillId: String)

    @Query("DELETE FROM skill_reference_chunks WHERE sourceOrigin = :sourceOrigin")
    suspend fun deleteAllChunksByOrigin(sourceOrigin: String)

    @Transaction
    suspend fun replaceFileChunks(
        skillId: String,
        fileName: String,
        sourceOrigin: String,
        chunks: List<SkillReferenceChunkEntity>
    ) {
        deleteFileChunks(skillId, fileName, sourceOrigin)
        if (chunks.isNotEmpty()) {
            insertChunks(chunks)
        }
    }

    @Query(
        """
        SELECT skill_reference_chunks.* FROM skill_reference_chunks
        JOIN skill_reference_fts ON skill_reference_chunks.rowid = skill_reference_fts.rowid
        WHERE skill_reference_fts MATCH :matchQuery
        LIMIT :limit
        """
    )
    suspend fun searchReferenceChunksFts(matchQuery: String, limit: Int = 50): List<SkillReferenceChunkEntity>

    @Query("UPDATE skill_reference_chunks SET skillId = :newSkillId WHERE skillId = :oldSkillId AND sourceOrigin = :origin")
    suspend fun rekeyChunksByOrigin(oldSkillId: String, newSkillId: String, origin: String)

    @Transaction
    suspend fun rekeyExternalSkill(oldSkillId: String, newSkill: SkillEntity) {
        upsertSkill(newSkill)
        rekeyChunksByOrigin(oldSkillId, newSkill.id, SkillReferenceOrigin.EXTERNAL_SAF)
        val old = getSkillById(oldSkillId)
        if (old != null && old.sourceType == SkillSourceType.EXTERNAL_SAF) {
            deleteSkillById(oldSkillId)
        }
    }
}
