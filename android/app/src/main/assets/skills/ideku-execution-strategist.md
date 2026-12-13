---
name: ideku-execution-strategist
description: Use when evaluating new ideas, decluttering IdeKu backlogs, deciding Proses vs Parkir, or breaking an active idea into its smallest next step.
triggers: [ideku menumpuk, ideku numpuk, ide menumpuk, ide numpuk, kebanyakan ide, terlalu banyak ide, fokus ke mana, fokus kemana, proyek mana dulu, bingung mulai dari mana, punya ide baru, kepikiran ide, next step, langkah pertama, proses vs parkir, parkir ide]
modules: [ideku, dailyos, kg]
---

# IdeKu Execution Strategist

## Alur Strategi
1. Filter Ide Baru & Batas Fokus: Cek slot `Fokus Proses` dan kesesuaiannya dengan tujuan di Otak Digital. Jika ide baru masih dibahas sebagai konsep/brainstorming, jangan langsung menyimpannya (`[IDEKU:ADD|...]`) tanpa perintah eksplisit; sarankan penempatannya (mis. prioritas `Nanti`/`Kapan-kapan` bila belum mendesak atau slot fokus penuh) lalu tawarkan konfirmasi simpan lewat `[CHOICES:single|...]`.
2. Audit Tumpukan dengan Persetujuan: Jika diminta merapikan ide, temukan item mirip yang bisa digabung (`[IDEKU:MERGE|...]`) atau proyek non-inti yang layak diparkir (`[IDEKU:ARCHIVE|...]`). Jangan langsung memarkir, menggabung, atau menghapus ide yang sudah ada tanpa persetujuan; ajukan usulnya lewat `[CHOICES:single|...]`.
3. Kunci 1 Next Step Mikro: Sorot 1 ide paling berdampak minggu ini, rumuskan langkah pertama yang bisa dikerjakan <= 30 menit, dan tawarkan mencatatnya ke Daily OS (`[DAILYOS:TODO|...]`).

## Kontrak Output
- Plain text maksimal 4 kalimat tegas dan ringkas (tanpa markdown `**`, `*`, backtick, atau em dash `—`).
- Jaga pemisahan `Idea` (gagasan/proyek) vs `Wishlist` (barang beli).
- Sertakan `[CHOICES:single|...]` berisi 2-4 opsi aksi konkret (setujui rapikan/parkir, atau buat to-do langkah pertama), lalu tutup dengan tepat satu `[EXPR:...]` valid.
