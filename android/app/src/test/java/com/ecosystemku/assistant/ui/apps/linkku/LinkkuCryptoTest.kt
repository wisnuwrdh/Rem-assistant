package com.ecosystemku.assistant.ui.apps.linkku

import javax.crypto.AEADBadTagException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LinkkuCryptoTest {

    @Test
    fun hashPinProducesDeterministicSha256Hex() {
        val h1 = LinkkuCrypto.hashPin("123456")
        val h2 = LinkkuCrypto.hashPin("123456")
        val h3 = LinkkuCrypto.hashPin("654321")

        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun encryptAndDecryptPrivatePayloadRoundTripsWithUniqueIvs() {
        val pinHash = LinkkuCrypto.hashPin("2468")
        val payload = """{"links":[{"id":"1","url":"https://example.com"}],"cats":[]}"""

        val enc1 = LinkkuCrypto.encryptPrivatePayload(payload, pinHash)
        val enc2 = LinkkuCrypto.encryptPrivatePayload(payload, pinHash)
        assertNotEquals(enc1, enc2)

        assertEquals(payload, LinkkuCrypto.decryptPrivatePayload(enc1, pinHash))
        assertEquals(payload, LinkkuCrypto.decryptPrivatePayload(enc2, pinHash))
    }

    @Test
    fun decryptWithWrongPinOrShortCiphertextFails() {
        val rightHash = LinkkuCrypto.hashPin("1111")
        val wrongHash = LinkkuCrypto.hashPin("9999")
        val encrypted = LinkkuCrypto.encryptPrivatePayload("""{"secret":"data"}""", rightHash)

        assertThrows(AEADBadTagException::class.java) {
            LinkkuCrypto.decryptPrivatePayload(encrypted, wrongHash)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LinkkuCrypto.decryptPrivatePayload("AAAA", rightHash)
        }
    }
}
