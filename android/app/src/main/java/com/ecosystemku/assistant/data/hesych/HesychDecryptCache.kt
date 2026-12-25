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
    private var clearEpoch: Long = 0L
    private var commitVersion: Long = 0L

    fun reconcile(
        rows: List<HesychItemEntity>,
        decrypt: (HesychItemEntity) -> HesychVaultItem?
    ): List<HesychVaultItem> {
        val snapshotClearEpoch: Long
        val snapshotCommitVersion: Long
        val snapshot: Map<Long, CachedEntry>
        synchronized(lock) {
            snapshotClearEpoch = clearEpoch
            snapshotCommitVersion = commitVersion
            snapshot = HashMap(cache)
        }

        val result = ArrayList<HesychVaultItem>(rows.size)
        val nextCache = HashMap<Long, CachedEntry>(rows.size)
        for (row in rows) {
            val cached = snapshot[row.id]
            val item = if (cached != null && cached.entity == row) {
                cached.item
            } else {
                decrypt(row)
            } ?: continue
            nextCache[row.id] = CachedEntry(entity = row, item = item)
            result.add(item)
        }

        synchronized(lock) {
            if (clearEpoch != snapshotClearEpoch) {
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
