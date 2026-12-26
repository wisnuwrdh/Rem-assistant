package com.ecosystemku.assistant.data.search

import java.util.Locale
import kotlin.math.min

/**
 * Ekspansi kueri, normalisasi imbuhan ringan bahasa Indonesia, ekspansi sinonim lintas-modul,
 * serta pembangunan ekspresi MATCH SQLite FTS4 yang aman dari karakter operator.
 */
object IndonesianQueryExpander {

    private val STOPWORDS = setOf(
        "yang", "dan", "atau", "untuk", "dengan", "karena", "dari", "pada", "saat",
        "dalam", "tentang", "merasa", "rasa", "selalu", "sering", "sangat", "lebih",
        "kurang", "buat", "agar", "supaya", "jika", "bila", "kalau", "itu", "ini",
        "aku", "saya", "kamu", "rem", "tuan", "nona", "apa", "gimana", "bagaimana",
        "kenapa", "kapan", "dimana", "mana", "yang", "nya", "sih", "dong", "deh", "ya",
        "sudah", "udah", "belum", "lagi", "masih", "bisa", "mau", "ingin", "perlu",
        "the", "and", "for", "with", "that", "this", "from", "what", "when", "why"
    )

    private val SYNONYM_GROUPS: List<List<String>> = listOf(
        listOf("uang", "duit", "dana", "finansial", "keuangan", "saldo", "budget", "anggaran"),
        listOf("keluar", "pengeluaran", "belanja", "jajan", "bayar", "beli", "boros", "pengeluarannya"),
        listOf("masuk", "pemasukan", "gaji", "pendapatan", "income", "penghasilan", "omzet"),
        listOf("tabung", "tabungan", "nabung", "simpan", "wishlist", "celengan"),
        listOf("stres", "stress", "tekanan", "tertekan", "beban", "berat", "overwhelm", "penat"),
        listOf("cemas", "khawatir", "gelisah", "overthinking", "panik", "takut", "waswas"),
        listOf("lelah", "capek", "letih", "burnout", "lesu", "ngantuk", "exhausted"),
        listOf("sedih", "down", "galau", "kecewa", "murung", "nangis", "bete"),
        listOf("senang", "bahagia", "semangat", "termotivasi", "terinspirasi", "lega", "puas"),
        listOf("tidur", "begadang", "istirahat", "insomnia", "larut", "malam"),
        listOf("kerja", "pekerjaan", "karier", "karir", "kantor", "proyek", "project", "deadline"),
        listOf("tugas", "todo", "kerjaan", "task", "checklist"),
        listOf("kebiasaan", "habit", "rutinitas", "konsisten", "streak", "jadwal"),
        listOf("olahraga", "gym", "lari", "jogging", "workout", "fitness", "sehat"),
        listOf("belajar", "studi", "riset", "baca", "kursus", "latihan", "skill"),
        listOf("ide", "gagasan", "konsep", "rencana", "inovasi", "fitur"),
        listOf("jurnal", "kronik", "catatan", "diary", "refleksi", "curhat"),
        listOf("marketing", "pemasaran", "promosi", "kampanye", "campaign", "iklan", "ads", "branding", "awareness"),
        listOf("funnel", "corong", "konversi", "conversion", "tofu", "mofu", "bofu", "traffic", "trafik", "leads", "prospek"),
        listOf("sales", "penjualan", "closing", "deal", "jualan", "jual", "pipeline", "followup", "ghosting"),
        listOf("harga", "pricing", "diskon", "tarif", "bundling", "mahal", "murah"),
        listOf("negosiasi", "negotiation", "tawar", "nawar", "batna", "konsesi", "sepakat"),
        listOf("keberatan", "objection", "penolakan", "ragu", "bimbang"),
        listOf("persuasi", "persuasion", "psikologi", "anchoring", "bias", "scarcity", "urgency", "framing"),
        listOf("copywriting", "headline", "hook", "offer", "penawaran", "cta", "naskah", "landing", "caption"),
        listOf("pelanggan", "customer", "klien", "audiens", "client", "audience", "konsumen", "pembeli", "buyer", "pasar", "market"),
        listOf("bisnis", "business", "margin", "profit", "laba", "untung", "modal", "cac", "ltv", "roi", "positioning"),
        listOf("roas", "ctr", "cpc", "cpa", "cpm", "impresi", "retargeting"),
        listOf("retensi", "retention", "churn", "loyalitas", "repeat", "langganan")
    )

    private val SYNONYM_CANON: Map<String, String> = buildMap {
        SYNONYM_GROUPS.forEach { group ->
            val canon = group.first()
            group.forEach { term ->
                putIfAbsent(term, canon)
            }
        }
    }

