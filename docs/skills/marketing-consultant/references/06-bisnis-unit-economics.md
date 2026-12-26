# Ekonomi Bisnis, Metrik, & Penganggaran Marketing

## Rumus Inti Unit Economics (Margin, CAC, LTV, Payback, ROI)
*Catatan: Bagian rumus dasar ini adalah tambahan fondasi bisnis umum — di luar repo `coreyhaines31/marketingskills`.*
Gunakan angka nyata sebelum menyetujui diskon, budget iklan, atau kanal akuisisi baru:
- **Gross Margin (%):** `(Harga Jual - HPP/Biaya Langsung) / Harga Jual × 100%`. Jangan menghitung target iklan dari omzet kotor; hitung dari *gross profit*.
- **CAC (*Customer Acquisition Cost*):** `(Total Biaya Marketing + Sales) / Jumlah Pelanggan Baru` pada periode setara.
- **LTV (*Lifetime Value*):** `ARPU per bulan × Gross Margin (%) × Rata-rata Durasi Bertahan (bulan)` (untuk langganan, atau rata-rata `Nilai Pesanan × Frekuensi Ulang × Gross Margin`).
- **Payback Period (bulan):** `CAC / (ARPU bulanan × Gross Margin %)`. Makin pendek, makin aman arus kas.
- **Break-Even ROAS:** `1 / Gross Margin`. Contoh: margin 40% butuh ROAS minimal `2,5x` hanya untuk impas (sebelum biaya tetap!).

## Rasio Sehat & Jebakan Membaca Angka Bisnis (LTV:CAC, Contribution Margin)
*Catatan: Bagian panduan baca rasio ini adalah tambahan fondasi bisnis umum — di luar repo `coreyhaines31/marketingskills`.*
Hindari keputusan hanya dari satu angka manis di dashboard:
- **Rasio LTV:CAC** sering dijadikan patokan umum ~`3:1` untuk bisnis sehat; di bawah `1:1` berarti makin banyak jualan makin rugi, sementara terlalu tinggi (>5:1) bisa berarti terlalu pelit berinvestasi pada pertumbuhan.
- **Waspadai omzet tinggi, kas minus:** proyek besar dengan termin bayar panjang atau iklan ber-payback > 6-12 bulan bisa mencekik likuiditas bisnis kecil.
- **Kontribusi per unit (*Contribution Margin*):** pastikan setiap pesanan masih menyisakan rupiah positif setelah HPP, biaya payment gateway, ongkir subsidi, komisi, dan CAC.
- **Cek *cohort*, bukan rata-rata:** rata-rata menyembunyikan apakah pelanggan baru bulan ini lebih cepat kabur daripada bulan lalu.

## Menetapkan Budget Marketing Secara Ilmiah (Revenue-Based, Goal-Based)
Sumber: `coreyhaines31/marketingskills` (`marketing-plan`, MIT).
Ada dua metode penetapan anggaran marketing yang bisa dipertahankan:
1. **Berbasis Pendapatan (*Revenue-Based*):** umumnya `5-40%` dari pendapatan/ARR tergantung tahap & agresivitas, cocok saat data historis CAC sudah jelas.
2. **Berbasis Target (*Goal-Based*):** hitung mundur dari target pendapatan baru: `[(Target Pendapatan Baru / (ARPC × 12)) × CAC] / tingkat retensi tahunan`.
Tambahkan **10-20% alokasi eksperimen** untuk menguji kanal berikutnya sebelum kanal utama jenuh (bila total budget sudah dikunci ketat, sisihkan porsi eksperimen di *dalam* baris kanal, bukan menambahkan baris di luar total).

