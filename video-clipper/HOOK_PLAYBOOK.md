# Hook Playbook untuk Clipper

> Penonton memutuskan scroll atau berhenti dalam **1-3 detik**. Isi klipmu sebagus apa pun tidak ada
> artinya kalau hook-nya gagal. Dokumen ini adalah standar yang juga dipakai mesin hook di alat ini
> (`python -m clipper score` dan mode AI).

## 1. Anatomi hook: 4 lapis yang harus kompak

| Lapis | Apa | Untuk klip podcast/wawancara |
|---|---|---|
| **Visual** | frame pertama harus "hidup": wajah dekat, gerakan, ekspresi | mulai di frame saat pembicara sedang ekspresif, bukan diam |
| **Teks** | judul di layar, maks. 10 kata (ideal 5-8) | banner putih di atas: menambah konteks + rasa penasaran |
| **Verbal** | kalimat pertama yang diucapkan | buang "jadi…", "oke…", salam. Mulai dari kalimat terkuat (atau cold open) |
| **Audio** | energi suara, musik, efek | normalisasi -14 LUFS (otomatis), musik trending pelan kalau diizinkan |

Aturan emas: **teks hook tidak mengulang kalimat yang diucapkan.** Teks memberi *konteks/taruhan*,
suara memberi *bukti*. Contoh:

- Diucapkan: "Waktu itu saya cuma punya uang 50 ribu di rekening."
- Teks hook: **"Dari 50 ribu jadi punya 12 cabang"** (menjanjikan perjalanan, bukan mengulang)

## 2. Tiga teknik khusus clipper

1. **Cold open (teaser).** Ambil 2-6 detik paling nendang dari tengah/akhir klip, putar di awal, lalu
   klip berjalan normal. Penonton bertahan untuk tahu konteksnya. (Otomatis di alat ini kalau momennya
   cocok; atur manual lewat `cold_open` di `clips.json`.)
2. **Mulai di tengah aksi (in medias res).** Potong semua pengantar. Klip dimulai tepat di kalimat yang
   memancing: pertanyaan host yang tajam, pernyataan kontroversial, atau awal cerita.
3. **Headline konteks.** Penonton tidak kenal tamunya, jadi beri identitas yang bikin penasaran:
   *"Pengusaha umur 24 ngaku pernah tidur di masjid"*, *"Dokter jantung jujur soal kopi"*.

## 3. 22 rumus hook + contoh

| # | Rumus | Pola | Contoh |
|---|---|---|---|
| 1 | Curiosity gap | Ternyata … bukan soal … | Ternyata orang kaya nggak nabung kayak kita |
| 2 | Kesalahan umum | Kesalahan … yang bikin … | Kesalahan nabung yang bikin kamu tetap miskin |
| 3 | Larangan | Jangan … sebelum … | Jangan ambil KPR sebelum tahu ini |
| 4 | Berhenti | Berhenti … | Berhenti olahraga pagi kalau tujuanmu ini |
| 5 | Angka spesifik | [angka] hal/cara/alasan … | 3 kalimat yang bikin HRD langsung terima kamu |
| 6 | Rahasia orang dalam | Rahasia … yang jarang … | Rahasia restoran yang nggak mau kamu tahu |
| 7 | Kontrarian | Unpopular opinion: … | Unpopular opinion: kerja keras itu overrated |
| 8 | Cerita personal | Aku hampir … gara-gara … | Aku hampir bangkrut gara-gara satu keputusan ini |
| 9 | Transformasi | Dari … jadi … | Dari utang 200 juta jadi punya 3 usaha |
| 10 | Pertanyaan langsung | Kenapa …? | Kenapa orang pintar sering miskin? |
| 11 | Callout | Kalau kamu …, dengerin ini | Kalau gajimu habis sebelum tanggal 20, dengerin ini |
| 12 | Fakta mengejutkan | [persen/angka] orang … | 90% orang salah cara minum air putih |
| 13 | Peringatan | Hati-hati, … bisa … | Hati-hati, paylater bisa jadi jebakan |
| 14 | Pengakuan | Jujur, aku nyesel … | Jujur, aku nyesel baru tahu ini umur 30 |
| 15 | Mitos vs fakta | Mitos … yang masih dipercaya | Mitos diet yang masih dipercaya banyak orang |
| 16 | Mayoritas tidak sadar | Kebanyakan orang nggak sadar … | Kebanyakan orang nggak sadar HP-nya nguping |
| 17 | Perbandingan | Orang biasa vs orang … | Cara orang biasa vs orang kaya pakai gaji pertama |
| 18 | Reaksi studio | Jawabannya bikin … | Jawabannya bikin satu studio diam |
| 19 | Cara cepat | Cara paling gampang … | Cara paling gampang bangun pagi tanpa alarm |
| 20 | Prediksi | Dalam [waktu], … bakal … | Dalam 5 tahun, pekerjaan ini bakal hilang |
| 21 | Taruhan tinggi | Satu … yang ngubah … | Satu telepon yang ngubah hidupnya selamanya |
| 22 | Debat | Setuju nggak? … | Setuju nggak? Kuliah itu cuma buang waktu |

> Contoh di tabel hanya **pola**. Angka, klaim, dan cerita di hook kamu harus berasal dari isi klip itu
> sendiri. Jangan mengarang statistik.

