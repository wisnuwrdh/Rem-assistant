package com.ecosystemku.assistant.data.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

enum class ToolCallMode(val key: String, val label: String) {
    AUTO("auto", "Otomatis"),
    NATIVE_TOOLS("native", "Tool Native"),
    TEXT_TAGS_ONLY("tags", "Tag Teks");

    companion object {
        fun fromKey(raw: String?): ToolCallMode {
            return entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
        }
    }
}

enum class MaxTokensPreset(val tokens: Int, val label: String) {
    COMPACT(1000, "Ringkas (1000)"),
    NORMAL(1800, "Normal (1800)"),
    LONG(3000, "Panjang (3000)");

    companion object {
        fun fromTokens(value: Int): MaxTokensPreset {
            return entries.firstOrNull { it.tokens == value } ?: NORMAL
        }
    }
}

enum class ReasoningEffortPreset(
    val key: String,
    val label: String,
    val apiValue: String?,
    val minMaxTokens: Int
) {
    AUTO("auto", "Otomatis", null, 0),
    LOW("low", "Rendah", "low", 0),
    MEDIUM("medium", "Sedang", "medium", 1800),
    HIGH("high", "Tinggi", "high", 3000);

    fun effectiveMaxTokens(configuredMaxTokens: Int): Int {
        return maxOf(configuredMaxTokens, minMaxTokens)
    }

    companion object {
        fun fromKey(raw: String?): ReasoningEffortPreset {
            return entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
        }
    }
}

@Serializable
data class LlmToolCallFunctionDto(
    val name: String = "",
    val arguments: String = "{}"
)

@Serializable
data class LlmToolCallDto(
    val id: String = "",
    val type: String = "function",
    val function: LlmToolCallFunctionDto = LlmToolCallFunctionDto()
)

@Serializable
data class LlmFunctionSchemaDto(
    val name: String,
    val description: String,
    val parameters: JsonObject
)

@Serializable
data class LlmToolDefinitionDto(
    val type: String = "function",
    val function: LlmFunctionSchemaDto
)

object RemToolDefinitions {

    private fun stringProp(desc: String, enumValues: List<String>? = null): JsonObject = buildJsonObject {
        put("type", "string")
        put("description", desc)
        if (!enumValues.isNullOrEmpty()) {
            put("enum", buildJsonArray { enumValues.forEach { add(JsonPrimitive(it)) } })
        }
    }

    private fun intProp(desc: String): JsonObject = buildJsonObject {
        put("type", "integer")
        put("description", desc)
    }

    private fun tool(
        name: String,
        description: String,
        required: List<String> = emptyList(),
        propsBuilder: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit
    ): LlmToolDefinitionDto {
        val params = buildJsonObject {
            put("type", "object")
            putJsonObject("properties", propsBuilder)
            if (required.isNotEmpty()) {
                put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
            }
        }
        return LlmToolDefinitionDto(
            type = "function",
            function = LlmFunctionSchemaDto(
                name = name,
                description = description,
                parameters = params
            )
        )
    }

