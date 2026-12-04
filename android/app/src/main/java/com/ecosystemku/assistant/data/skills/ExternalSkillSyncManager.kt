package com.ecosystemku.assistant.data.skills

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import com.ecosystemku.assistant.data.local.SkillDao
import com.ecosystemku.assistant.data.local.SkillEntity
import com.ecosystemku.assistant.data.local.SkillJsonListCodec
import com.ecosystemku.assistant.data.local.SkillReferenceChunkEntity
import com.ecosystemku.assistant.data.local.SkillReferenceOrigin
import com.ecosystemku.assistant.data.local.SkillSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class ExternalSyncSummary(
    val ok: Boolean,
    val syncedSkills: Int,
    val indexedFiles: Int,
    val indexedChunks: Int,
    val message: String,
    val syncedAtMs: Long
)

enum class RemovedExternalAction {
    PROMOTE_TO_INTERNAL,
    DELETE
}

object ExternalSkillSlugResolver {
    fun resolveSlug(folderName: String, occupiedByBuiltinOrInternal: Set<String>): String {
        val base = SkillMarkdownParser.slugify(folderName)
        if (base !in occupiedByBuiltinOrInternal) return base
        var candidate = "ext-$base"
        var idx = 2
        while (candidate in occupiedByBuiltinOrInternal) {
            candidate = "ext-$base-$idx"
            idx++
        }
        return candidate
    }

    fun decideRemovedExternalAction(skill: SkillEntity, internalChunkCount: Int): RemovedExternalAction {
        return if (internalChunkCount > 0) {
            RemovedExternalAction.PROMOTE_TO_INTERNAL
        } else {
            RemovedExternalAction.DELETE
        }
    }

    fun needsReindex(
        existingHash: String?,
        existingModifiedAt: Long?,
        incomingHash: String,
        incomingModifiedAt: Long
    ): Boolean {
        if (existingHash.isNullOrBlank()) return true
        if (existingHash != incomingHash) return true
        return existingModifiedAt != null && incomingModifiedAt > 0L && existingModifiedAt != incomingModifiedAt
    }
}

