# AI Clipper: video panjang jadi klip viral, dibayar per 1000 views

Alat ini mengubah podcast, wawancara, atau live stream panjang menjadi **klip vertikal 9:16 siap posting**
untuk TikTok, Instagram Reels, dan YouTube Shorts. Fokusnya hal yang menentukan views: **hook**.

```
video 1 jam  ->  transkrip  ->  pilih momen terbaik  ->  hook + cold open  ->  potong jeda
             ->  subtitle kata-per-kata  ->  9:16  ->  clip_01.mp4 ... + POSTING.md (judul, caption, hashtag)
```

## Fitur

| Fitur | Keterangan |
|---|---|
| Transkrip otomatis | Whisper (faster-whisper), timestamp per kata, bahasa Indonesia & Inggris |
| Pemilih momen viral | **AI (Claude)** atau **heuristik offline** (gratis, tanpa internet) |
| Mesin hook | Teks hook di layar + 3 hook alternatif untuk A/B test + skor kekuatan hook 0-100 |
| Cold open | Kalimat paling "nendang" diputar di detik pertama sebagai teaser |
| Potong jeda | Jeda bicara > 0,7 detik dibuang, tempo lebih cepat, retensi naik |
| Subtitle gaya viral | 1-3 kata per baris, huruf kapital, kata yang sedang diucapkan menyala kuning |
| Reframe 9:16 | `blur` (video utuh + latar blur), `crop` (potong tengah), `face` (crop mengikuti wajah) |
| Audio siap sosmed | Loudness dinormalisasi ke -14 LUFS (standar TikTok/YouTube) |
| Paket posting | `POSTING.md`: judul, caption, hashtag, skor, dan checklist posting per klip |

## 1. Instalasi (sekali saja)

1. **Python 3.10+**: <https://www.python.org/downloads/> (Windows: centang *Add python.exe to PATH*).
2. **ffmpeg**
   - Windows: `winget install Gyan.FFmpeg`
   - macOS: `brew install ffmpeg`
   - Linux: `sudo apt install ffmpeg`
3. Buka terminal di folder `video-clipper`, lalu:

   ```bash
   pip install -r requirements.txt
   ```

4. *(Opsional, sangat disarankan)* aktifkan **mode AI** supaya pemilihan momen dan hook jauh lebih tajam:

   ```bash
   ant auth login          # login lewat browser ke Claude Console
   # atau: set ANTHROPIC_API_KEY=...  (Windows)  /  export ANTHROPIC_API_KEY=...  (Mac/Linux)
   ```

   Tanpa langkah ini alat tetap jalan dengan mode heuristik offline. Biaya mode AI kira-kira
   **$0,2-0,3 per video 1 jam** (model `claude-opus-5-5`).
   Kalau kamu juga memakai Claude Code di komputer yang sama dan Claude Code memberi peringatan bahwa
   `/login`-nya hampir habis atau sudah berakhir, jalankan `/login` di Claude Code dulu sebelum `ant auth login`.
   Kalau tidak, Claude Code bisa berpindah ke login Console ini tanpa bertanya dan tagihannya masuk ke Console.

## 2. Cara pakai

```bash
# Paling sederhana: 5 klip dari file lokal
python -m clipper clip "podcast.mp4"

# Langsung dari link, 8 klip, 25-55 detik, untuk niche tertentu
python -m clipper clip "https://www.youtube.com/watch?v=XXXX" -n 8 --min 25 --max 55 --niche "bisnis anak muda"

# Satu pembicara menghadap kamera: crop mengikuti wajah
python -m clipper clip "wawancara.mp4" --layout face

# Cek dulu rencananya, edit hook di clips.json, baru render
python -m clipper clip "podcast.mp4" --plan-only
python -m clipper render "hasil/podcast/clips.json"
python -m clipper render "hasil/podcast/clips.json" --only 2,4   # render ulang klip tertentu
```

Hasil ada di `hasil/<nama-video>/`:

- `clip_01_<hook>.mp4` ... klip siap upload (1080x1920, H.264, AAC)
- `clip_01_<hook>.ass`: subtitle (bisa diedit di Aegisub kalau ada salah ketik), lalu `render` ulang
- `clips.json`: rencana klip. Ubah `hook_text`, `start`, `end`, atau `cold_open` lalu jalankan `render`
- `POSTING.md`: judul, caption, hashtag, dan hook alternatif per klip
- `transcript.json`: cache transkrip (run berikutnya tidak perlu transkrip ulang)

### Alat hook

```bash
# 10 hook untuk sebuah topik / naskah (AI kalau tersedia, kalau tidak pakai 22 rumus offline)
python -m clipper hooks "cara keluar dari utang paylater" -n 10

# Nilai hook kamu sendiri: skor 0-100 + apa yang kurang
python -m clipper score "Halo guys balik lagi" "Aku hampir bangkrut gara-gara paylater"
```

### Opsi penting `clip`

| Opsi | Default | Fungsi |
|---|---|---|
| `-n` | 5 | jumlah klip |
| `--min` / `--max` | 20 / 60 | durasi klip (detik) |
| `--niche` | - | target audiens, membantu AI memilih momen & hashtag |
| `--ai auto/on/off` | auto | `auto` = pakai AI kalau ada kredensial, kalau tidak heuristik |
| `--layout blur/crop/face` | blur | `blur` aman untuk podcast 2 orang; `face` untuk 1 orang |
| `--silence` | 0.7 | potong jeda > N detik (`0` = matikan) |
| `--no-cold-open` | - | matikan teaser di awal |
| `--hook-seconds` | 0 | lama teks hook tampil (0 = sepanjang klip) |
| `--lang` | otomatis | `id`, `en`, dll. Isi supaya transkrip lebih akurat |
| `--whisper-model` | small | `medium` / `large-v3` lebih akurat tapi lebih lambat (ideal dengan GPU) |
| `--transcript` | - | pakai SRT/VTT sendiri (lewati Whisper) |
| `--font`, `--font-size`, `--highlight`, `--words`, `--no-uppercase` | | gaya subtitle |

