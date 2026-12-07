package com.ecosystemku.assistant.data.local

/**
 * Thread-safe, pure-JVM bounded LRU cache backed by [LinkedHashMap] in access-order mode.
 * Replaces `android.util.LruCache` so shared helper objects stay safe to initialize and run
 * inside plain JVM unit tests without Android framework stubs.
 */
class BoundedLruCache<K : Any, V : Any>(private val maxEntries: Int) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive, got $maxEntries" }
    }

    private val lock = Any()
    private val map = LinkedHashMap<K, V>(
        ((maxEntries.toLong() * 4L) / 3L + 2L).coerceAtMost(256L).toInt(),
        0.75f,
        true
    )

    fun get(key: K): V? = synchronized(lock) { map[key] }

    fun put(key: K, value: V): V? = synchronized(lock) {
        val previous = map.put(key, value)
        val it = map.entries.iterator()
        while (map.size > maxEntries && it.hasNext()) {
            it.next()
            it.remove()
        }
        previous
    }

    inline fun getOrPut(key: K, compute: () -> V): V {
        get(key)?.let { return it }
        val computed = compute()
        put(key, computed)
        return computed
    }

    fun size(): Int = synchronized(lock) { map.size }

    fun clear() = synchronized(lock) { map.clear() }
}
