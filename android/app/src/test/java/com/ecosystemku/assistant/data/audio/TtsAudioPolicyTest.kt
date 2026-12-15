package com.ecosystemku.assistant.data.audio

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsAudioPolicyTest {

    @Test
    fun resolveExoAudioConfigDisablesAutomaticAudioFocusForCommunicationUsage() {
        val (usage, handleAudioFocus) = TtsAudioManager.resolveExoAudioConfig(
            inCall = true,
            requiresCommunicationUsage = true
        )
        assertEquals(C.USAGE_VOICE_COMMUNICATION, usage)
        assertFalse(handleAudioFocus)
    }

    @Test
    fun resolveExoAudioConfigUsesMediaAndAutomaticFocusWhenNotCommunication() {
        val (inCallMediaUsage, inCallMediaFocus) = TtsAudioManager.resolveExoAudioConfig(
            inCall = true,
            requiresCommunicationUsage = false
        )
        assertEquals(C.USAGE_MEDIA, inCallMediaUsage)
        assertTrue(inCallMediaFocus)

        val (outOfCallUsage, outOfCallFocus) = TtsAudioManager.resolveExoAudioConfig(
            inCall = false,
            requiresCommunicationUsage = true
        )
        assertEquals(C.USAGE_MEDIA, outOfCallUsage)
        assertTrue(outOfCallFocus)
    }
}
