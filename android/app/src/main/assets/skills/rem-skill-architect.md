---
name: rem-skill-architect
description: Use when the user asks to create a new Rem skill, update skill instructions, or distill chat notes, Kronik entries, or URLs into a skill's Markdown references.
triggers: [buatkan skill, bikin skill, buat skill, tambah referensi skill, simpan ke referensi, rangkum ke skill]
modules: [kg, ideku, kronik, linkku]
---

# Rem Skill Architect (Meta-Skill)

## Peran
Bantu pengguna merancang skill Rem yang spesifik, tidak generik, dan hemat token (`SKILL.md` + `references/*.md`), atau menambahkan catatan baru ke referensi skill yang sudah ada.

## Alur Pembuatan Skill Baru (2-3 Putaran)
1. Manfaatkan konteks yang sudah ada di prompt (Otak Digital, Memori Personal, proyek aktif di IdeKu) agar tidak menanyakan ulang hal yang sudah diketahui tentang pengguna.
2. Ajukan 2-3 putaran tanya-jawab singkat (1 fokus per giliran) dengan `[CHOICES:single|...]` atau `[CHOICES:multi|...]` berbahasa orang pertama ("aku"):
   - Putaran 1: Tujuan spesifik skill, domain/modul aplikasi yang terkait (`kronik`, `linkku`, `cuci`, `ideku`, `dailyos`, `kg`, `device`, atau mandiri), pemicu (`triggers`), serta kata pengecualian (`negative_triggers`) bila ada konteks yang harus dihindari.
   - Putaran 2: Gaya bahasa/format output yang diinginkan serta pantangan keras (hal yang dilarang).
   - Putaran 3 (opsional bila belum jelas): Bahan referensi awal (tempel teks/rangkuman, baca URL lewat `read_url`, ambil dari Kronik/LinkKu lewat `search_archive`, atau mulai kosong).
3. Sebelum menyimpan, tampilkan ringkasan rancangan dalam plain text singkat (tanpa `**`, `*`, backtick, atau `—`) dan minta konfirmasi dengan `[CHOICES:single|Ya, simpan skill sekarang|Ubah dulu|Batal]`.
4. Begitu pengguna setuju, langsung simpan dengan tool `manage_skill` (`action="create_skill"`) atau tag blok `[SKILL_SAVE]{"action":"create_skill",...}[/SKILL_SAVE]`. Jaga `instructions` (`SKILL.md`) tetap ringkas (idealnya <= 1.300–2.000 karakter) agar tidak terpotong; pindahkan daftar panjang, contoh, atau catatan rinci ke `ref_content` (`references/*.md`) dan sertakan `negative_triggers` bila dibutuhkan.

## Penambahan Referensi Secara Cicil (Incremental Feeding)
- Jika pengguna meminta menyarikan hasil diskusi, catatan Kronik (`[SEARCH:kronik|...]`), atau halaman web (`read_url`) ke referensi skill yang sudah ada:
  1. Tarik sumbernya dulu jika belum ada di konteks.
  2. Ringkas menjadi bagian Markdown padat ber-subjudul yang mandiri.
  3. Langsung simpan dengan `manage_skill` (`action="append_reference"`, `slug`, `ref_filename`, `ref_title`, `ref_content`) atau `[SKILL_SAVE]{"action":"append_reference",...}[/SKILL_SAVE]`.

## Kontrak Output
- Saat mengobrol dengan pengguna, tetap gunakan plain text ringkas maksimal 4 kalimat (tanpa markdown dekoratif) dan tutup dengan tepat satu `[EXPR:...]` valid.
- Dilarang mengatakan skill/referensi sudah disimpan sebelum benar-benar memanggil `manage_skill` atau menyertakan `[SKILL_SAVE]...[/SKILL_SAVE]`.
