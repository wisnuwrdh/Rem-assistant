package com.ecosystemku.assistant.data.audio

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore

internal data class CloudTtsChunkRequest(
    val text: String,
    val languageCode: String
)

internal data class CloudTtsPipelineResult(
    val anyQueued: Boolean,
    val lastError: Throwable?,
    val abortedOnInitialFailure: Boolean
)

/**
 * Menjalankan sintesis Cloud TTS secara pipelined dengan concurrency terbatas ([maxConcurrency])
 * dan menjaga urutan antrean ke player tetap FIFO, sehingga chunk kalimat berikutnya sudah di-prefetch
 * selagi chunk sebelumnya diunduh atau diputar.
 */
internal object CloudTtsPipeline {
    const val DEFAULT_MAX_CONCURRENCY = 2

    private class QueuedTask<T>(
        val request: CloudTtsChunkRequest,
        val deferred: Deferred<Result<T>>
    )

    suspend fun <T> execute(
        maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        isAborted: () -> Boolean,
        produceRequests: suspend (emit: suspend (CloudTtsChunkRequest) -> Unit) -> Unit,
        synthesize: suspend (CloudTtsChunkRequest) -> Result<T>,
        onChunkReady: suspend (chunkIndex: Int, request: CloudTtsChunkRequest, payload: T) -> Boolean
    ): CloudTtsPipelineResult = coroutineScope {
        val permits = maxConcurrency.coerceAtLeast(1)
        val semaphore = Semaphore(permits)
        val taskChannel = Channel<QueuedTask<T>>(
            capacity = permits,
            onUndeliveredElement = { it.deferred.cancel() }
        )

        val producerJob = launch {
            try {
                produceRequests { req ->
                    if (isAborted()) return@produceRequests
                    semaphore.acquire()
                    if (isAborted()) {
                        semaphore.release()
                        return@produceRequests
                    }
                    val deferred = async(ioDispatcher) {
                        try {
                            synthesize(req)
                        } finally {
                            semaphore.release()
                        }
                    }
                    taskChannel.send(QueuedTask(req, deferred))
                }
            } finally {
                taskChannel.close()
            }
        }

        var chunkIndex = 0
        var anyQueued = false
        var lastError: Throwable? = null
        var abortedOnInitialFailure = false

        try {
            for (task in taskChannel) {
                if (isAborted()) break
                val res = task.deferred.await()
                if (isAborted()) break

                res.onSuccess { payload ->
                    val enqueued = onChunkReady(chunkIndex, task.request, payload)
                    if (enqueued) {
                        chunkIndex++
                        anyQueued = true
                    }
                }.onFailure { err ->
                    lastError = err
                    if (!anyQueued) {
                        abortedOnInitialFailure = true
                    }
                }

                if (abortedOnInitialFailure || isAborted()) {
                    break
                }
            }
        } finally {
            producerJob.cancel()
            taskChannel.cancel()
        }

        CloudTtsPipelineResult(
            anyQueued = anyQueued,
            lastError = lastError,
            abortedOnInitialFailure = abortedOnInitialFailure
        )
    }
}
