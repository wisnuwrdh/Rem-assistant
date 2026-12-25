package com.ecosystemku.assistant.ui.apps

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SafFileIoTest {

    @Test
    fun runIo_executesOnProvidedDispatcherAndReturnsValue() = runBlocking {
        val callerThread = Thread.currentThread().name
        var workerThread = ""
        val res = SafFileIo.runIo(Dispatchers.IO) {
            workerThread = Thread.currentThread().name
            "ok"
        }
        assertTrue(res.isSuccess)
        assertEquals("ok", res.getOrNull())
        assertNotEquals(callerThread, workerThread)
    }

    @Test
    fun runIo_capturesExceptionAsFailure() = runBlocking {
        val res = SafFileIo.runIo(Dispatchers.IO) { throw IllegalStateException("disk full") }
        assertTrue(res.isFailure)
        assertEquals("disk full", res.exceptionOrNull()?.message)
    }

    @Test(expected = CancellationException::class)
    fun runIo_rethrowsCancellationException() {
        runBlocking {
            SafFileIo.runIo<Unit>(Dispatchers.IO) { throw CancellationException("cancelled") }
        }
    }
}
