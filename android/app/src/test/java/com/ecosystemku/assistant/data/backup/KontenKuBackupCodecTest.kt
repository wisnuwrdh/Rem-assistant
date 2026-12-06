package com.ecosystemku.assistant.data.backup

import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.KontenKuDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class KontenKuBackupCodecTest {

    @Test
    fun encodeAndDecodeRoundTripsProfileItemsAndHooks() {
        val profile = ContentProfileEntity(
            id = 1L,
            audienceSummary = "Solo founder & kreator teknis",
            brandTone = "To-the-point, praktis, jujur",
            guardrails = "Hindari clickbait berlebihan",
            pillarsJson = """["Build in Public","AI Workflow"]""",
            personasJson = """[{"id":"p1","name":"Indie Dev"}]""",
            ctaTemplatesJson = """[{"id":"c1","label":"Save","funnel":"TOFU","text":"Simpan dulu biar gak lupa"}]""",
            reviewsJson = """[{"date":"2026-12-01","summary":"Hook kontras menang"}]""",
            updatedAt = 1700000005000L
        )
        val parentItem = ContentItemEntity(
            id = 10L,
            title = "Cara bikin workflow AI lokal",
            platform = "TikTok",
            format = "Video",
            status = "PUBLISHED",
            pillar = "AI Workflow",
            funnel = "TOFU",
            hook = "Jangan bayar SaaS sebelum coba ini",
            body = "Langkah 1-3 setup lokal",
            cta = "Komen MAU untuk repo",
            scheduledDate = "2026-12-06",
            parentContentId = null,
            dailyOsTodoId = "todo_1",
            targetNote = "Target 5k views",
            actualNote = "7.2k views, 310 saves",
            learningNote = "Angle hemat biaya paling nempel",
            origin = "manual",
            createdAt = 1700000001000L,
            updatedAt = 1700000002000L
        )
        val childItem = ContentItemEntity(
            id = 11L,
            title = "Thread turunan workflow AI lokal",
            platform = "Threads",
            format = "Thread",
            status = "READY",
            pillar = "AI Workflow",
            funnel = "MOFU",
            hook = "Rangkuman 5 poin setup AI lokal",
            body = "Detail tiap langkah",
            cta = "Bookmark thread ini",
            scheduledDate = "2026-12-07",
            parentContentId = 10L,
            dailyOsTodoId = null,
            targetNote = "Target 50 repost",
            actualNote = "",
            learningNote = "",
            origin = "repurpose",
            createdAt = 1700000003000L,
            updatedAt = 1700000004000L
        )
        val hooks = listOf(
            ContentHookEntity(
                id = 1L,
                patternType = "CONTRARIAN",
                hookText = "Stop pakai template konten yang sama setiap hari",
                sourceUrl = "https://example.com/ref",
                notes = "Works well for opening 2s",
                createdAt = 1700000000500L
            ),
            ContentHookEntity(
                id = 2L,
                patternType = "PAIN_POINT",
                hookText = "Capek nulis skrip 2 jam tapi views mentok 200?",
                sourceUrl = "",
                notes = "Untuk funnel TOFU",
                createdAt = 1700000000800L
            )
        )

        val encoded = KontenKuBackupCodec.encodeKontenKuBackup(
            profile = profile,
            items = listOf(childItem, parentItem),
            hooks = hooks
        )
        val decoded = KontenKuBackupCodec.decodeKontenKuBackup(encoded)

        assertEquals(1, decoded.version)
        assertTrue(decoded.exportedAt.isNotBlank())
        assertNotNull(decoded.profile)
        assertEquals(profile.audienceSummary, decoded.profile?.audienceSummary)
        assertEquals(profile.brandTone, decoded.profile?.brandTone)
        assertEquals(profile.guardrails, decoded.profile?.guardrails)
        assertEquals(profile.pillarsJson, decoded.profile?.pillarsJson)
        assertEquals(profile.personasJson, decoded.profile?.personasJson)
        assertEquals(profile.ctaTemplatesJson, decoded.profile?.ctaTemplatesJson)
        assertEquals(profile.reviewsJson, decoded.profile?.reviewsJson)
        assertEquals(profile.updatedAt, decoded.profile?.updatedAt)

        assertEquals(2, decoded.items.size)
        val decodedParent = decoded.items.first { it.id == 10L }
        val decodedChild = decoded.items.first { it.id == 11L }
        assertEquals("Cara bikin workflow AI lokal", decodedParent.title)
        assertEquals("todo_1", decodedParent.dailyOsTodoId)
        assertEquals("7.2k views, 310 saves", decodedParent.actualNote)
        assertEquals(10L, decodedChild.parentContentId)
        assertEquals("repurpose", decodedChild.origin)

        assertEquals(2, decoded.hooks.size)
        assertEquals("CONTRARIAN", decoded.hooks[0].patternType)
        assertEquals("Capek nulis skrip 2 jam tapi views mentok 200?", decoded.hooks[1].hookText)
    }

    @Test
    fun decodeKontenKuBackupHandlesEmptyBlankMalformedAndPartialJsonSafely() {
        val fromEmpty = KontenKuBackupCodec.decodeKontenKuBackup("")
        assertNull(fromEmpty.profile)
        assertTrue(fromEmpty.items.isEmpty())
        assertTrue(fromEmpty.hooks.isEmpty())

        val fromBlank = KontenKuBackupCodec.decodeKontenKuBackup("   \n\t ")
        assertNull(fromBlank.profile)
        assertTrue(fromBlank.items.isEmpty())

        val fromEmptyObj = KontenKuBackupCodec.decodeKontenKuBackup("{}")
        assertEquals(1, fromEmptyObj.version)
        assertNull(fromEmptyObj.profile)
        assertTrue(fromEmptyObj.items.isEmpty())
        assertTrue(fromEmptyObj.hooks.isEmpty())

        val fromMalformed = KontenKuBackupCodec.decodeKontenKuBackup("{broken-json")
        assertNull(fromMalformed.profile)
        assertTrue(fromMalformed.items.isEmpty())
        assertTrue(fromMalformed.hooks.isEmpty())

        val fromNullLiteral = KontenKuBackupCodec.decodeKontenKuBackup("null")
        assertNull(fromNullLiteral.profile)
        assertTrue(fromNullLiteral.items.isEmpty())

        val partialJson = """
            {
              "unknownFutureField": 99,
              "profile": {
                "audienceSummary": "Creator pemula"
              },
              "items": [
                {
                  "title": "Ide Parsial",
                  "platform": null
                }
              ]
            }
        """.trimIndent()
        val fromPartial = KontenKuBackupCodec.decodeKontenKuBackup(partialJson)
        assertEquals("Creator pemula", fromPartial.profile?.audienceSummary)
        assertEquals("[]", fromPartial.profile?.pillarsJson)
        assertEquals(1, fromPartial.items.size)
        assertEquals("Ide Parsial", fromPartial.items.first().title)
        assertEquals("TikTok", fromPartial.items.first().platform)
        assertEquals("IDEA", fromPartial.items.first().status)
        assertTrue(fromPartial.hooks.isEmpty())
    }

    @Test
    fun decodeKontenKuBackupOrNullRejectsBlankCorruptedNullAndNonObjectJson() {
        assertNull(KontenKuBackupCodec.decodeKontenKuBackupOrNull(""))
        assertNull(KontenKuBackupCodec.decodeKontenKuBackupOrNull("   \n\t "))
        assertNull(KontenKuBackupCodec.decodeKontenKuBackupOrNull("null"))
        assertNull(KontenKuBackupCodec.decodeKontenKuBackupOrNull("[]"))
        assertNull(KontenKuBackupCodec.decodeKontenKuBackupOrNull("123"))
        assertNull(KontenKuBackupCodec.decodeKontenKuBackupOrNull("{broken-json"))
        assertNull(KontenKuBackupCodec.decodeKontenKuBackupOrNull("""{"items":[{"title":"unclosed"""))

        val emptyObject = KontenKuBackupCodec.decodeKontenKuBackupOrNull("{}")
        assertNotNull(emptyObject)
        assertEquals(1, emptyObject?.version)
        assertTrue(emptyObject?.items?.isEmpty() == true)

        val validEncoded = KontenKuBackupCodec.encodeKontenKuBackup(
            profile = ContentProfileEntity(id = 1L, audienceSummary = "Kreator"),
            items = listOf(ContentItemEntity(id = 1L, title = "Konten Valid", createdAt = 100L)),
            hooks = listOf(ContentHookEntity(id = 1L, hookText = "Hook Valid", createdAt = 100L))
        )
        val validDecoded = KontenKuBackupCodec.decodeKontenKuBackupOrNull(validEncoded)
        assertNotNull(validDecoded)
        assertEquals("Kreator", validDecoded?.profile?.audienceSummary)
        assertEquals(1, validDecoded?.items?.size)
        assertEquals("Konten Valid", validDecoded?.items?.first()?.title)
        assertEquals(1, validDecoded?.hooks?.size)
    }

    @Test
    fun restoreToDaoReplaceClearsExistingDataAndPreservesParentContentId() = runBlocking {
        val dao = FakeKontenKuDao()
        dao.upsertProfile(ContentProfileEntity(id = 1L, audienceSummary = "Profil Lama"))
        dao.insertItem(ContentItemEntity(id = 99L, title = "Item Lama", createdAt = 100L))
        dao.insertHook(ContentHookEntity(id = 88L, hookText = "Hook Lama", createdAt = 100L))

        val parent = ContentItemEntity(
            id = 5L,
            title = "Konten Pilar",
            platform = "YouTube",
            createdAt = 1000L,
            updatedAt = 1000L
        )
        // Child appears before parent (simulating ORDER BY updatedAt DESC)
        val child = ContentItemEntity(
            id = 6L,
            title = "Potongan Shorts",
            platform = "YouTube",
            parentContentId = 5L,
            createdAt = 2000L,
            updatedAt = 2000L
        )
        val raw = KontenKuBackupCodec.encodeKontenKuBackup(
            profile = ContentProfileEntity(id = 1L, audienceSummary = "Profil Baru"),
            items = listOf(child, parent),
            hooks = listOf(ContentHookEntity(id = 3L, hookText = "Hook Baru", createdAt = 1500L))
        )
        val wrapper = KontenKuBackupCodec.decodeKontenKuBackup(raw)

        KontenKuBackupCodec.restoreToDao(dao, wrapper, replaceAll = true, nowMs = 5000L)

        assertEquals("Profil Baru", dao.getProfileOnce()?.audienceSummary)
        val items = dao.getAllItemsOnce()
        assertEquals(2, items.size)
        assertTrue(items.none { it.title == "Item Lama" })
        val restoredParent = items.first { it.title == "Konten Pilar" }
        val restoredChild = items.first { it.title == "Potongan Shorts" }
        assertEquals(restoredParent.id, restoredChild.parentContentId)

        val hooks = dao.getAllHooksOnce()
        assertEquals(1, hooks.size)
        assertEquals("Hook Baru", hooks.first().hookText)
    }

    @Test
    fun restoreToDaoMergeDeduplicatesRemapsCollidingParentIdsAndPreservesNonEmptyProfile() = runBlocking {
        val dao = FakeKontenKuDao()
        // Existing unrelated item occupies id = 10L
        val unrelatedExisting = ContentItemEntity(
            id = 10L,
            title = "Konten Lokal Eksisting",
            platform = "Instagram",
            createdAt = 500L,
            updatedAt = 500L
        )
        // Existing item that duplicates a backup item (id = 20L in backup, id = 42L locally)
        val duplicateExisting = ContentItemEntity(
            id = 42L,
            title = "Ide Duplikat",
            platform = "TikTok",
            createdAt = 700L,
            updatedAt = 700L
        )
        dao.insertItem(unrelatedExisting)
        dao.insertItem(duplicateExisting)
        dao.insertHook(ContentHookEntity(id = 7L, hookText = "Hook Sudah Ada", createdAt = 300L))

        // Empty profile should be filled on Merge
        dao.upsertProfile(ContentProfileEntity(id = 1L))

        val incomingParentWithCollision = ContentItemEntity(
            id = 10L,
            title = "Parent Backup Baru",
            platform = "Threads",
            createdAt = 1000L,
            updatedAt = 1000L
        )
        val incomingChildOfCollidingParent = ContentItemEntity(
            id = 11L,
            title = "Child Dari Parent Collision",
            platform = "X",
            parentContentId = 10L,
            createdAt = 1100L,
            updatedAt = 1100L
        )
        val incomingDuplicateParent = ContentItemEntity(
            id = 20L,
            title = "  ide duplikat ",
            platform = "tiktok",
            createdAt = 700L,
            updatedAt = 700L
        )
        val incomingChildOfDuplicateParent = ContentItemEntity(
            id = 21L,
            title = "Child Dari Parent Duplikat",
            platform = "Instagram",
            parentContentId = 20L,
            createdAt = 1200L,
            updatedAt = 1200L
        )

        val raw = KontenKuBackupCodec.encodeKontenKuBackup(
            profile = ContentProfileEntity(id = 1L, audienceSummary = "Audience Dari Backup"),
            items = listOf(
                incomingChildOfCollidingParent,
                incomingChildOfDuplicateParent,
                incomingParentWithCollision,
                incomingDuplicateParent
            ),
            hooks = listOf(
                ContentHookEntity(id = 1L, hookText = "  hook sudah ada ", createdAt = 900L),
                ContentHookEntity(id = 7L, hookText = "Hook Segar", createdAt = 950L)
            )
        )
        val wrapper = KontenKuBackupCodec.decodeKontenKuBackup(raw)

        KontenKuBackupCodec.restoreToDao(dao, wrapper, replaceAll = false, nowMs = 9000L)

        // Empty profile was filled
        assertEquals("Audience Dari Backup", dao.getProfileOnce()?.audienceSummary)

        // Subsequent merge must NOT overwrite non-empty profile
        val secondProfileWrapper = KontenKuBackupCodec.decodeKontenKuBackup(
            KontenKuBackupCodec.encodeKontenKuBackup(
                profile = ContentProfileEntity(id = 1L, audienceSummary = "Seharusnya Tidak Menimpa"),
                items = emptyList(),
                hooks = emptyList()
            )
        )
        KontenKuBackupCodec.restoreToDao(dao, secondProfileWrapper, replaceAll = false, nowMs = 9500L)
        assertEquals("Audience Dari Backup", dao.getProfileOnce()?.audienceSummary)

        val items = dao.getAllItemsOnce()
        // 2 existing + 3 new (1 duplicate skipped) = 5 items
        assertEquals(5, items.size)

        // Existing id=10L was NOT overwritten
        val preservedUnrelated = dao.getItemById(10L)
        assertEquals("Konten Lokal Eksisting", preservedUnrelated?.title)

        // Colliding parent got a new ID != 10L, and its child points to that new ID
        val newParent = items.first { it.title == "Parent Backup Baru" }
        val childOfNewParent = items.first { it.title == "Child Dari Parent Collision" }
        assertNotEquals(10L, newParent.id)
        assertEquals(newParent.id, childOfNewParent.parentContentId)

        // Child of duplicate parent points to existing local id=42L
        val childOfDupParent = items.first { it.title == "Child Dari Parent Duplikat" }
        assertEquals(42L, childOfDupParent.parentContentId)

        // Hooks: 1 existing + 1 fresh (duplicate skipped) = 2
        val hooks = dao.getAllHooksOnce()
        assertEquals(2, hooks.size)
        assertTrue(hooks.any { it.hookText == "Hook Sudah Ada" })
        assertTrue(hooks.any { it.hookText == "Hook Segar" })
    }

    @Test
    fun legacyZipWithoutKontenKuEntryLeavesExistingDataUntouched() = runBlocking {
        val dao = FakeKontenKuDao()
        dao.upsertProfile(ContentProfileEntity(id = 1L, audienceSummary = "Tetap Ada"))
        dao.insertItem(ContentItemEntity(id = 1L, title = "Konten Eksisting", createdAt = 100L))

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write("""{"version":3,"app":"asisten-rem"}""".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val kontenKuRaw = entries["kontenku.json"]
        assertNull(kontenKuRaw)
        kontenKuRaw?.let { raw ->
            KontenKuBackupCodec.restoreToDao(
                dao,
                KontenKuBackupCodec.decodeKontenKuBackup(raw),
                replaceAll = true
            )
        }

        assertEquals("Tetap Ada", dao.getProfileOnce()?.audienceSummary)
        assertEquals(1, dao.getAllItemsOnce().size)
    }

    @Test
    fun restoreToDaoSkipsBlankItemsAndBlankHooks() = runBlocking {
        val dao = FakeKontenKuDao()
        val raw = KontenKuBackupCodec.encodeKontenKuBackup(
            profile = null,
            items = listOf(
                ContentItemEntity(id = 1L, title = "   ", hook = "", body = " \n ", createdAt = 100L),
                ContentItemEntity(id = 2L, title = "", hook = "Hook Saja", body = "", createdAt = 200L),
                ContentItemEntity(id = 3L, title = "Konten Valid", hook = "", body = "", createdAt = 300L)
            ),
            hooks = listOf(
                ContentHookEntity(id = 1L, hookText = "   ", notes = "Hook kosong", createdAt = 100L),
                ContentHookEntity(id = 2L, hookText = "Hook Tersimpan", createdAt = 200L)
            )
        )
        val wrapper = KontenKuBackupCodec.decodeKontenKuBackup(raw)

        KontenKuBackupCodec.restoreToDao(dao, wrapper, replaceAll = true, nowMs = 1000L)

        val restoredItems = dao.getAllItemsOnce()
        assertEquals(2, restoredItems.size)
        assertTrue(restoredItems.none { it.title.isBlank() && it.hook.isBlank() && it.body.isBlank() })
        assertTrue(restoredItems.any { it.hook == "Hook Saja" })
        assertTrue(restoredItems.any { it.title == "Konten Valid" })

        val restoredHooks = dao.getAllHooksOnce()
        assertEquals(1, restoredHooks.size)
        assertEquals("Hook Tersimpan", restoredHooks.single().hookText)
    }

    private class FakeKontenKuDao : KontenKuDao {
        private var profile: ContentProfileEntity? = null
        private val items = linkedMapOf<Long, ContentItemEntity>()
        private val hooks = linkedMapOf<Long, ContentHookEntity>()
        private var nextItemId = 1L
        private var nextHookId = 1L

        override fun observeProfile(): Flow<ContentProfileEntity?> = flowOf(profile)

        override suspend fun getProfileOnce(): ContentProfileEntity? = profile

        override suspend fun upsertProfile(profile: ContentProfileEntity) {
            this.profile = profile
        }

        override suspend fun deleteAllProfiles() {
            profile = null
        }

        override fun observeItems(): Flow<List<ContentItemEntity>> = flowOf(snapshotItems())

        override suspend fun getAllItemsOnce(): List<ContentItemEntity> = snapshotItems()

        override suspend fun getItemById(id: Long): ContentItemEntity? = items[id]

        override suspend fun insertItem(item: ContentItemEntity): Long {
            val assignedId = if (item.id > 0L) item.id else generateNextItemId()
            if (assignedId >= nextItemId) nextItemId = assignedId + 1L
            items[assignedId] = item.copy(id = assignedId)
            return assignedId
        }

        override suspend fun updateItem(item: ContentItemEntity) {
            if (items.containsKey(item.id)) {
                items[item.id] = item
            }
        }

        override suspend fun deleteItemById(id: Long) {
            items.remove(id)
        }

        override suspend fun deleteAllItems() {
            items.clear()
        }

        override suspend fun searchItemsFts(ftsQuery: String, limit: Int): List<ContentItemEntity> = emptyList()

        override fun observeHooks(): Flow<List<ContentHookEntity>> = flowOf(snapshotHooks())

        override suspend fun getAllHooksOnce(): List<ContentHookEntity> = snapshotHooks()

        private fun snapshotItems(): List<ContentItemEntity> =
            items.values.sortedWith(compareByDescending<ContentItemEntity> { it.updatedAt }.thenByDescending { it.id })

        private fun snapshotHooks(): List<ContentHookEntity> =
            hooks.values.sortedWith(compareByDescending<ContentHookEntity> { it.createdAt }.thenByDescending { it.id })

        override suspend fun insertHook(hook: ContentHookEntity): Long {
            val assignedId = if (hook.id > 0L) hook.id else generateNextHookId()
            if (assignedId >= nextHookId) nextHookId = assignedId + 1L
            hooks[assignedId] = hook.copy(id = assignedId)
            return assignedId
        }

        override suspend fun deleteHookById(id: Long) {
            hooks.remove(id)
        }

        override suspend fun deleteAllHooks() {
            hooks.clear()
        }

        private fun generateNextItemId(): Long {
            while (items.containsKey(nextItemId)) {
                nextItemId++
            }
            return nextItemId++
        }

        private fun generateNextHookId(): Long {
            while (hooks.containsKey(nextHookId)) {
                nextHookId++
            }
            return nextHookId++
        }
    }
}