## 3. Cara menghasilkan uang per 1000 views

### Jalur yang realistis untuk akun Indonesia

1. **Clipping campaign (jalur utama).** Kreator, podcaster, dan brand membayar clipper per 1000 views
   untuk memotong konten mereka. Kamu upload di akunmu sendiri, kirim link, lalu dibayar sesuai views
   yang terverifikasi. Contoh marketplace: Whop Content Rewards, Vyro, ClipAffiliates.
2. **YouTube Shorts lewat YouTube Partner Program.** Tersedia di Indonesia, tapi RPM Shorts kecil.
   Hitung sebagai bonus, bukan sumber utama.
3. **TikTok Creator Rewards: per Oktober 2026 belum dibuka untuk akun Indonesia** (hanya AS, Inggris,
   Jerman, Jepang, Korea Selatan, Prancis, Meksiko, Brasil). Cek menu TikTok Studio, karena ini bisa berubah.

### Tarif per 1000 views (CPM) clipping campaign, data akhir 2026

| Sumber data | Angka |
|---|---|
| Median semua campaign (707 campaign, 10 Nov 2026) | **$1,09 / 1000 views** |
| Median per platform | TikTok $1,00 · Instagram $1,20 · YouTube $1,43 |
| Kisaran umum | $0,50-$3 (tarif > $3 biasanya syaratnya lebih ketat) |
| Potongan platform | sekitar 10% dari payout CPM |

Angka di atas adalah tarif yang **diiklankan**, bukan penghasilan pasti. Payout bergantung pada views
yang lolos verifikasi dan sisa budget campaign.

**Simulasi:** 4 klip/hari × 3 platform = 84 upload/minggu. Kalau rata-rata 3.000 views per upload,
totalnya 252.000 views × $1 = **± $250/minggu sebelum potongan**. Kenyataannya views itu tidak merata:
kebanyakan klip sepi dan 1-2 klip meledak. Karena itu **volume + hook yang kuat** adalah kuncinya, dan
alat ini dibuat untuk mempercepat keduanya.

### Alur kerja harian (± 2 jam untuk 4-6 klip)

1. Pilih 1-2 campaign dengan CPM bagus dan **budget masih banyak**. Baca brief-nya: durasi, hashtag/tag
   wajib, larangan.
2. Download video sumber yang diberikan campaign, lalu jalankan
   `python -m clipper clip video.mp4 -n 8 --niche "..."`.
3. Tonton 3 detik pertama tiap klip **tanpa suara**. Kalau hook di layar tidak bikin penasaran,
   ganti dengan salah satu hook alternatif di `POSTING.md`, lalu `render --only N`.
4. Upload ke TikTok, Reels, dan Shorts dengan caption dan hashtag dari `POSTING.md` plus tag wajib campaign.
5. Kirim link ke campaign. Catat views 24 jam & 72 jam di spreadsheet beserta rumus hook yang dipakai.
6. Tiap minggu: ulangi rumus hook dan jenis momen yang menang, buang yang kalah.

### Aturan main (jangan dilanggar)

- **Hanya potong konten yang kamu punya izinnya** (konten campaign memang memberi izin). Memotong konten
  orang lain tanpa izin berisiko kena klaim hak cipta, strike, dan tidak dibayar.
- **Jangan beli views/bot.** Campaign memeriksa kualitas views; akun bisa didiskualifikasi dan payout hangus.
- Kalau campaign-nya promosi brand, aktifkan label konten berbayar / *paid partnership* sesuai aturan platform.
- Hook harus jujur sesuai isi klip. Clickbait palsu menurunkan retensi, dan klip bisa ditolak campaign.

## 4. Tips hook

Baca **[HOOK_PLAYBOOK.md](HOOK_PLAYBOOK.md)**: anatomi hook, 22 rumus dengan contoh, contoh penulisan ulang
hook lemah jadi kuat, bank hook per niche, dan sistem A/B test.

## 5. Masalah umum

| Masalah | Solusi |
|---|---|
| `ffmpeg tidak ditemukan` | install ffmpeg (langkah 1), tutup lalu buka lagi terminal |
| Transkrip lambat | pakai `--whisper-model base`, atau GPU NVIDIA dengan `medium`/`large-v3` |
| Kata di subtitle salah | edit file `.srt` hasil Whisper/YouTube lalu pakai `--transcript`, atau edit file `.ass` |
| Font subtitle berbeda | pasang font (mis. Montserrat ExtraBold) lalu `--font "Montserrat ExtraBold"` |
| `--layout face` crop di tengah terus | install `pip install "opencv-python-headless<5"`; wajah harus menghadap kamera |
| `[AI] tidak dipakai (...)` | jalankan `ant auth login` atau set `ANTHROPIC_API_KEY`; alat tetap jalan dengan heuristik |

## Pengembangan

```bash
pip install -r requirements.txt
python -m pytest -q        # 28 test, termasuk render end-to-end (butuh ffmpeg)
```

Struktur: `clipper/transcript.py` (Whisper & SRT), `hooks.py` (rumus & skor hook), `moments.py`
(pemilih momen heuristik), `ai.py` (Claude), `captions.py` (subtitle ASS), `face.py` (reframe wajah),
`render.py` (ffmpeg), `cli.py` (perintah).
