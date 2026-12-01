package com.ecosystemku.assistant.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatAttachmentsCodecTest {

    @Test
    fun encodesAndDecodesCleanFilenames() {
        val encoded = ChatAttachmentsCodec.encode(listOf(" att_1.jpg ", "", "att_2.jpg"))
        val decoded = ChatAttachmentsCodec.decode(encoded)
        assertEquals(listOf("att_1.jpg", "att_2.jpg"), decoded)
    }

    @Test
    fun returnsNullAndEmptyListForEmptyOrInvalidInputs() {
        assertNull(ChatAttachmentsCodec.encode(null))
        assertNull(ChatAttachmentsCodec.encode(emptyList()))
        assertNull(ChatAttachmentsCodec.encode(listOf("   ")))
        assertEquals(emptyList<String>(), ChatAttachmentsCodec.decode(null))
        assertEquals(emptyList<String>(), ChatAttachmentsCodec.decode("invalid-json"))
    }
}
