# Desain Skill `marketing-consultant` (`INTERNAL`)

**Tanggal:** 2026-12-26  
**Pendekatan:** Pendekatan B — 1 skill terpadu di penyimpanan internal (`filesDir/skills/marketing-consultant/`), diunggah lewat **Setelan → Keahlian & Referensi**.

## Tujuan & Alasan
Pengguna sedang fokus mendalami bidang marketing dan membutuhkan Rem sebagai **konsultan & sparring partner** yang mencakup **marketing, sales, psikologi, persuasi, negosiasi, dan bisnis**. Sebelumnya jawaban Rem terasa generik dan memicu keraguan. Skill ini harus membuat Rem paham konteks praktisi, tajam dalam mengkritik asumsi lemah, dan tidak halusinasi.

## Non-Goals & Anti-Goals
- Bukan pengganti [`kontenku-strategist`](../../../android/app/src/main/assets/skills/kontenku-strategist.md) (eksekusi hook/skrip Reels/TikTok, bedah screenshot insight, jadwal posting harian).
- Bukan pengganti [`cucimoney-financial-advisor`](../../../android/app/src/main/assets/skills/cucimoney-financial-advisor.md) (arus kas pribadi) atau `future-stress-test`.
- Bukan dump 53 skill terpisah dari `coreyhaines31/marketingskills` (akan melampaui batas katalog Layer 1 `take(25)` dan membawa instruksi khusus SaaS/coding-agent yang tidak relevan).
- Tidak boleh mengarang angka, studi kasus, testimoni, atau klaim kompetitor.

## Batasan Sistem Rem (Sudah Diperbarui)
- `SKILL.md` aktif dibatasi `3.400` karakter (target `body <= 2.200` karakter agar aman jika jalan bersama 1 skill lain).
- `MarkdownReferenceChunker` memotong file `references/*.md` per heading `H1–H3` di batas `1.100` karakter; setiap subjudul dirancang mandiri `<= 1.000` karakter dengan kata kunci dwibahasa (ID/EN).
- Pre-retrieval mengambil maks `5` potongan (`3.200` karakter) dari FTS4 + fallback `400` chunk; `load_skill` / `[SEARCH:skills|...]` membaca hingga `3.600` karakter.
- `INTERNAL` otomatis masuk backup ZIP (`SkillBackupCodec`), namun tidak memakai folder SAF eksternal sehingga penggabungan menjadi 8 file tematik dipilih agar daftar nama file di Layer 2 tetap ringkas.

## Pendekatan yang Dipertimbangkan
1. **Pendekatan A (`EXTERNAL_SAF`, 1 skill terpadu):** praktis untuk edit massal di PC/Obsidian, namun folder eksternal tidak masuk ZIP backup otomatis.
2. **Pendekatan B (`INTERNAL`, 1 skill terpadu) — DIPILIH:** otomatis ikut backup ZIP, aman dari pencabutan izin SAF, cukup sederhana selama jumlah file dirapikan ke 8 file tematik.
3. **Pendekatan C (`EXTERNAL_SAF`, 2 skill terpisah):** lebih lapang jika referensi sangat besar, namun menghabiskan `maxSkills = 2` dan membelah anggaran instruksi.

## Keputusan Desain
- **Gaya konsultan:** Kombinasi berlabel jujur + kritis. Prioritaskan referensi `.md` sambil menyebut nama file/konsep; beri label `[Di luar referensi]` untuk prinsip umum di luar file; berhenti dan tanya 1–2 konteks penting bila data kasus kurang; tetap sopan (*"Tuan"*) tetapi berani mengkritik asumsi lemah.
- **Isi awal referensi:** Disarikan dalam bahasa Indonesia dari repo MIT [`coreyhaines31/marketingskills`](https://github.com/coreyhaines31/marketingskills) (`offers`, `pricing`, `marketing-psychology`, `marketing-council`, `sales-enablement`, `copywriting`, `product-marketing`, `customer-research`, `marketing-plan`, `cro`, `attribution`, `churn-prevention`), ditambah fondasi umum bertanda jelas untuk topik yang tidak ada di repo tersebut (negosiasi BATNA/ZOPA & rumus unit economics dasar).
- **Struktur file:** Disimpan sebagai draf siap-unggah di `docs/skills/marketing-consultant/` agar tidak mengubah 8 skill bawaan APK.
  - `SKILL.md`
  - `PANDUAN-UPLOAD-DAN-FORMAT.md`
  - `references/01-positioning-offer.md`
  - `references/02-marketing-funnel-acquisition.md`
  - `references/03-sales-objection-closing.md`
  - `references/04-psikologi-perilaku-persuasi.md`
  - `references/05-negosiasi-pricing.md`
  - `references/06-bisnis-unit-economics.md`
  - `references/07-copywriting-playbook.md`
  - `references/learned-playbook.md`
