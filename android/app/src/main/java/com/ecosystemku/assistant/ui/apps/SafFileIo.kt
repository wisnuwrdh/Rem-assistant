package com.ecosystemku.assistant.ui.apps

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SafFileIo {
    internal suspend fun <T> runIo(
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        block: () -> T
    ): Result<T> = withContext(dispatcher) {
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun writeUtf8(
        context: Context,
        uri: Uri,
        content: String,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): Result<Unit> = runIo(dispatcher) {
        val stream = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Tidak bisa membuka stream file")
        stream.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        }
    }

    suspend fun readUtf8(
        context: Context,
        uri: Uri,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): Result<String> = runIo(dispatcher) {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Tidak bisa membuka stream file")
        stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