**Penguat yang bisa ditempel ke rumus mana pun:** angka spesifik (Rp 3,2 juta, bukan "jutaan"),
kata "kamu", kontras ("tapi", "padahal", "justru"), urgensi ("sekarang", "sebelum terlambat"),
identitas ("umur 24", "ibu rumah tangga", "mantan karyawan bank").

## 4. Dari lemah jadi kuat (contoh penulisan ulang)

| Lemah (skor rendah) | Kenapa lemah | Kuat |
|---|---|---|
| Halo guys balik lagi di channel aku | salam, nol rasa penasaran | Aku hampir dipecat gara-gara satu email |
| Tips mengatur keuangan | umum, tidak ada taruhan | 3 kesalahan uang yang bikin gajimu numpang lewat |
| Podcast bareng pengusaha sukses | tidak ada konflik | Pengusaha ini ngaku pernah tidur di mobil 6 bulan |
| Pentingnya dana darurat | menggurui | Jangan investasi sebelum punya uang ini |
| Cerita lucu waktu kuliah | "lucu" tidak membuktikan apa-apa | Dosen ini bikin satu kelas nggak bisa berhenti ketawa |
| Bahaya begadang | sudah sering dengar | Dokter tidur jujur: ini yang terjadi ke otakmu pas begadang |
| Pendapat saya soal AI | tidak jelas posisinya | Unpopular opinion: AI bukan ancaman buat kerjaanmu |
| Pengalaman kerja di luar negeri | datar | Gaji 40 juta di Jepang, tapi ini yang nggak diceritain |
| Membahas cara diet | kata kerja pasif | Kenapa diet kamu selalu gagal di minggu kedua? |
| Wawancara dengan dokter | konteks tanpa janji | Dokter jantung jujur: kopi itu musuh atau teman? |

Uji sendiri: `python -m clipper score "hook kamu"`. Target **>= 65 (B)**, idealnya **>= 80 (A)**.

## 5. Checklist hook (cek sebelum render)

- [ ] Kalimat pertama yang diucapkan langsung ke inti (tanpa "jadi", "oke", salam)
- [ ] Teks di layar <= 10 kata dan terbaca dalam 2 detik
- [ ] Ada minimal 1 pemicu: pertanyaan, kontras, angka, peringatan, cerita, atau opini berani
- [ ] Teks hook menambah konteks dan tidak mengulang ucapan
- [ ] Tidak membocorkan punchline atau jawaban
- [ ] Jujur, sesuai dengan isi klip
- [ ] Frame pertama "hidup" (wajah/ekspresi/gerak), bukan layar diam

## 6. Bank hook per niche

**Bisnis & keuangan:** "Bisnis ini modalnya 2 juta, omzetnya bikin kaget" · "Kenapa gaji naik tapi
tabungan nggak?" · "Kesalahan pertama yang bikin UMKM tutup" · "Orang kaya nggak pernah beli ini pakai cash"

**Karier & kerja:** "Jangan bilang ini pas interview" · "HRD jujur soal alasan kamu nggak dipanggil" ·
"Resign tanpa rencana? Dengerin ini dulu"

**Relationship:** "Tanda dia cuma butuh kamu pas lagi sepi" · "Kesalahan yang bikin hubungan 5 tahun
bubar" · "Unpopular opinion: cemburu itu bukan tanda sayang"

**Kesehatan & fitness:** "Kebanyakan orang salah minum air putih" · "Dokter ini nggak pernah makan
makanan ini" · "Kenapa perut tetap buncit padahal sudah diet?"

**Motivasi & self-improvement:** "Aku buang 3 tahun gara-gara kebiasaan ini" · "Orang sukses bangun
jam 5? Ternyata bukan itu rahasianya" · "Satu kalimat yang ngubah cara aku mikir"

**Gaming / streamer:** "Dia nggak sadar lagi live…" · "Momen paling chaos di stream semalam" ·
"Satu keputusan yang bikin satu tim marah"

**Edukasi & sains:** "Fakta luar angkasa yang bikin merinding" · "Kenapa langit nggak ungu?" ·
"Guru sejarah nggak pernah ngajarin ini"

**Komedi:** "Jawaban paling nggak terduga tahun ini" · "Host-nya sampai nggak bisa lanjut" ·
"Tunggu sampai dia sadar…"

## 7. Sistem A/B test hook (biar tahu apa yang menang)

1. Tiap klip punya **3 hook alternatif** di `POSTING.md`. Pakai hook berbeda di tiap platform
   (TikTok = hook A, Reels = hook B, Shorts = hook C).
2. Catat di spreadsheet: tanggal, campaign, rumus hook, durasi, views 24 jam, views 72 jam, rata-rata
   durasi tonton (kalau ada).
3. Setelah 20-30 klip, urutkan per rumus. Rumus dengan views median tertinggi jadi rumus utama minggu
   depan. Sisihkan 20% klip untuk mencoba rumus baru.
4. Perhatikan **retensi 3 detik** di analytics. Kalau rendah, berarti hook visual/teks yang gagal, bukan isinya.

## 8. Caption & CTA yang memancing interaksi

- Pertanyaan pilihan: "Tim A atau tim B? 👇"
- Minta pendapat: "Setuju nggak sama dia?"
- Pancing cerita: "Kamu pernah ngalamin ini juga?"
- Simpan/kirim: "Kirim ke teman yang butuh denger ini"
- Hindari "follow ya guys". Lebih baik "Part 2 kalau tembus 1000 komentar" (hanya kalau memang ada part 2).