class ExternalSkillSyncManager(
    context: Context,
    private val prefs: SharedPreferences,
    private val skillDao: SkillDao
) {
    private val appContext = context.applicationContext

    private data class SafEntry(
        val documentId: String,
        val displayName: String,
        val isDirectory: Boolean,
        val lastModified: Long
    )

    fun getLinkedTreeUri(): Uri? {
        val raw = prefs.getString(PREF_TREE_URI, null)?.trim().orEmpty()
        return if (raw.isNotEmpty()) runCatching { Uri.parse(raw) }.getOrNull() else null
    }

    fun getLinkedFolderDisplayName(): String? {
        val saved = prefs.getString(PREF_TREE_LABEL, null)?.trim()
        if (!saved.isNullOrEmpty()) return saved
        return getLinkedTreeUri()?.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Folder Terhubung" }
    }

    fun getLastSyncTimestamp(): Long = prefs.getLong(PREF_LAST_SYNC_AT, 0L)

    fun getLastSyncStatus(): String = prefs.getString(PREF_LAST_SYNC_STATUS, "") ?: ""

    suspend fun linkAndSyncFolder(treeUri: Uri): ExternalSyncSummary = withContext(Dispatchers.IO) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val label = resolveTreeLabel(treeUri)
        prefs.edit()
            .putString(PREF_TREE_URI, treeUri.toString())
            .putString(PREF_TREE_LABEL, label)
            .apply()
        syncTree(treeUri)
    }

    suspend fun unlinkFolder(): ExternalSyncSummary = withContext(Dispatchers.IO) {
        prefs.edit()
            .remove(PREF_TREE_URI)
            .remove(PREF_TREE_LABEL)
            .remove(PREF_LAST_SYNC_AT)
            .putString(PREF_LAST_SYNC_STATUS, "Folder eksternal diputuskan")
            .apply()

        val allSkills = skillDao.getAllSkills()
        allSkills.filter { it.sourceType == SkillSourceType.EXTERNAL_SAF }.forEach { extSkill ->
            reconcileRemovedExternalSkill(extSkill)
        }
        ExternalSyncSummary(
            ok = true,
            syncedSkills = 0,
            indexedFiles = 0,
            indexedChunks = 0,
            message = "Folder eksternal diputuskan",
            syncedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun syncIfConfigured(
        force: Boolean = false,
        minIntervalMs: Long = 30_000L
    ): ExternalSyncSummary? = withContext(Dispatchers.IO) {
        val uri = getLinkedTreeUri() ?: return@withContext null
        val now = System.currentTimeMillis()
        val last = getLastSyncTimestamp()
        if (!force && last > 0L && (now - last) < minIntervalMs) {
            return@withContext null
        }
        syncTree(uri)
    }

    private suspend fun syncTree(treeUri: Uri): ExternalSyncSummary {
        val now = System.currentTimeMillis()
        return try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootChildren = queryChildren(treeUri, rootDocId).filter { it.isDirectory }
            val existingAll = skillDao.getAllSkills()
            val occupiedSlugs = existingAll
                .filter { it.sourceType == SkillSourceType.BUILTIN || it.sourceType == SkillSourceType.INTERNAL }
                .map { it.id }
                .toMutableSet()
            val existingById = existingAll.associateBy { it.id }

            val activeExternalIds = mutableSetOf<String>()
            var totalFiles = 0
            var totalChunks = 0

            rootChildren.forEach { folder ->
                val folderEntries = queryChildren(treeUri, folder.documentId)
                val skillMdEntry = folderEntries.firstOrNull {
                    !it.isDirectory && it.displayName.equals("SKILL.md", ignoreCase = true)
                } ?: return@forEach

                val skillId = ExternalSkillSlugResolver.resolveSlug(folder.displayName, occupiedSlugs)
                occupiedSlugs.add(skillId)
                activeExternalIds.add(skillId)

                val existingSkill = existingById[skillId]
                val rawSkill = readDocumentText(treeUri, skillMdEntry.documentId)
                if (rawSkill != null) {
                    val hash = SkillFileStore.sha256(rawSkill)
                    val needsSkillUpdate = existingSkill == null ||
                        existingSkill.sourceType != SkillSourceType.EXTERNAL_SAF ||
                        existingSkill.contentHash != hash ||
                        existingSkill.externalTreeUri != treeUri.toString()

                    if (needsSkillUpdate) {
                        val parsed = SkillMarkdownParser.parse(rawSkill, fallbackSlug = skillId)
                        skillDao.upsertSkill(
                            SkillEntity(
                                id = skillId,
                                title = parsed.name.ifBlank { folder.displayName },
                                description = parsed.description,
                                sourceType = SkillSourceType.EXTERNAL_SAF,
                                enabled = existingSkill?.enabled ?: true,
                                isExclusive = false,
                                triggersJson = SkillJsonListCodec.encode(parsed.triggers),
                                modulesJson = SkillJsonListCodec.encode(parsed.modules),
                                body = parsed.body,
                                rawMarkdown = rawSkill,
                                externalTreeUri = treeUri.toString(),
                                contentHash = hash,
                                updatedAt = now
                            )
                        )
                    }
                }

                // Sync references/*.md inside folder
                val refsDir = folderEntries.firstOrNull {
                    it.isDirectory && it.displayName.equals("references", ignoreCase = true)
                }
                val refEntries = if (refsDir != null) {
                    queryChildren(treeUri, refsDir.documentId)
                        .filter { !it.isDirectory && it.displayName.endsWith(".md", ignoreCase = true) }
                } else {
                    emptyList()
                }

                val existingExtChunks = skillDao.getChunksBySkillAndOrigin(skillId, SkillReferenceOrigin.EXTERNAL_SAF)
                val existingMetaByFile = existingExtChunks.groupBy { it.fileName }
                    .mapValues { (_, list) ->
                        val first = list.firstOrNull()
                        (first?.fileHash to first?.fileModifiedAt)
                    }
                val presentFileNames = mutableSetOf<String>()

                refEntries.forEach { refEntry ->
                    val safeName = refEntry.displayName.trim()
                    presentFileNames.add(safeName)
                    totalFiles++

                    val prevMeta = existingMetaByFile[safeName]
                    val prevHash = prevMeta?.first
                    val prevMod = prevMeta?.second
                    // Fast check when timestamp unchanged and already indexed; otherwise read & hash
                    if (prevHash != null && prevMod != null && prevMod > 0L && prevMod == refEntry.lastModified) {
                        totalChunks += existingExtChunks.count { it.fileName == safeName }
                        return@forEach
                    }

                    val text = readDocumentText(treeUri, refEntry.documentId) ?: return@forEach
                    val hash = SkillFileStore.sha256(text)
                    if (!ExternalSkillSlugResolver.needsReindex(prevHash, prevMod, hash, refEntry.lastModified)) {
                        totalChunks += existingExtChunks.count { it.fileName == safeName }
                        return@forEach
                    }

                    val drafts = MarkdownReferenceChunker.chunk(text, safeName)
                    val chunkEntities = drafts.map { d ->
                        SkillReferenceChunkEntity(
                            skillId = skillId,
                            fileName = safeName,
                            sourceOrigin = SkillReferenceOrigin.EXTERNAL_SAF,
                            sectionTitle = d.sectionTitle,
                            chunkIndex = d.chunkIndex,
                            content = d.content,
                            charCount = d.charCount,
                            fileHash = hash,
                            fileModifiedAt = refEntry.lastModified
                        )
                    }
                    skillDao.replaceFileChunks(skillId, safeName, SkillReferenceOrigin.EXTERNAL_SAF, chunkEntities)
                    totalChunks += chunkEntities.size
                }

                // Remove deleted external reference files
                existingMetaByFile.keys
                    .filter { it !in presentFileNames }
                    .forEach { removed ->
                        skillDao.deleteFileChunks(skillId, removed, SkillReferenceOrigin.EXTERNAL_SAF)
                    }
            }

            // Reconcile removed external skills safely without losing INTERNAL references
            existingAll
                .filter { it.sourceType == SkillSourceType.EXTERNAL_SAF && it.id !in activeExternalIds }
                .forEach { removedSkill ->
                    reconcileRemovedExternalSkill(removedSkill)
                }

            val msg = "Tersinkron: ${activeExternalIds.size} skill, $totalFiles file referensi ($totalChunks bagian)"
            prefs.edit()
                .putLong(PREF_LAST_SYNC_AT, now)
                .putString(PREF_LAST_SYNC_STATUS, msg)
                .apply()

            ExternalSyncSummary(
                ok = true,
                syncedSkills = activeExternalIds.size,
                indexedFiles = totalFiles,
                indexedChunks = totalChunks,
                message = msg,
                syncedAtMs = now
            )
        } catch (sec: SecurityException) {
            val msg = "Izin akses folder dicabut oleh sistem — silakan pilih ulang folder"
            prefs.edit().putString(PREF_LAST_SYNC_STATUS, msg).apply()
            ExternalSyncSummary(false, 0, 0, 0, msg, now)
        } catch (t: Throwable) {
            val msg = "Gagal sinkron folder: ${t.message ?: "kesalahan tidak diketahui"}"
            prefs.edit().putString(PREF_LAST_SYNC_STATUS, msg).apply()
            ExternalSyncSummary(false, 0, 0, 0, msg, now)
        }
    }

    private suspend fun reconcileRemovedExternalSkill(extSkill: SkillEntity) {
        skillDao.deleteChunksBySkillAndOrigin(extSkill.id, SkillReferenceOrigin.EXTERNAL_SAF)
        val internalRefCount = skillDao.countChunksForSkillByOrigin(extSkill.id, SkillReferenceOrigin.INTERNAL)
        when (ExternalSkillSlugResolver.decideRemovedExternalAction(extSkill, internalRefCount)) {
            RemovedExternalAction.PROMOTE_TO_INTERNAL -> {
                skillDao.upsertSkill(
                    extSkill.copy(
                        sourceType = SkillSourceType.INTERNAL,
                        externalTreeUri = null,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            RemovedExternalAction.DELETE -> {
                skillDao.deleteSkillById(extSkill.id)
            }
        }
    }

    private fun queryChildren(treeUri: Uri, parentDocId: String): List<SafEntry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val out = mutableListOf<SafEntry>()
        appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                if (docId.isNotBlank() && name.isNotBlank()) {
                    out.add(
                        SafEntry(
                            documentId = docId,
                            displayName = name,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                            lastModified = mod
                        )
                    )
                }
            }
        }
        return out
    }

    private fun readDocumentText(treeUri: Uri, docId: String): String? {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return runCatching {
            appContext.contentResolver.openInputStream(docUri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            }
        }.getOrNull()
    }

    private fun resolveTreeLabel(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        return docId.substringAfter(':', docId).substringAfterLast('/').ifBlank { "Folder Skill HP" }
    }

    companion object {
        private const val PREF_TREE_URI = "asisten_skills_saf_tree_uri"
        private const val PREF_TREE_LABEL = "asisten_skills_saf_tree_label"
        private const val PREF_LAST_SYNC_AT = "asisten_skills_saf_last_sync_at"
        private const val PREF_LAST_SYNC_STATUS = "asisten_skills_saf_last_sync_status"
    }
}