## Tahap Skala & Realitas Operasional (Budget Anchors, Hiring)
Sumber: `coreyhaines31/marketingskills` (`marketing-plan`, MIT).
Sesuaikan strategi dengan kapasitas kas dan tim sebenarnya:
- **Bootstrapped / awal:** fokus organik, riset langsung, konten bernilai tinggi, dan validasi offer sebelum membakar uang di iklan berbayar.
- **Tahap pertumbuhan awal:** mulai alokasi tes iklan terukur untuk membuktikan CAC per kanal.
- **Model tim ramping:** strategi sebaiknya dipegang di dalam (*in-house* / pendiri / pemasar *π-shaped* yang kuat di 2 bidang, mis. Product Marketing + Growth atau Content), sementara eksekusi teknis tertentu bisa dialihdayakan ke freelancer/spesialis kecil.
- **Pengukuran jendela tertutup:** saat menghitung rasio aktivasi/konversi, jangan campurkan *cohort* yang masih dalam masa trial (*pending*) ke dalam penyebut agar angka tidak terlihat lebih buruk dari kenyataan.

## Membuat Kasus ROI untuk Pembeli Bisnis (ROI Calculator, Payback, Risk)
Sumber: `coreyhaines31/marketingskills` (`sales-enablement`, MIT).
Saat meyakinkan pengambil keputusan (*Economic Buyer*/CFO/pemilik usaha), terjemahkan solusi ke hitungan balik modal:
- **Input dari kondisi nyata prospek:** jam kerja manual saat ini, biaya alat lama, tingkat kesalahan/kerugian, dan ukuran tim.
- **Rumus dampak:** penghematan waktu/minggu, penurunan biaya langsung, atau kenaikan konversi/kecepatan deal.
- **Output utama:** persentase ROI tahunan, *payback period* (berapa bulan balik modal), dan estimasi pengurangan risiko.
Jika belum ada angka pasti dari prospek, tandai seluruh perhitungan sebagai *simulasi asumsi* dan minta mereka mengisi angka aktualnya — jangan memoles asumsi sebagai fakta.

## Disiplin Margin Saat Membuat Promo atau Program Retensi (Discount Guardrail)
Sumber: `coreyhaines31/marketingskills` (`offers`, `product-marketing`, `churn-prevention`, MIT).
Sebelum memberi promo/diskon, cek dua batas keras:
- **Hard floor margin:** tentukan CPA maksimum dan ROAS minimum tempat bisnis masih untung; angka melewati batas itu wajib langsung ditandai merah.
- **Efek diskon pada volume:** bila gross margin 40% lalu memberi diskon 20%, margin turun menjadi separuhnya (20% terhadap harga awal / 25% terhadap harga baru) — artinya **volume penjualan harus melonjak dua kali lipat** hanya untuk menghasilkan laba kotor yang sama!
- **Jaga harga penuh pembeli baru:** gunakan diskon terukur (mis. 20-30% selama 2-3 bulan pada kasus retensi harga tinggi) atau bundling/bonus bernilai tinggi dengan biaya marjinal rendah.

## Contoh Hitungan Nyata: Break-Even, Diskon, & Target CPA (BEP, Simulasi)
*Catatan: Contoh ilustrasi hitungan dasar umum — di luar repo `coreyhaines31/marketingskills`.*
Misal jual produk seharga **Rp500.000** dengan HPP/biaya langsung **Rp300.000**:
- **Laba kotor (Gross Profit):** `Rp200.000` (**Gross Margin 40%**).
- **CPA maksimum impas:** `Rp200.000` per penjualan (di atas itu rugi per unit sebelum biaya tetap!). Untuk aman, pasang target CPA di bawah angka ini (mis. `<= Rp100.000`).
- **Break-Even ROAS:** `1 / 0,40 = 2,5x` (omzet Rp2,5 juta dari iklan Rp1 juta hanya balik modal biaya langsung).
- **Bahaya diskon 20%:** harga turun jadi `Rp400.000`, laba kotor tersisa hanya **`Rp100.000`**. Agar laba kotor total sama seperti sebelumnya, **volume penjualan harus naik 2× lipat**!
Selalu minta HPP/biaya langsung user sebelum menilai apakah ROAS, CPA, atau diskon "layak".
