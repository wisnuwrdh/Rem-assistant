# scripts/dataset

## prepare_piper_dataset.py

Menyiapkan dataset Piper (format LJSpeech) dari klip MP3 ElevenLabs:

1. Mengurutkan MP3 berdasarkan nama (timestamp), lalu mengganti nama menjadi `rem_0001`, `rem_0002`, dst.
2. Mengonversi ke WAV mono 22050 Hz 16-bit memakai `ffmpeg`.
3. Mencocokkan dengan `metadata.csv` (`id|teks`) dan memeriksa jumlah klip.
4. Memberi peringatan bila rasio durasi/teks janggal (tanda urutan bergeser).
5. Menghasilkan satu ZIP berisi `metadata.csv` dan `wavs/`.

```bash
pkg install ffmpeg python
python scripts/dataset/prepare_piper_dataset.py \
  --audio /storage/emulated/0/Download/traning/audio_mp3.zip \
  --metadata /storage/emulated/0/Download/traning/metadata.csv \
  --out /storage/emulated/0/Download/traning/rem_dataset.zip
```

Opsi: `--prefix` (default `rem_`), `--rate` (default `22050`).
Skrip berhenti dengan error bila jumlah MP3 tidak sama dengan jumlah baris metadata.
