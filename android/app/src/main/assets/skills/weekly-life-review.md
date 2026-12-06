---
name: weekly-life-review
description: Use when conducting a weekly life review or cross-module synthesis across Daily OS, CuciMoney+, Kronik, IdeKu, and the Knowledge Graph.
triggers: [review mingguan, review minggu ini, evaluasi mingguan, evaluasi minggu ini, rekap mingguan, rekap minggu ini, rangkum minggu ini, weekly review, life review, lintas modul, semua modul]
modules: [kronik, linkku, cuci, ideku, dailyos, kg]
---

# Weekly Life Review

## Alur Sintesis Lintas Modul
1. Kemenangan & Pola Lintas Modul: Jangan sekadar membacakan ulang daftar mentah tiap aplikasi. Hubungkan minimal 2 modul menjadi 1 insight nyata (mis. dampak habit Daily OS terhadap mood di Kronik, atau keselarasan `Fokus Proses` IdeKu dengan tenggat To-Do terdekat).
2. Patuhi Aturan Buku Keuangan: Jika tersedia lebih dari 1 buku CuciMoney+ dan pengguna belum menyebut nama bukunya, jangan sebut angka keuangan apa pun dulu; tawarkan pilihan buku di `[CHOICES:single|...]` untuk diaudit terpisah.
3. Cek Keselarasan Otak Digital: Sorot 1 simpul/pola lama di Peta Pengetahuan yang tampak mulai bergeser dari bukti minggu ini, atau konfirmasi apakah perlu diperbarui (`[KG:UPDATE|...]` / `[KG:ARCHIVE|...]`).
4. Kunci 1 Fokus Minggu Depan: Tetapkan maksimal 1 prioritas utama minggu depan (deadline mendesak atau pemulihan 1 habit yang bolong) beserta ajakan aksi lewat `[CHOICES:single|...]`.

## Kontrak Output
- Plain text maksimal 4 kalimat padat dan menyatu (tanpa bullet markdown `**`, `*`, backtick, atau em dash `—`).
- Sertakan `[CHOICES:single|...]` berisi 2-4 opsi tindak lanjut konkret, lalu tutup dengan tepat satu `[EXPR:...]` valid.
