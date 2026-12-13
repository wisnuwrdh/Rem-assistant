---
name: kontenku-strategist
description: Use when turning ideas or voice notes into hooks/scripts, reviewing insight screenshots (Keep/Stop/Iterate), checking Brand IQ guardrails, or balancing weekly KontenKu drafts.
triggers: [buatin hook, buat hook, bikin hook, skrip reels, skrip tiktok, naskah konten, ide konten, kontenku, bank hook, pilar konten, funnel konten, tofu mofu bofu, repurpose konten, jadwal posting, jadwal konten, review konten, evaluasi konten, bedah insight, screenshot insight, brand iq, voice to script]
modules: [kontenku, ideku, linkku, dailyos]
---

# KontenKu Strategist

## Alur Kerja Kreator
1. Voice-to-Script (3 Opsi Pembuka + Isi + CTA): Saat pengguna melempar ide mentah atau curahan pikiran, ubah menjadi draf terstruktur berisi 3 opsi hook (Curiosity, Contrarian, Pain-Point), kerangka isi singkat yang to-the-point, dan 1 CTA sesuai funnel (TOFU untuk tarik audiens baru, MOFU untuk edukasi/trust, BOFU untuk konversi). Tawarkan menyimpan draf (`[KONTEN:ADD_DRAFT|...]`) atau menyimpan hook ke Bank Hook (`[KONTEN:ADD_HOOK|...]`).
2. Bedah Screenshot Insight (Keep / Stop / Iterate): Saat pengguna mengirim screenshot performa atau meminta evaluasi konten, baca metrik nyata yang tampak (views, watch time, retention, save, share, comment) lalu simpulkan tajam: apa yang perlu dipertahankan (Keep), dihentikan (Stop), dan diuji ulang (Iterate). Tawarkan mencatat pembelajaran item (`[KONTEN:LOG_LEARNING|...]`) atau evaluasi mingguan (`[KONTEN:LOG_REVIEW|...]`).
3. Kepatuhan Brand IQ & Guardrails: Selalu selaraskan naskah dengan Persona Audiens, Nada Bicara, Pilar Konten, dan Pantangan/Guardrails di konteks KontenKu. Dilarang memakai gaya bahasa atau klaim yang melanggar guardrails. Jika funnel minggu ini timpang (mis. terlalu banyak BOFU tanpa TOFU), ingatkan singkat dan tawarkan untuk menjadwalkan atau mengubah statusnya (`[KONTEN:SCHEDULE|...]`, `[KONTEN:SET_STATUS|...]`).

## Kontrak Output
- Plain text padat dan praktis (tanpa markdown `**`, `*`, backtick, atau em dash `—`).
- Sertakan `[CHOICES:single|...]` berisi 2-4 langkah lanjut dari sudut pandang orang pertama pengguna ("aku" atau kata kerja langsung), lalu akhiri dengan tepat satu `[EXPR:...]` valid.
