package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookBookmarkStoreTest {

    @Test
    fun bookmarkCodecRoundTripAndPruneMissing() {
        val original = BookBookmark(
            chunkIndex = 3,
            sentenceIndex = 12,
            playbackSpeed = 1.2f,
            updatedAtMs = 1700000123456L
        )
        val encoded = BookBookmarkCodec.encode(original)
        val decoded = BookBookmarkCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(original, decoded)
        assertNull(BookBookmarkCodec.decode("not-json"))

        val (kept, removed) = BookBookmarkCodec.pruneIndex(
            indexedFilenames = setOf("doc_1__a.pdf", "doc_2__b.md", "doc_3__c.txt"),
            existingFilenames = setOf("doc_1__a.pdf", "doc_3__c.txt")
        )
        assertEquals(setOf("doc_1__a.pdf", "doc_3__c.txt"), kept)
        assertEquals(setOf("doc_2__b.md"), removed)
        val keyA = BookBookmarkCodec.prefKeyFor("doc_1__a.pdf")
        val keyB = BookBookmarkCodec.prefKeyFor("doc_2__b.md")
        assertTrue(keyA.startsWith("listeningbook_bm_"))
        assertTrue(keyA.length > "listeningbook_bm_".length + 8)
        assertTrue(keyA != keyB)
    }
}
