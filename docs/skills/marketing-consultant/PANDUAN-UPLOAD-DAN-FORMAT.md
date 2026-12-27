# Panduan Upload & Format Referensi (`marketing-consultant`)

Paket ini disiapkan untuk **Pendekatan B (`INTERNAL`)** agar seluruh file ikut masuk backup ZIP otomatis aplikasi Asisten Rem (`SkillBackupCodec`).

## 1. Cara Upload ke Aplikasi Asisten Rem
1. Buka tab **Setelan → Keahlian & Referensi**.
2. Pilih **Impor File `.md`** lalu pilih file [`SKILL.md`](./SKILL.md) sebagai **Skill Baru** (pastikan slug terbaca `marketing-consultant`).
   - Alternatif manual: pilih **Tambah Skill**, salin isi `SKILL.md` beserta *frontmatter* (`triggers`, `negative_triggers`, `modules`).
3. Buka skill **`marketing-consultant`** → bagian **Referensi**, lalu unggah file di folder `references/` satu per satu (atau pilih **Impor File `.md` → Tambahkan ke Referensi Skill `marketing-consultant`**):
   - `01-positioning-offer.md`
   - `02-marketing-funnel-acquisition.md`
   - `03-sales-objection-closing.md`
   - `04-psikologi-perilaku-persuasi.md`
   - `05-negosiasi-pricing.md`
   - `06-bisnis-unit-economics.md`
   - `07-copywriting-playbook.md`
   - `08-strategi-gtm-roadmap.md`
   - `learned-playbook.md`
4. Jika nanti mengobrol dengan topik strategi panjang, aktifkan/pin `marketing-consultant` di bar skill aktif agar lebih nyaman (meski hybrid auto-trigger & `idleTurns` pintar sudah aktif).

## 2. Cara Menambahkan Rangkuman Buku / Podcast Baru (`.md`)
Mesin pencari lokal Rem (`MarkdownReferenceChunker` + SQLite FTS4 + `HybridSearchScorer`) memotong tiap file per heading `H1–H3` di batas **`1.100` karakter** dan memberi bonus besar (`+0.45f`) bila kata pertanyaan cocok dengan **subjudul (`sectionTitle`)**.

Agar rangkuman bukumu gampang ditemukan dan tidak terpotong:
1. **Gabungkan ke file domain yang tepat** daripada membuat 100 file kecil (daftar nama file ikut masuk ke prompt Layer 2, dibatasi `20` nama inline).
2. **Tulis subjudul dwibahasa yang kaya kata kunci:**
   - Bagus: `## Menangani Keberatan Harga & Nawar (Price Objection, Diskon, Value Framing)`
   - Hindari: `## Bab 4: Harga`
3. **Jaga tiap subjudul `<= 1.000` karakter** dan berdiri sendiri (prinsip inti + kapan dipakai + contoh/peringatan). Jika bab terlalu panjang, pecah ke `###`.
4. **Cantumkan sumber, tahun, & konteks cocok:** mesin pencari Rem tidak otomatis mengurutkan berdasarkan tanggal terbaru, jadi tuliskan baris singkat `Sumber & tahun`, `Cocok untuk`, dan `Batas / relevansi` agar Rem bisa membandingkan konsep yang berbeda atau mengenali taktik lama yang sudah usang.
5. **Simpan pelajaran lapangan nyata di `learned-playbook.md`** — jangan dicampur ke file teori. Cukup minta Rem di akhir diskusi penting: *"Rangkum pelajaran dari obrolan tadi ke referensi skill `marketing-consultant` file `learned-playbook.md`."*

## 3. Atribusi & Lisensi
Sebagian besar isi awal 8 file referensi (`01` s.d. `08`) diadaptasi dan diringkas dalam bahasa Indonesia dari repositori open-source berlisensi **MIT**:
- **`coreyhaines31/marketingskills`** — Copyright (c) 2025 Corey Haines (`https://github.com/coreyhaines31/marketingskills`)
- Skill yang disarikan: `product-marketing`, `customer-research`, `offers`, `marketing-plan`, `competitor-profiling`, `cro`, `attribution`, `ads`, `ab-testing`, `sales-enablement`, `sms` (WhatsApp), `churn-prevention`, `marketing-psychology`, `marketing-council`, `pricing`, `copywriting`.
- Tambahan fondasi umum di luar repo tersebut (ditandai langsung di file): negosiasi umum (`BATNA`, `ZOPA`, *concession trading*, *labeling/mirroring*) di `05-negosiasi-pricing.md`, rumus dasar & contoh ilustrasi unit economics (`Gross Margin`, `CAC`, `LTV`, `Payback`, `Break-Even ROAS`) di `06-bisnis-unit-economics.md`, 5 tahap kesadaran pembeli (*Eugene Schwartz Awareness Stages*) di `07-copywriting-playbook.md`, serta `STP` / `4P-7P` klasik dan panduan GTM/konflik referensi di `08-strategi-gtm-roadmap.md`.

> Permission notice (MIT): Isi referensi ini dapat digunakan, dimodifikasi, dan digabungkan bebas dengan menyertakan atribusi Copyright (c) 2025 Corey Haines di atas.
