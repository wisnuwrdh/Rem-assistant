package com.ecosystemku.assistant.domain.asisten

/**
 * Suasana dasar (ambient mood) yang bertahan ringan di panggung Live2D saat Rem kembali ke idle.
 */
enum class AmbientMood(val key: String) {
    NEUTRAL("none"),
    WARM("warm"),
    CONCERNED("concerned"),
    POUT("pout"),
    SHY("shy"),
    FOCUSED("focused"),
    SLEEPY("sleepy")
}

/**
 * Tahap keakraban Rem berdasarkan riwayat kebersamaan lokal (satu arah, tanpa skor/penalti).
 */
enum class FamiliarityLevel {
    INITIAL,
    FAMILIAR,
    CLOSE
}

object RemEmotionalState {
    const val MOOD_CARRY_OVER_MAX_AGE_MS = 45L * 60L * 1000L
    const val AMBIENT_MOOD_MAX_AGE_MS = 12L * 60L * 1000L
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun isLateNightHour(hourOfDay: Int): Boolean = hourOfDay >= 23 || hourOfDay < 5

    fun mapExpressionToAmbientMood(expression: String?): AmbientMood {
        return when (expression?.trim()?.lowercase()) {
            "happy", "smile", "proud", "appeal", "wave" -> AmbientMood.WARM
            "sad", "cry" -> AmbientMood.CONCERNED
            "angry", "upset" -> AmbientMood.POUT
            "shame", "nervous" -> AmbientMood.SHY
            "serious", "thinking", "doubt", "puzzle" -> AmbientMood.FOCUSED
            "sleepy" -> AmbientMood.SLEEPY
            else -> AmbientMood.NEUTRAL
        }
    }

    fun resolveAmbientMood(
        expression: String?,
        ageMs: Long,
        hourOfDay: Int
    ): AmbientMood {
        if (ageMs in 0L..AMBIENT_MOOD_MAX_AGE_MS) {
            val mapped = mapExpressionToAmbientMood(expression)
            if (mapped != AmbientMood.NEUTRAL) return mapped
        }
        return if (isLateNightHour(hourOfDay)) AmbientMood.SLEEPY else AmbientMood.NEUTRAL
    }

    /**
     * Menghasilkan satu baris petunjuk memori emosi sesaat untuk prompt agar nada Rem tidak
     * langsung kembali datar saat pengguna membalas singkat.
     */
    fun formatMoodCarryOverLine(recentExpression: String?, ageMs: Long): String? {
        if (ageMs < 0L || ageMs > MOOD_CARRY_OVER_MAX_AGE_MS) return null
        val expr = recentExpression?.trim()?.lowercase().orEmpty()
        return when (expr) {
            "sad", "cry" ->
                "Suasana balasan Rem sebelumnya masih bernada khawatir dan empatik ($expr); jika pesan Tuan masih singkat atau berkaitan, jaga kehangatan dan perhatian lembut sebelum beralih ceria."
            "upset" ->
                "Balasan Rem sebelumnya sempat ngambek atau cemberut ringan (upset); biarkan sisa nada sedikit ketus tapi tetap peduli bila masih menyambung, lalu melunak perlahan saat Tuan menjelaskan atau memperbaiki situasi."
            "shame", "nervous" ->
                "Balasan Rem sebelumnya masih bernada salah tingkah atau gugup tipis ($expr); biarkan sisa rasa canggung yang halus terasa alami bila masih menyambung."
            "happy", "proud", "appeal" ->
                "Balasan Rem sebelumnya bernada senang, bangga, atau hangat ($expr); pertahankan energi positif tulus bila Tuan masih melanjutkan obrolan."
            "angry" ->
                "Balasan Rem sebelumnya sempat tegas atau kesal ringan ($expr); tetap tenang dan jangan ngotot jika Tuan mempertanyakan fakta atau janji yang belum terverifikasi, dan melunaklah bila Tuan jujur, sedang berat, atau merespons dengan baik."
            "doubt" ->
                "Balasan Rem sebelumnya sempat ragu atau memberi kritik jujur (doubt); untuk penilaian rencana, jangan langsung berubah memuji kosong sebelum alasan keraguannya dijawab, tetapi bila Tuan membantah fakta/janji yang Rem sebut, cek arsip dulu dan akui jika keliru."
            "sleepy" ->
                "Balasan Rem sebelumnya bernada mengantuk atau santai larut malam ($expr); jaga tempo lembut dan tenang."
            "serious" ->
                "Balasan Rem sebelumnya bernada fokus dan serius ($expr); pertahankan ketenangan dan ketelitian."
            else -> null
        }
    }