    val ALL_TOOLS: List<LlmToolDefinitionDto> = listOf(
        tool(
            name = "search_archive",
            description = "Cari arsip lokal atau info perangkat secara on-demand (transaksi CuciMoney, jurnal Kronik, ide/wishlist IdeKu, bookmark LinkKu publik, habit/todo Daily OS, draf/hook KontenKu, relasi Otak Digital/KG, referensi keahlian/skill, obrolan lama, atau status perangkat battery/calendar/location/reminders/apps/music).",
            required = listOf("scope")
        ) {
            put("scope", stringProp("Scope pencarian", listOf("kronik", "linkku", "cuci", "ideku", "dailyos", "konten", "kg", "skills", "device", "chat", "all")))
            put("query", stringProp("Kata kunci atau filter terstruktur (mis. book=Personal;from=2026-07;to=2026-11;dir=in, type=Idea;status=Belum, skill=copywriting;q=headline, battery, calendar YYYY-MM-DD, location, reminders, apps [nama], music)"))
        },
        tool(
            name = "read_url",
            description = "Baca judul, deskripsi, dan cuplikan isi halaman web publik (http/https) saat pengguna meminta merangkum atau mengecek isi tautan yang dibagikan, agar bisa diringkas lalu ditawarkan simpan ke LinkKu atau IdeKu.",
            required = listOf("url")
        ) {
            put("url", stringProp("URL lengkap http/https halaman web publik yang ingin dibaca"))
        },
        tool(
            name = "manage_cucimoney",
            description = "Catat, ubah, hapus, atau transfer antar-akun transaksi CuciMoney+, serta setor atau realisasikan tabungan wishlist. Aksi 'add' boleh otomatis saat user melaporkan transaksi nyata yang sudah terjadi; JANGAN catat saat user hanya simulasi/bertanya rencana beli; untuk edit/del/transfer/wishlist wajib perintah jelas.",
            required = listOf("action")
        ) {
            put("action", stringProp("Jenis aksi", listOf("add", "edit", "del", "transfer", "save_wishlist", "realize_wishlist")))
            put("direction", stringProp("Arah transaksi (untuk add)", listOf("out", "in")))
            put("amount", intProp("Nominal rupiah bulat positif"))
            put("title", stringProp("Judul atau catatan transaksi"))
            put("category", stringProp("Nama kategori resmi CuciMoney+"))
            put("account", stringProp("Nama akun/dompet (atau akun asal untuk transfer)"))
            put("to_account", stringProp("Nama akun/dompet tujuan (khusus transfer)"))
            put("book", stringProp("Nama buku kas (mis. Personal, Bisnis)"))
            put("date", stringProp("Tanggal YYYY-MM-DD (atau hari ini/kemarin)"))
            put("target", stringProp("ID atau judul transaksi untuk edit/del"))
            put("wishlist_query", stringProp("Nama wishlist untuk save_wishlist/realize_wishlist"))
        },
        tool(
            name = "manage_dailyos",
            description = "Kelola habit dan to-do di Daily OS. Aksi 'check' boleh langsung dijalankan saat user menyatakan sudah menyelesaikan habit/to-do hari ini; JANGAN memanggil add/edit/archive/del habit atau to-do secara otomatis dari wacana biasa tanpa perintah eksplisit.",
            required = listOf("action")
        ) {
            put("action", stringProp("Jenis aksi", listOf("add_habit", "add_todo", "check", "uncheck", "edit_todo", "del_todo", "edit_habit", "archive_habit", "del_habit")))
            put("target", stringProp("ID atau nama habit/todo target"))
            put("title", stringProp("Nama habit atau judul todo"))
            put("priority", stringProp("Prioritas todo", listOf("urgent", "soon", "normal")))
            put("deadline", stringProp("Deadline YYYY-MM-DD (isi '-' untuk hapus deadline)"))
            put("item", stringProp("ID atau teks sub-task checklist bila hanya mencentang/membatalkan satu item"))
            put("category", stringProp("Kategori habit"))
            put("icon", stringProp("Nama ikon habit"))
            put("active_days", stringProp("Jadwal hari aktif habit dipisah koma 1..7 (1=Senin..7=Minggu, atau '-' untuk setiap hari)"))
        },
        tool(
            name = "manage_kronik",
            description = "Tambah, ubah, arsipkan, gabungkan, atau hapus entri jurnal Kronik (isi jurnal wajib sudut pandang orang pertama 'aku'). HANYA panggil jika user eksplisit meminta mencatat/mengubah jurnal; JANGAN menyimpan otomatis saat user sekadar curhat atau bercerita.",
            required = listOf("action")
        ) {
            put("action", stringProp("Jenis aksi", listOf("add", "edit", "del", "archive", "merge")))
            put("target", stringProp("ID, tanggal, atau judul entri target (atau sumber untuk merge)"))
            put("destination", stringProp("Target tujuan untuk merge"))
            put("title", stringProp("Judul singkat jurnal"))
            put("content", stringProp("Isi jurnal sudut pandang orang pertama"))
            put("mood", stringProp("Mood opsional ('-' untuk hapus mood saat edit)", listOf("Fokus", "Lelah", "Terinspirasi", "Berat", "Stabil", "Semangat", "Kabur", "-")))
            put("date", stringProp("Tanggal YYYY-MM-DD untuk edit"))
        },
        tool(
            name = "manage_ideku",
            description = "Kelola Idea (gagasan/proyek) dan Wishlist (barang impian) di IdeKu. HANYA panggil jika user eksplisit meminta mencatat/mengubah/mengelola; JANGAN memanggil otomatis saat user masih membahas konsep atau brainstorming ide.",
            required = listOf("action")
        ) {
            put("action", stringProp("Jenis aksi", listOf("add", "status", "edit", "archive", "merge", "del")))
            put("type", stringProp("Tipe item untuk add", listOf("Idea", "Wishlist")))
            put("target", stringProp("ID atau judul item target (atau sumber untuk merge)"))
            put("destination", stringProp("Target tujuan untuk merge"))
            put("title", stringProp("Judul ide atau nama wishlist"))
            put("category", stringProp("Kategori ide/wishlist"))
            put("priority", stringProp("Prioritas", listOf("Penting", "Nanti", "Kapan-kapan")))
            put("status", stringProp("Status baru", listOf("Belum", "Proses", "Parkir", "Selesai")))
            put("notes", stringProp("Catatan tambahan"))
            put("jalur", stringProp("Jalur eksekusi (khusus Idea)"))
            put("price", intProp("Estimasi harga rupiah (khusus Wishlist)"))
        },
        tool(
            name = "manage_linkku",
            description = "Simpan, ubah, atau hapus bookmark URL publik di LinkKu (bookmark privat tidak dapat diakses). HANYA panggil jika user eksplisit meminta menyimpan/mengubah/menghapus link; JANGAN simpan otomatis saat user sekadar mengirim URL untuk dibahas/dirangkum.",
            required = listOf("action")
        ) {
            put("action", stringProp("Jenis aksi", listOf("add", "edit", "del")))
            put("target", stringProp("ID, URL, atau judul bookmark publik target (untuk edit/del)"))
            put("url", stringProp("URL lengkap http/https (wajib untuk add, opsional untuk edit)"))
            put("title", stringProp("Judul singkat bookmark"))
            put("note", stringProp("Catatan opsional (isi '-' untuk hapus catatan saat edit)"))
            put("category", stringProp("Nama kategori LinkKu publik (isi '-' untuk kosongkan kategori saat edit)"))
            put("tags", stringProp("Tag dipisahkan koma, mis. ai,belajar (isi '-' untuk hapus semua tag saat edit)"))
        },
        tool(
            name = "manage_konten",
            description = "Kelola modul KontenKu: draf konten, status (IDEA/SCRIPTING/READY/PUBLISHED), jadwal tayang, Bank Hook, learning pasca-tayang, atau review Keep/Stop/Iterate. HANYA panggil jika user eksplisit meminta menyimpan/mengubah ke KontenKu; saat masih brainstorming, bahas dulu lalu tawarkan.",
            required = listOf("action")
        ) {
            put("action", stringProp("Jenis aksi KontenKu", listOf("add_draft", "edit_draft", "set_status", "schedule", "add_hook", "log_learning", "log_review")))
            put("target", stringProp("ID atau judul draf konten target (untuk edit_draft, set_status, schedule, log_learning)"))
            put("title", stringProp("Judul draf konten (wajib untuk add_draft, opsional untuk edit_draft)"))
            put("platform", stringProp("Platform konten (mis. TikTok, Instagram, Threads, X, YouTube)"))
            put("format", stringProp("Format konten (mis. Video, Reels, Carousel, Foto, Thread, Post, Shorts)"))
            put("pillar", stringProp("Pilar konten"))
            put("funnel", stringProp("Tahap funnel konten", listOf("TOFU", "MOFU", "BOFU")))
            put("status", stringProp("Status draf konten (untuk set_status)", listOf("IDEA", "SCRIPTING", "READY", "PUBLISHED")))
            put("hook", stringProp("Kalimat hook pembuka draf"))
            put("body", stringProp("Isi naskah / poin utama draf"))
            put("cta", stringProp("Call-to-Action (CTA) draf"))
            put("scheduled_date", stringProp("Tanggal tayang YYYY-MM-DD (atau hari ini/besok/lusa, atau '-' untuk hapus jadwal)"))
            put("pattern", stringProp("Pola hook untuk add_hook", listOf("CURIOSITY", "CONTRARIAN", "PAIN_POINT", "STORY", "OTHER")))
            put("hook_text", stringProp("Teks hook untuk disimpan ke Bank Hook (wajib untuk add_hook)"))
            put("source_url", stringProp("URL referensi sumber hook (opsional untuk add_hook)"))
            put("notes", stringProp("Catatan tambahan hook (opsional untuk add_hook)"))
            put("learning_note", stringProp("Pelajaran / insight pasca-tayang (untuk log_learning)"))
            put("actual_note", stringProp("Catatan performa aktual seperti views/save/comment (untuk log_learning)"))
            put("kept", stringProp("Hal yang berhasil dipertahankan, dipisah koma/titik koma atau array (untuk log_review)"))
            put("stopped", stringProp("Hal yang dihentikan, dipisah koma/titik koma atau array (untuk log_review)"))
            put("iterate", stringProp("Hal yang perlu diuji ulang/iterasi, dipisah koma/titik koma atau array (untuk log_review)"))
            put("summary", stringProp("Ringkasan evaluasi mingguan Keep/Stop/Iterate (untuk log_review)"))
        },
        tool(
            name = "manage_memory_kg",
            description = "Simpan/hapus memori personal, susun ulang Ringkasan Memori naratif di halaman Memori, atau perbarui/arsipkan/gabungkan simpul Otak Digital (Knowledge Graph). HANYA panggil jika user secara eksplisit meminta atau mengonfirmasi perubahan tersebut.",
            required = listOf("action")
        ) {
            put("action", stringProp("Jenis aksi", listOf("memory_set", "memory_del", "memory_summarize", "kg_update", "kg_archive", "kg_merge")))
            put("category", stringProp("Kategori memory_set", listOf("identitas", "preferensi", "kebiasaan", "tujuan", "catatan")))
            put("fact_key", stringProp("Kunci snake_case singkat untuk memory_set"))
            put("fact_value", stringProp("Nilai fakta ringkas untuk memory_set"))
            put("target", stringProp("Target key/query/ID/label simpul"))
            put("destination", stringProp("Simpul tujuan untuk kg_merge"))
            put("label", stringProp("Label baru untuk kg_update"))
            put("summary", stringProp("Ringkasan baru untuk kg_update"))
            put("node_type", stringProp("Tipe simpul untuk kg_update"))
            put("reason", stringProp("Alasan perubahan"))
        },
        tool(
            name = "device_action",
            description = "Jalankan aksi perangkat Android (alarm/timer, pengingat lokal Rem, batalkan pengingat, acara kalender, buka app, setelan sistem, putar suara alam dengan durasi menit/jam atau matikan suara alam, ganti kostum Rem, ubah efek partikel panggung, tampilkan/sembunyikan panggung Rem, putar atau hentikan/jeda/ganti musik & audiobook, akhiri panggilan telepon Rem, buka URL, bagikan teks). HANYA panggil jika user secara eksplisit memerintahkan aksi tersebut; JANGAN dijalankan saat user sekadar bercerita atau bercanda.",
            required = listOf("action")
        ) {
            put("action", stringProp("Jenis aksi perangkat", listOf("alarm", "timer", "reminder", "del_reminder", "cal_add", "open_app", "open_settings", "play_ambient", "stop_ambient", "set_costume", "set_particle", "set_stage", "play_music", "stop_media", "pause_media", "resume_media", "next_media", "prev_media", "end_call", "open_url", "share")))
            put("time", stringProp("Jam HH:mm (untuk alarm/reminder/cal_add mulai)"))
            put("end_time", stringProp("Jam selesai HH:mm (untuk cal_add)"))
            put("date", stringProp("Tanggal YYYY-MM-DD atau hari_ini/besok/lusa"))
            put("duration", stringProp("Durasi timer atau suara alam seperti 25m, 90s, 1h, 2 jam, 1 jam 30 menit, atau 0 untuk tanpa batas"))
            put("density", stringProp("Kepadatan partikel panggung: tipis, sedang, atau lebat (untuk set_particle)"))
            put("title", stringProp("Label/pesan/judul acara/judul lagu/nama folder musik atau preset suara alam"))
            put("app_name", stringProp("Nama aplikasi terpasang untuk open_app (mis. WhatsApp, WA Business, YouTube)"))
            put("location", stringProp("Lokasi acara kalender"))
            put("description", stringProp("Catatan acara kalender"))
            put("url", stringProp("URL http/https untuk open_url"))
            put("text", stringProp("Teks untuk share"))
            put("target", stringProp("ID/kata kunci pengingat (del_reminder), nama aplikasi (open_app), preset/kanal suara alam (play_ambient), nama kostum Rem (set_costume), nama efek partikel atau 'mati' (set_particle: sakura, daun hijau, daun gugur, hujan, salju, gelembung, kunang-kunang, bara, bintang, bokeh, mati), status panggung (set_stage: tampil/sembunyi), judul/artis/folder musik (play_music), atau bagian setelan sistem (open_settings)"))
        },
        tool(
            name = "load_skill",
            description = "Muat panduan lengkap (SKILL.md) dan daftar/cuplikan referensi suatu keahlian saat permintaan Tuan sesuai dengan deskripsi keahlian di Daftar Keahlian Terpasang.",
            required = listOf("skill_id")
        ) {
            put("skill_id", stringProp("ID/slug keahlian dari Daftar Keahlian Terpasang (mis. cucimoney-financial-advisor)"))
            put("query", stringProp("Opsional: kata kunci atau nama file referensi untuk mengambil cuplikan referensi relevan"))
        },
        tool(
            name = "read_document",
            description = "Baca bagian lanjutan, daftar isi, atau cari kata kunci di dalam file lampiran .json atau .md yang diunggah Tuan pada obrolan ini.",
            required = emptyList()
        ) {
            put("file", stringProp("Nama file lampiran (.json atau .md). Opsional jika hanya ada 1 dokumen."))
            put("chunk", stringProp("Nomor bagian 1-based atau rentang singkat (mis. '2' atau '2-3') untuk membaca lanjutan dokumen panjang."))
            put("query", stringProp("Kata kunci atau topik yang ingin dicari di dalam isi dokumen."))
        },
        tool(
            name = "stress_test",
            description = "Jalankan simulasi dampak keputusan 30-90 hari secara deterministik (beli tunai/cicil/tunda, proyek baru, target konten, atau trade-off uang vs waktu) tanpa mengubah data. Jika skenario melibatkan uang dan terdapat >1 buku CuciMoney+ sementara buku belum disebut, tanyakan dulu nama buku via [CHOICES:single|...] sebelum memanggil tool ini.",
            required = listOf("title")
        ) {
            put("title", stringProp("Judul singkat skenario keputusan yang diuji"))
            put("book", stringProp("Nama atau ID buku CuciMoney+ (mis. Personal atau Bisnis)"))
            put("spend", intProp("Nominal pengeluaran satu kali dalam rupiah (mis. beli tunai)"))
            put("monthly_cost", intProp("Tambahan pengeluaran/cicilan bulanan dalam rupiah"))
            put("monthly_income", intProp("Tambahan pemasukan bulanan dalam rupiah"))
            put("delay_months", intProp("Tunda mulai skenario berapa bulan (0, 1, 2, ...)"))
            put("projects", intProp("Tambahan jumlah proyek aktif Proses di IdeKu (mis. 1)"))
            put("hours", intProp("Tambahan jam kerja/komitmen per minggu (angka desimal/bulat)"))
            put("todos", intProp("Tambahan jumlah to-do per minggu di Daily OS"))
            put("content_target", intProp("Target jumlah konten tayang per minggu di KontenKu (1..7)"))
            put("exclude_wishlist", stringProp("Opsional: nama/ID wishlist yang sedang diuji beli agar tidak dihitung sebagai wishlist lain yang tertunda"))
            put("horizon", intProp("Horizon simulasi dalam hari: 30, 60 (default), atau 90"))
        },
        tool(
            name = "manage_skill",
            description = "Buat atau perbarui skill Rem (SKILL.md) beserta file referensi Markdown-nya (references/*.md), atau tambahkan bagian referensi baru ke skill yang sudah ada. HANYA panggil setelah rancangan disetujui atau diminta eksplisit menyimpan referensi.",
            required = listOf("action")
        ) {
            put("action", stringProp("Jenis aksi skill", listOf("create_skill", "update_skill", "append_reference", "replace_reference")))
            put("slug", stringProp("Identifier kebab-case skill (mis. copywriting-jualan)"))
            put("title", stringProp("Judul skill yang mudah dibaca"))
            put("description", stringProp("Ringkasan 1 kalimat kapan skill ini aktif"))
            put("triggers", stringProp("Daftar kata kunci pemicu dipisah koma (mis. copywriting, headline, iklan)"))
            put("negative_triggers", stringProp("Opsional: kata pengecualian dipisah koma agar skill tidak aktif di topik tertentu"))
            put("modules", stringProp("Modul aplikasi terkait dipisah koma: kronik, linkku, cuci, ideku, dailyos, kontenku, kg, device, atau none"))
            put("instructions", stringProp("Isi instruksi SKILL.md ringkas (<= 1300-2200 karakter) dalam Markdown terstruktur (#, ##, aturan main, pantangan); pindahkan detail panjang ke ref_content"))
            put("ref_filename", stringProp("Nama file referensi .md (mis. hook-formulas.md)"))
            put("ref_title", stringProp("Judul sub-bagian saat menambah referensi"))
            put("ref_content", stringProp("Isi referensi Markdown yang padat dan mandiri"))
        }
    )

    val READ_ONLY_TOOLS: List<LlmToolDefinitionDto> = ALL_TOOLS.filter {
        it.function.name == "search_archive" || it.function.name == "read_url"
    }

    private val TEMPORARY_TOOLS: List<LlmToolDefinitionDto> = ALL_TOOLS.filter {
        it.function.name == "search_archive" ||
            it.function.name == "read_url" ||
            it.function.name == "stress_test" ||
            it.function.name == "load_skill" ||
            it.function.name == "read_document"
    }

    fun toolsForContext(
        isTemporary: Boolean,
        includeManageSkill: Boolean,
        includeReadDocument: Boolean = false
    ): List<LlmToolDefinitionDto> {
        val base = if (isTemporary) {
            TEMPORARY_TOOLS
        } else if (includeManageSkill) {
            ALL_TOOLS
        } else {
            ALL_TOOLS.filter { it.function.name != "manage_skill" }
        }
        return if (includeReadDocument) {
            base
        } else {
            base.filter { it.function.name != "read_document" }
        }
    }
}
