package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Penyimpanan sementara buffer WAV hasil sintesis di RAM agar ExoPlayer
 * dapat memutar audio tanpa menulis/membaca file sementara di cacheDir.
 */
@OptIn(UnstableApi::class)
class InMemoryWavRegistry {
    private val entries = ConcurrentHashMap<String, ByteArray>()

    fun register(gen: Int, chunkIndex: Int, wavBytes: ByteArray, ext: String = "wav"): Uri {
        val key = "${gen}_${chunkIndex}"
        entries[key] = wavBytes
        if (entries.size > MAX_ENTRIES) {
            evictOlderThan(gen)
        }
        return Uri.Builder()
            .scheme(SCHEME)
            .authority(key)
            .appendPath("audio.$ext")
            .build()
    }

    fun get(uri: Uri): ByteArray? {
        if (uri.scheme != SCHEME) return null
        val key = uri.host ?: return null
        return entries[key]
    }

    fun evictOlderThan(minGenToKeep: Int) {
        val it = entries.keys.iterator()
        while (it.hasNext()) {
            val k = it.next()
            val keyGen = k.substringBefore('_').toIntOrNull()
            if (keyGen == null || keyGen < minGenToKeep) {
                it.remove()
            }
        }
    }

    fun clear() {
        entries.clear()
    }

    companion object {
        const val SCHEME = "memwav"
        private const val MAX_ENTRIES = 32
    }
}

@OptIn(UnstableApi::class)
class RoutingAudioDataSourceFactory(
    context: Context,
    private val registry: InMemoryWavRegistry
) : DataSource.Factory {
    private val defaultFactory = DefaultDataSource.Factory(context.applicationContext)

    override fun createDataSource(): DataSource = RoutingAudioDataSource(defaultFactory, registry)
}

@OptIn(UnstableApi::class)
private class RoutingAudioDataSource(
    private val defaultFactory: DataSource.Factory,
    private val registry: InMemoryWavRegistry
) : DataSource {
    private val transferListeners = mutableListOf<TransferListener>()
    private var activeDelegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        if (transferListener !in transferListeners) {
            transferListeners.add(transferListener)
        }
        activeDelegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val delegate: DataSource = if (dataSpec.uri.scheme == InMemoryWavRegistry.SCHEME) {
            val bytes = registry.get(dataSpec.uri)
                ?: throw IOException("In-memory WAV tidak ditemukan: ${dataSpec.uri}")
            ByteArrayDataSource(bytes)
        } else {
            defaultFactory.createDataSource()
        }
        transferListeners.forEach { delegate.addTransferListener(it) }
        activeDelegate = delegate
        return delegate.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return activeDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
    }

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeDelegate?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            activeDelegate?.close()
        } finally {
            activeDelegate = null
        }
    }
}