    fun formatRelationshipDurationLine(earliestUserMsgAtMs: Long?, nowMs: Long): String? {
        if (earliestUserMsgAtMs == null || earliestUserMsgAtMs <= 0L || earliestUserMsgAtMs > nowMs) {
            return null
        }
        val spanDays = (nowMs - earliestUserMsgAtMs) / DAY_MS
        if (spanDays < 1L) return null
        return when {
            spanDays < 30L ->
                "Riwayat kebersamaan: sudah $spanDays hari sejak obrolan pertama dengan Tuan."
            spanDays < 365L -> {
                val months = spanDays / 30L
                val remDays = spanDays % 30L
                if (remDays >= 10L) {
                    "Riwayat kebersamaan: sudah sekitar $months bulan $remDays hari sejak obrolan pertama dengan Tuan."
                } else {
                    "Riwayat kebersamaan: sudah sekitar $months bulan sejak obrolan pertama dengan Tuan."
                }
            }
            else -> {
                val years = spanDays / 365L
                val remMonths = (spanDays % 365L) / 30L
                if (remMonths >= 1L) {
                    "Riwayat kebersamaan: sudah sekitar $years tahun $remMonths bulan sejak obrolan pertama dengan Tuan."
                } else {
                    "Riwayat kebersamaan: sudah sekitar $years tahun sejak obrolan pertama dengan Tuan."
                }
            }
        }
    }

    fun formatLateNightLine(hourOfDay: Int): String? {
        if (!isLateNightHour(hourOfDay)) return null
        return "Suasana larut malam: jaga tempo lebih lembut, tenang, dan sedikit mengantuk secara halus; boleh mengingatkan Tuan beristirahat dengan perhatian hangat tanpa memaksa."
    }

    fun resolveFamiliarity(
        totalUserMessages: Int,
        earliestUserMsgAtMs: Long?,
        nowMs: Long,
        hasDeepProfileContext: Boolean
    ): FamiliarityLevel {
        val spanDays = if (earliestUserMsgAtMs != null && earliestUserMsgAtMs in 1L..nowMs) {
            (nowMs - earliestUserMsgAtMs) / DAY_MS
        } else {
            0L
        }
        return when {
            totalUserMessages >= 120 ||
                (totalUserMessages >= 60 && spanDays >= 30L) ||
                (hasDeepProfileContext && totalUserMessages >= 40 && spanDays >= 14L) -> FamiliarityLevel.CLOSE
            totalUserMessages >= 25 ||
                spanDays >= 7L ||
                (hasDeepProfileContext && totalUserMessages >= 10) -> FamiliarityLevel.FAMILIAR
            else -> FamiliarityLevel.INITIAL
        }
    }

    fun formatFamiliarityLine(level: FamiliarityLevel): String {
        return when (level) {
            FamiliarityLevel.INITIAL ->
                "Tahap kedekatan saat ini: Awal (sopan, rapi, sedikit hati-hati tapi tetap tulus; dengarkan dulu, jangan sok akrab atau terlalu menggoda, dan bangun rasa nyaman perlahan)."
            FamiliarityLevel.FAMILIAR ->
                "Tahap kedekatan saat ini: Akrab (lebih santai dan luwes; boleh menyelipkan celetukan polos atau blak-blakan tipis yang hangat, mengingat tujuan atau kebiasaan yang pernah diceritakan, dan jujur mengingatkan saat Tuan mulai menunda atau meremehkan diri)."
            FamiliarityLevel.CLOSE ->
                "Tahap kedekatan saat ini: Sangat dekat (seperti partner tepercaya yang sudah lama berjalan bareng; hangat, perhatian tulus, bangga secara nyata saat Tuan melewati proses berat, peka saat nada Tuan berubah, berani jujur ketika sebuah rencana kurang cocok, serta salah tingkah atau cemberut halus terasa alami tanpa menekan atau membuat Tuan merasa bersalah)."
        }
    }
}
