package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class RemVoiceClipSelectorTest {

    @Test
    fun allReferencedChatClipsExistInAssetsWhenAvailable() {
        val audioDir = File("src/main/assets/live2d/characters/rem/audio")
        if (!audioDir.isDirectory) return

        val referencedChatClips = buildSet {
            addAll(RemVoiceClipSelector.ACK_CLIPS)
            add("ack_2.mp3")
            addAll(RemVoiceClipSelector.ACTION_DONE_CLIPS)
            addAll(RemVoiceClipSelector.ACTION_WISHLIST_CLIPS)
            addAll(RemVoiceClipSelector.ACTION_WARN_CLIPS)
            addAll(RemVoiceClipSelector.CHOICES_CLIPS)
            addAll(RemVoiceClipSelector.GREET_MORNING_CLIPS)
            addAll(RemVoiceClipSelector.GREET_AFTERNOON_CLIPS)
            addAll(RemVoiceClipSelector.GREET_NIGHT_CLIPS)
            addAll(RemVoiceClipSelector.GREET_RETURN_CLIPS)
            addAll(RemVoiceClipSelector.THANKS_CLIPS)
            addAll(RemVoiceClipSelector.GOODNIGHT_CLIPS)
            addAll(RemVoiceClipSelector.EXPLAIN_CLIPS)
            addAll(RemVoiceClipSelector.SMILE_CLIPS)
            addAll(RemVoiceClipSelector.NEUTRAL_CLIPS)
            addAll(RemVoiceClipSelector.SAD_CLIPS)
            addAll(RemVoiceClipSelector.CRY_CLIPS)
            addAll(RemVoiceClipSelector.UPSET_CLIPS)
            addAll(RemVoiceClipSelector.ENCOURAGE_CLIPS)
            addAll(RemVoiceClipSelector.HAPPY_CLIPS)
            addAll(RemVoiceClipSelector.APPEAL_CLIPS)
            addAll(RemVoiceClipSelector.PROUD_CLIPS)
            addAll(RemVoiceClipSelector.SERIOUS_CLIPS)
            addAll(RemVoiceClipSelector.ANGRY_CLIPS)
            addAll(RemVoiceClipSelector.DOUBT_CLIPS)
            addAll(RemVoiceClipSelector.PUZZLE_CLIPS)
            addAll(RemVoiceClipSelector.SURPRISE_CLIPS)
            addAll(RemVoiceClipSelector.SHAME_CLIPS)
            addAll(RemVoiceClipSelector.NERVOUS_CLIPS)
            addAll(RemVoiceClipSelector.SLEEPY_CLIPS)
        }
        assertEquals(97, referencedChatClips.size)
        referencedChatClips.forEach { fname ->
            assertTrue("Missing asset clip: $fname", File(audioDir, fname).isFile)
        }

        val mp3Count = audioDir.listFiles { _, name -> name.endsWith(".mp3") }?.size ?: 0
        assertEquals(RemVoiceClipSelector.TOTAL_BUNDLED_CLIPS, mp3Count)
    }

    @Test
    fun resolveCandidatePoolSeparatesExplainChoicesWarnAndEncourage() {
        assertEquals(
            RemVoiceClipSelector.EXPLAIN_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(userMessage = "jelasin budget", expression = "explain")
            )
        )
        assertEquals(
            RemVoiceClipSelector.CHOICES_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(
                    userMessage = "catat pengeluaran",
                    expression = "smile",
                    hasChoices = true
                )
            )
        )
        assertEquals(
            RemVoiceClipSelector.ACTION_WARN_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(
                    userMessage = "hapus catatan",
                    expression = "serious",
                    didWarn = true
                )
            )
        )
        assertEquals(
            RemVoiceClipSelector.ENCOURAGE_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(
                    userMessage = "aku lagi capek",
                    replyText = "Semangat ya Tuan, Rem percaya Tuan pasti bisa melewatinya.",
                    expression = "appeal"
                )
            )
        )
        assertEquals(
            RemVoiceClipSelector.APPEAL_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(
                    userMessage = "ayo gas kerjain",
                    replyText = "Serahkan saja pada Rem, Tuan.",
                    expression = "appeal"
                )
            )
        )
        assertEquals(
            RemVoiceClipSelector.CRY_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(userMessage = "hari ini berat banget rem", expression = "cry")
            )
        )
        assertEquals(
            RemVoiceClipSelector.SLEEPY_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(userMessage = "masih lembur nih", expression = "sleepy")
            )
        )
        assertEquals(
            RemVoiceClipSelector.GREET_RETURN_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(
                    userMessage = "halo rem",
                    isFirstTurn = true,
                    isReturnAfterGap = true
                )
            )
        )
        assertEquals(
            RemVoiceClipSelector.GREET_MORNING_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(
                    userMessage = "halo",
                    isFirstTurn = true,
                    isReturnAfterGap = false,
                    hourOfDay = 8
                )
            )
        )
        assertEquals(
            RemVoiceClipSelector.ACK_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(userMessage = "oke rem")
            )
        )
    }

    @Test
    fun resolveCandidatePoolKeepsStrongEmotionOverChoices() {
        assertEquals(
            RemVoiceClipSelector.SAD_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(
                    userMessage = "lagi sedih",
                    expression = "sad",
                    hasChoices = true
                )
            )
        )
        assertEquals(
            RemVoiceClipSelector.UPSET_CLIPS,
            RemVoiceClipSelector.resolveCandidatePool(
                ChatVoiceClipContext(
                    userMessage = "tadi ngobrol sama AI lain",
                    expression = "upset",
                    hasChoices = true
                )
            )
        )
    }

    @Test
    fun pickWithoutRecentRepeatAvoidsBackToBackDuplicatesEvenForSmallPools() {
        val rng = Random(42)
        val recent = ArrayDeque<String>()
        val twoPool = listOf("a.mp3", "b.mp3")
        var prev: String? = null
        repeat(10) {
            val picked = RemVoiceClipSelector.pickWithoutRecentRepeat(
                pool = twoPool,
                recentKeys = recent,
                maxHistory = 5,
                random = rng
            ) { it }
            if (prev != null) {
                assertNotEquals(prev, picked)
            }
            prev = picked
        }

        val largeRecent = ArrayDeque<String>()
        val sixPool = RemVoiceClipSelector.EXPLAIN_CLIPS
        val seen = mutableSetOf<String>()
        repeat(6) {
            val picked = RemVoiceClipSelector.pickWithoutRecentRepeat(
                pool = sixPool,
                recentKeys = largeRecent,
                maxHistory = 5,
                random = rng
            ) { it }
            seen += picked
        }
        assertEquals(6, seen.size)
    }
}