    private val CANON_TO_GROUP: Map<String, Set<String>> = buildMap {
        SYNONYM_GROUPS.forEach { group ->
            val canon = group.first()
            put(canon, group.toSet())
        }
    }

    private val PREFIXES = listOf("meng", "meny", "mend", "ment", "mem", "men", "peng", "peny", "pem", "pen", "ber", "ter", "per", "di", "ke", "se", "me", "pe")
    private val SUFFIXES = listOf("kannya", "annya", "nya", "kan", "an", "lah", "kah")

    fun stemIndonesian(rawToken: String): String {
        var word = rawToken.lowercase(Locale.ROOT).trim()
        if (word.length < 5) return word

        for (suf in SUFFIXES) {
            if (word.endsWith(suf) && word.length - suf.length >= 4) {
                word = word.dropLast(suf.length)
                break
            }
        }
        if (word.length >= 5) {
            for (pref in PREFIXES) {
                if (word.startsWith(pref) && word.length - pref.length >= 4) {
                    val stripped = word.removePrefix(pref)
                    word = when {
                        pref == "meny" || pref == "peny" -> "s$stripped"
                        pref == "meng" && stripped.startsWith("a") -> stripped
                        else -> stripped
                    }
                    break
                }
            }
        }
        return word
    }

    fun canonicalizeToken(token: String): String {
        val lower = token.lowercase(Locale.ROOT).trim()
        SYNONYM_CANON[lower]?.let { return it }
        val stemmed = stemIndonesian(lower)
        SYNONYM_CANON[stemmed]?.let { return it }
        return stemmed
    }

    fun extractQueryTokens(text: String): List<String> {
        return text.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in STOPWORDS }
            .distinct()
    }

    fun semanticTokens(text: String): Set<String> {
        return text.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STOPWORDS }
            .map { canonicalizeToken(it) }
            .filter { it.length >= 2 }
            .toSet()
    }

    fun expandTokens(text: String, maxExpandedTerms: Int = 18): Set<String> {
        val base = extractQueryTokens(text)
        if (base.isEmpty()) return emptySet()
        val out = linkedSetOf<String>()
        for (tok in base) {
            out.add(tok)
            val stem = stemIndonesian(tok)
            if (stem.length >= 3) out.add(stem)
            val canon = SYNONYM_CANON[tok] ?: SYNONYM_CANON[stem]
            if (canon != null) {
                out.add(canon)
                CANON_TO_GROUP[canon]?.take(4)?.forEach { syn ->
                    if (syn.length >= 3) out.add(syn)
                }
            }
            if (out.size >= maxExpandedTerms) break
        }
        return out.take(maxExpandedTerms).toSet()
    }

    /**
     * Membuat ekspresi SQLite FTS4 MATCH yang aman dari karakter operator.
     * SQLite FTS4 tidak mengeksekusi `"kata"* OR "kata2"*` secara benar di parser standar,
     * sehingga token alfanumerik aman langsung diformat sebagai `kata* OR kata2*`.
     */
    fun buildFts4MatchQuery(rawQuery: String, maxTerms: Int = 12): String {
        val expanded = expandTokens(rawQuery, maxExpandedTerms = maxTerms)
        if (expanded.isEmpty()) return ""
        val reservedFtsOps = setOf("or", "and", "not", "near")
        return expanded.mapNotNull { term ->
            val safe = term.replace(Regex("[^a-z0-9]"), "")
            when {
                safe in reservedFtsOps -> null
                safe.length >= 3 -> "${safe}*"
                safe.length == 2 -> safe
                else -> null
            }
        }.distinct().joinToString(" OR ")
    }

    /**
     * Kemiripan character-trigram Dice (0f..1f) sebagai fallback untuk frasa pendek / salah ketik ringan.
     */
    fun characterTrigramDice(a: String, b: String): Float {
        val ca = a.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
        val cb = b.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
        if (ca.length < 3 || cb.length < 3) return 0f
        if (ca == cb) return 1f
        val triA = trigrams(ca)
        val triB = trigrams(cb)
        if (triA.isEmpty() || triB.isEmpty()) return 0f
        val inter = triA.count { it in triB }
        return (2f * inter.toFloat()) / (triA.size + triB.size).toFloat()
    }

    private fun trigrams(s: String): Set<String> {
        if (s.length < 3) return emptySet()
        val out = HashSet<String>(min(s.length, 64))
        for (i in 0..(s.length - 3)) {
            out.add(s.substring(i, i + 3))
        }
        return out
    }
}
