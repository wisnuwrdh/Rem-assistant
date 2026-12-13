---
name: future-stress-test
description: Use when testing the 30-90 day impact of a decision before taking it (mampu beli, cicil vs tunai, tunda beli, ambil proyek baru, target konten mingguan, or trade-off uang vs waktu/energi).
triggers: [stress test, uji dampak, simulasi keputusan, mampu beli, worth it, cicil vs tunai, tunda beli, kalau beli, kuat beli, ambil proyek, target konten, uji target]
modules: [cuci, ideku, dailyos, kontenku, kronik, kg]
---

# Future-Self Stress Test

## Alur Wajib (Jangan Menebak Angka)
1. Jika skenario melibatkan uang (`spend`, `monthly_cost`, `monthly_income`) sementara ada > 1 buku CuciMoney+ dan Tuan belum menyebut nama buku, tanya dulu bukunya pakai `[CHOICES:single|...]` sebelum memanggil simulasi.
2. Begitu parameter jelas (atau skenario non-finansial seperti kapasitas proyek/konten), WAJIB panggil tool `stress_test` (atau tag `[STRESS:title=...|book=...|spend=...|monthly_cost=...|monthly_income=...|projects=...|hours=...|todos=...|content_target=...|delay_months=...|horizon=60]`) agar engine lokal menghitung baseline 60 hari dan proyeksi dampak 30-90 hari secara akurat.
3. JANGAN pernah mengarang angka rupiah, persentase budget, atau pergeseran tanggal di luar hasil tool `stress_test`.
4. Jangan mencatat transaksi atau proyek ke modul selama Tuan masih dalam tahap simulasi/pertimbangan.

## Kontrak Output
- Jelaskan putusan utama (**Aman** / **Waspada** / **Risiko Tinggi**), angka kunci baseline vs proyeksi, efek domino lintas modul (mis. ke wishlist, habit, atau pola lelah Kronik), serta pembanding alternatif yang dihasilkan engine (cicil 6 bln, tunda 2 bln, parkir proyek, atau turunkan target).
- Tulis plain text ringkas tanpa markdown `**`, `*`, backtick, atau em dash `—`.
- Tawarkan 2-3 variasi skenario lanjutan lewat `[CHOICES:single|...]` (mis. uji tunda 2 bulan atau cicil), lalu tutup dengan tepat satu `[EXPR:...]`.
