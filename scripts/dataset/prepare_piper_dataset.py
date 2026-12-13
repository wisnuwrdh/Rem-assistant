#!/usr/bin/env python3
"""Siapkan dataset Piper (format LJSpeech) dari klip MP3 ElevenLabs.

Langkah:
  1. Baca MP3 dari ZIP (atau folder), urutkan berdasarkan nama (timestamp ElevenLabs).
  2. Ganti nama jadi rem_0001, rem_0002, ... lalu konversi ke WAV mono 22050 Hz 16-bit.
  3. Cocokkan dengan metadata.csv, cek jumlah dan rasio durasi/teks.
  4. Bungkus wavs/ + metadata.csv jadi satu ZIP.

Pemakaian:
  python prepare_piper_dataset.py --audio audio_mp3.zip --metadata metadata.csv --out rem_dataset.zip

Syarat: ffmpeg ada di PATH (pkg install ffmpeg).
"""
import argparse
import re
import shutil
import subprocess
import sys
import tempfile
import wave
import zipfile
from pathlib import Path


def collect_mp3(audio: Path, workdir: Path) -> list[Path]:
    """Kembalikan daftar MP3 terurut nama. Ekstrak dulu jika input berupa ZIP."""
    if audio.is_file() and audio.suffix.lower() == ".zip":
        src = workdir / "src"
        with zipfile.ZipFile(audio) as z:
            z.extractall(src)
    else:
        src = audio
    files = [p for p in src.rglob("*") if p.is_file() and p.suffix.lower() == ".mp3"]
    # Nama berisi timestamp ISO, jadi urut nama = urut generate.
    return sorted(files, key=lambda p: p.name)


def read_metadata(path: Path) -> list[str]:
    """Baca teks tiap baris (format id|teks), abaikan baris kosong."""
    texts = []
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        _, _, text = line.partition("|")
        texts.append(text.strip())
    return texts


def convert(src: Path, dst: Path, rate: int) -> None:
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-i", str(src),
         "-ac", "1", "-ar", str(rate), "-sample_fmt", "s16", str(dst)],
        check=True,
    )


def duration(wav: Path) -> float:
    with wave.open(str(wav)) as w:
        return w.getnframes() / w.getframerate()


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--audio", required=True, type=Path, help="ZIP atau folder berisi MP3")
    ap.add_argument("--metadata", required=True, type=Path, help="metadata.csv (id|teks)")
    ap.add_argument("--out", required=True, type=Path, help="ZIP hasil")
    ap.add_argument("--prefix", default="rem_", help="awalan nama file (default: rem_)")
    ap.add_argument("--rate", type=int, default=22050, help="sample rate WAV (default: 22050)")
    args = ap.parse_args()

    if shutil.which("ffmpeg") is None:
        print("ffmpeg tidak ditemukan. Jalankan: pkg install ffmpeg", file=sys.stderr)
        return 1

    texts = read_metadata(args.metadata)

    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        mp3s = collect_mp3(args.audio, work)
        print(f"MP3 ditemukan: {len(mp3s)} | baris metadata: {len(texts)}")
        if len(mp3s) != len(texts):
            print("JUMLAH TIDAK SAMA. Periksa klip yang hilang/dobel sebelum lanjut.", file=sys.stderr)
            return 1

        wavs = work / "wavs"
        wavs.mkdir()
        rows, suspicious = [], []
        for i, (mp3, text) in enumerate(zip(mp3s, texts), start=1):
            name = f"{args.prefix}{i:04d}"
            wav = wavs / f"{name}.wav"
            convert(mp3, wav, args.rate)
            dur = duration(wav)
            cps = len(text) / dur if dur else 0
            # Ucapan normal Indonesia sekitar 10-18 karakter/detik.
            if not 7 <= cps <= 22:
                suspicious.append((name, mp3.name, round(dur, 1), len(text), round(cps, 1)))
            rows.append(f"{name}|{text}")
            print(f"\r{i}/{len(mp3s)}", end="", flush=True)
        print()

        (work / "metadata.csv").write_text("\n".join(rows) + "\n", encoding="utf-8")

        if suspicious:
            print(f"\nPERINGATAN: {len(suspicious)} klip rasio durasi/teks janggal (kemungkinan urutan bergeser):")
            for s in suspicious[:20]:
                print("  %s <- %s | %ss | %s huruf | %s huruf/dtk" % s)

        args.out.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(args.out, "w", zipfile.ZIP_DEFLATED) as z:
            z.write(work / "metadata.csv", "metadata.csv")
            for wav in sorted(wavs.iterdir()):
                z.write(wav, f"wavs/{wav.name}")

        total = sum(duration(w) for w in wavs.iterdir()) / 60
        print(f"Selesai: {args.out} | {len(rows)} klip | total {total:.1f} menit")
    return 0


if __name__ == "__main__":
    sys.exit(main())
