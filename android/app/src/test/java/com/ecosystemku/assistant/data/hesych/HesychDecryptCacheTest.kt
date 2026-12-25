package com.ecosystemku.assistant.data.hesych

import com.ecosystemku.assistant.data.local.HesychItemEntity
import com.ecosystemku.assistant.data.local.HesychVaultItem
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HesychDecryptCacheTest {

    @Test
    fun reconcile_cachesUnchangedRowsAndOnlyDecryptsChangedOrNewRows() {
        val cache = HesychDecryptCache()
        var decryptCalls = 0
        val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1")
        val r2 = HesychItemEntity(id = 2L, title = "enc2", username = "u2", password = "p2")
        val decrypt: (HesychItemEntity) -> HesychVaultItem = { row ->
            decryptCalls++
            HesychVaultItem(
                id = row.id,
                title = row.title,
                username = row.username,
                password = row.password,
                favorite = row.favorite
            )
        }
        cache.reconcile(listOf(r1, r2), decrypt)
        assertEquals(2, decryptCalls)

        // Review Focus #3: toggling favorite (metadata-only change) re-decrypts only r1, not r2
        val r1Fav = r1.copy(favorite = true)
        val out = cache.reconcile(listOf(r1Fav, r2), decrypt)
        assertEquals(3, decryptCalls)
        assertTrue(out.first { it.id == 1L }.favorite)

        // Deleted row evicted
        cache.reconcile(listOf(r1Fav), decrypt)
        assertEquals(1, cache.size())

        // Review Focus #3: clear() wipes all cached plaintext on lock()
        cache.clear()
        assertEquals(0, cache.size())
    }

    @Test
    fun reconcile_categoryChangeInvalidatesOnlyChangedRow() {
        val cache = HesychDecryptCache()
        val decryptedIds = mutableListOf<Long>()
        val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1", category = "enc-cat-a")
        val r2 = HesychItemEntity(id = 2L, title = "enc2", username = "u2", password = "p2", category = "enc-cat-b")
        val decrypt: (HesychItemEntity) -> HesychVaultItem = { row ->
            decryptedIds.add(row.id)
            HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }

        cache.reconcile(listOf(r1, r2), decrypt)
        assertEquals(listOf(1L, 2L), decryptedIds)

        val r1UpdatedCat = r1.copy(category = "enc-cat-c")
        cache.reconcile(listOf(r1UpdatedCat, r2), decrypt)
        assertEquals(listOf(1L, 2L, 1L), decryptedIds)
        assertEquals(2, cache.size())
    }

    @Test
    fun reconcile_afterClear_redecryptsAllRowsAndPreservesOrder() {
        val cache = HesychDecryptCache()
        var decryptCalls = 0
        val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1")
        val r2 = HesychItemEntity(id = 2L, title = "enc2", username = "u2", password = "p2")
        val decrypt: (HesychItemEntity) -> HesychVaultItem = { row ->
            decryptCalls++
            HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }

        cache.reconcile(listOf(r1, r2), decrypt)
        assertEquals(2, decryptCalls)
        assertEquals(2, cache.size())

        cache.clear()
        assertEquals(0, cache.size())

        val reordered = cache.reconcile(listOf(r2, r1), decrypt)
        assertEquals(4, decryptCalls)
        assertEquals(listOf(2L, 1L), reordered.map { it.id })
        assertEquals(2, cache.size())
    }

    @Test
    fun reconcile_nullDecryptResult_omitsRowAndEvictsPreviousCachedEntry() {
        val cache = HesychDecryptCache()
        val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1")
        val r2 = HesychItemEntity(id = 2L, title = "enc2", username = "u2", password = "p2")

        cache.reconcile(listOf(r1, r2)) { row ->
            HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }
        assertEquals(2, cache.size())

        val r1Corrupt = r1.copy(title = "corrupt")
        val out = cache.reconcile(listOf(r1Corrupt, r2)) { row ->
            if (row.id == 1L) null
            else HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }

        assertEquals(listOf(2L), out.map { it.id })
        assertEquals(1, cache.size())
    }

    @Test
    fun reconcile_emptyRows_evictsAllCachedEntries() {
        val cache = HesychDecryptCache()
        val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1")
        cache.reconcile(listOf(r1)) { row ->
            HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }
        assertEquals(1, cache.size())

        val out = cache.reconcile(emptyList()) { row ->
            HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }
        assertTrue(out.isEmpty())
        assertEquals(0, cache.size())
    }

    @Test
    fun reconcile_clearDuringInFlightDecrypt_doesNotRepopulateCacheAndReturnsEmpty() {
        val cache = HesychDecryptCache()
        val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1")
        val out = cache.reconcile(listOf(r1)) { row ->
            cache.clear()
            HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }

        assertTrue(out.isEmpty())
        assertEquals(0, cache.size())
    }

    @Test
    fun reconcile_concurrentClearDuringBlockedDecrypt_doesNotDeadlockOrRepopulate() {
        val cache = HesychDecryptCache()
        val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1")
        val decryptStarted = CountDownLatch(1)
        val allowDecryptFinish = CountDownLatch(1)
        val workerResult = AtomicReference<List<HesychVaultItem>?>(null)
        val workerError = AtomicReference<Throwable?>(null)

        val worker = Thread {
            try {
                val res = cache.reconcile(listOf(r1)) { row ->
                    decryptStarted.countDown()
                    assertTrue(allowDecryptFinish.await(5, TimeUnit.SECONDS))
                    HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
                }
                workerResult.set(res)
            } catch (t: Throwable) {
                workerError.set(t)
            }
        }
        worker.start()

        try {
            assertTrue(decryptStarted.await(5, TimeUnit.SECONDS))
            // Must not block on the in-flight decrypt lambda
            cache.clear()
            assertEquals(0, cache.size())
        } finally {
            allowDecryptFinish.countDown()
        }

        worker.join(5_000L)
        assertTrue(!worker.isAlive)
        assertNull(workerError.get())
        assertEquals(emptyList<HesychVaultItem>(), workerResult.get())
        assertEquals(0, cache.size())
    }

    @Test
    fun reconcile_shouldCommitFalseInitially_skipsDecryptAndLeavesCacheEmpty() {
        val cache = HesychDecryptCache()
        var decryptCalls = 0
        val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1")

        val out = cache.reconcile(listOf(r1), shouldCommit = { false }) { row ->
            decryptCalls++
            HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }

        assertTrue(out.isEmpty())
        assertEquals(0, decryptCalls)
        assertEquals(0, cache.size())
    }

    @Test
    fun reconcile_shouldCommitFlipsFalseDuringDecrypt_doesNotCommitOrContinueLoop() {
        val cache = HesychDecryptCache()
        var allowCommit = true
        var decryptCalls = 0
        val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1")
        val r2 = HesychItemEntity(id = 2L, title = "enc2", username = "u2", password = "p2")

        // Multi-row: flips false on r1 so r2 is skipped and cache stays empty
        val multiOut = cache.reconcile(listOf(r1, r2), shouldCommit = { allowCommit }) { row ->
            decryptCalls++
            allowCommit = false
            HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }
        assertTrue(multiOut.isEmpty())
        assertEquals(1, decryptCalls)
        assertEquals(0, cache.size())

        // Single-row: flips false during the last row so final commit guard blocks repopulation
        allowCommit = true
        decryptCalls = 0
        val singleOut = cache.reconcile(listOf(r1), shouldCommit = { allowCommit }) { row ->
            decryptCalls++
            allowCommit = false
            HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password)
        }
        assertTrue(singleOut.isEmpty())
        assertEquals(1, decryptCalls)
        assertEquals(0, cache.size())
    }
}
