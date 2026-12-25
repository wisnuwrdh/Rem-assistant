package com.ecosystemku.assistant.data.hesych

import com.ecosystemku.assistant.data.local.HesychItemEntity
import com.ecosystemku.assistant.data.local.HesychVaultItem

/**
 * Thread-safe incremental cache mapping Room [HesychItemEntity] snapshots to
 * decrypted [HesychVaultItem] instances.
 *
 * Entries are keyed by [HesychItemEntity.id] and reused only when the full
 * data-class [HesychItemEntity] matches structurally, so any ciphertext or
 * metadata update (such as `favorite`, `category`, or `tags`) invalidates
 * only the modified row.
 *
 * Decryption runs outside the lock while tracking a clear epoch so [clear]
 * never blocks on AES-GCM work and in-flight reconciles cannot repopulate
 * cleared plaintext after vault lock.
 */
class HesychDecryptCache {

    private data class CachedEntry(
        val entity: HesychItemEntity,
        val item: HesychVaultItem
    )

    private val lock = Any()
    private val cache = HashMap<Long, CachedEntry>()
    @Volatile
    private var clearEpoch: Long = 0L
    private var commitVersion: Long = 0L

    fun reconcile(
        rows: List<HesychItemEntity>,
        decrypt: (HesychItemEntity) -> HesychVaultItem?
    ): List<HesychVaultItem> = reconcile(rows = rows, shouldCommit = { true }, decrypt = decrypt)

    fun reconcile(
        rows: List<HesychItemEntity>,
        shouldCommit: () -> Boolean,
        decrypt: (HesychItemEntity) -> HesychVaultItem?
    ): List<HesychVaultItem> {
        val snapshotClearEpoch: Long
        val snapshotCommitVersion: Long
        val snapshot: Map<Long, CachedEntry>
        synchronized(lock) {
            if (!shouldCommit()) return emptyList()
            snapshotClearEpoch = clearEpoch
            snapshotCommitVersion = commitVersion
            snapshot = HashMap(cache)
        }

        val result = ArrayList<HesychVaultItem>(rows.size)
        val nextCache = HashMap<Long, CachedEntry>(rows.size)
        for (row in rows) {
            if (!shouldCommit() || clearEpoch != snapshotClearEpoch) {
                return emptyList()
            }
            val cached = snapshot[row.id]
            val entry = if (cached != null && cached.entity == row) {
                cached
            } else {
                val item = decrypt(row) ?: continue
                CachedEntry(entity = row, item = item)
            }
            nextCache[row.id] = entry
            result.add(entry.item)
        }

        synchronized(lock) {
            if (clearEpoch != snapshotClearEpoch || !shouldCommit()) {
                return emptyList()
            }
            if (commitVersion == snapshotCommitVersion) {
                cache.clear()
                cache.putAll(nextCache)
                commitVersion++
            }
        }
        return result
    }

    fun clear() {
        synchronized(lock) {
            clearEpoch++
            commitVersion++
            cache.clear()
        }
    }

    fun size(): Int = synchronized(lock) { cache.size }
}
