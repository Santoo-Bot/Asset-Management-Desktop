# Aset GA Desktop: Sistem Manajemen Aset & Inventaris (Windows)

Versi desktop dari aplikasi Android [Aset GA](https://github.com/Santoo-Bot/Asset-Management). Aplikasi berjalan **offline** dengan **penyimpanan lokal** di komputer. Data bisa dipindahkan bolak-balik dengan HP lewat file backup `.gabak` yang sama.

Kotlin · Compose Multiplatform (Desktop, Material 3) · Room 2.7 (SQLite bawaan) · Paging 3 · kotlinx.coroutines.

Logika bisnis **disalin langsung dari aplikasi Android** dan tidak ditulis ulang. Bagian yang disalin: `domain/`, entity & DAO Room, repository, dan sebagian besar ViewModel. Karena skema databasenya identik (versi 13), backup dari HP bisa dibuka di komputer dan sebaliknya.

---

## 1. Memasang di Windows

Setiap push ke `main` dibuild otomatis oleh GitHub Actions. Hasilnya **installer `.msi` diterbitkan ke tab Releases**.

1. Buka repo → **Releases** → rilis paling atas (`Aset GA Desktop build N`).
2. Unduh `AsetGA-Desktop-1.0.N.msi`, lalu jalankan.
3. Jika SmartScreen memperingatkan ("Windows protected your PC"), klik **More info → Run anyway**. Installer belum ditandatangani sertifikat code-signing.
4. Aplikasi muncul di Start Menu dengan nama **Aset GA**.

Installer dipasang per pengguna, jadi tidak perlu hak administrator. Versi baru tinggal dipasang di atas versi lama dan **data tidak terhapus**.

### Versi portable (tanpa installer)
Cocok untuk komputer tanpa hak admin, atau untuk dibawa di flashdisk.

1. Dari rilis yang sama, unduh `AsetGA-Desktop-1.0.N-portable.zip`.
2. Ekstrak ke folder mana saja (mis. `D:\AsetGA` atau flashdisk). **Jangan dijalankan langsung dari dalam ZIP.**
3. Jalankan `AsetGA\AsetGA.exe`. Java tidak perlu dipasang karena runtime-nya sudah ikut di dalam folder.

Data (database & foto) disimpan di folder `AsetGA\data` di samping `AsetGA.exe`, jadi seluruh folder bisa dipindah atau disalin ke komputer lain beserta datanya. Penentunya adalah file `portable.txt`. Hapus file itu bila ingin memakai lokasi data biasa (`%LOCALAPPDATA%\AsetGA`). Bila folder aplikasi tidak bisa ditulisi (mis. diletakkan di `C:\Program Files`), aplikasi otomatis memakai lokasi data biasa.

Memperbarui versi portable: ekstrak ZIP baru, lalu salin folder `data` lama ke folder baru. Atau cukup timpa semua file kecuali folder `data`.

> Tutup aplikasi sebelum menyalin/memindah folder `data`, dan jangan jalankan dua salinan aplikasi untuk folder data yang sama secara bersamaan.

### Pertama kali dibuka
- **Belum punya data:** buat akun Admin GA pertama.
- **Sudah punya data di HP:** klik *"Sudah punya data di HP? Pulihkan dari file backup"*, lalu ikuti langkah di bagian 3.

## 2. Lokasi data (penyimpanan lokal)

| Isi | Lokasi di Windows |
|---|---|
| Database | `%LOCALAPPDATA%\AsetGA\databases\aset_ga.db` |
| Foto | `%LOCALAPPDATA%\AsetGA\photos\` |
| Data sebelum restore terakhir | `%LOCALAPPDATA%\AsetGA\sebelum-restore\` |
| Log galat | `%LOCALAPPDATA%\AsetGA\logs\crash.log` |

Lokasi ini bisa dipindah (mis. ke drive `D:` yang lebih lega untuk banyak foto) dengan variabel lingkungan `ASETGA_DATA_DIR`. Menu **Backup & sinkron → Buka folder** membuka lokasi data di Explorer.

Penanganan foto dalam jumlah banyak:
- Foto yang ditambahkan dari komputer dikompres dengan aturan yang sama seperti di HP: sisi terpanjang maks. 1280 px, JPEG 80%, dan orientasi EXIF diterapkan.
- Daftar aset memuat data per halaman (paging), dan thumbnail didekode kecil (subsampling) lalu disimpan di cache memori. Puluhan ribu aset dan foto tetap lancar di-scroll.
- Saat backup, foto tidak dikompres ulang (sudah JPEG), sehingga backup besar tetap cepat.

## 3. Sinkron HP ⇄ Komputer

Ada dua cara. Keduanya memakai data dan foto yang sama.

### A. Sinkron Wi-Fi dua arah (otomatis per perubahan)
Butuh aplikasi Android versi baru. Lihat [`android-integration/`](android-integration/README.md): patch-nya sudah diuji, tinggal diterapkan.

1. **Sekali saja:** samakan data lewat backup/restore (cara B), supaya kedua perangkat berangkat dari data yang sama.
2. Di komputer: menu **Sinkron Wi-Fi** → nyalakan server. Bila Windows Firewall bertanya, izinkan untuk jaringan *Private*.
3. Di HP (Wi-Fi yang sama): **Lainnya → Sinkron dengan komputer → Pindai QR komputer**.
4. Berikutnya cukup tekan **Sinkron sekarang** di HP. Server di komputer menyala otomatis setiap aplikasi dibuka.

Cara kerjanya:
- Kedua perangkat bertukar daftar id + waktu ubah setiap baris. Hanya baris yang berbeda yang dikirim, dan foto hanya dikirim bila belum ada. Ribuan foto tidak dikirim ulang.
- Bila baris yang sama diubah di kedua perangkat, **perubahan yang paling akhir** yang dipakai.
- Penghapusan ikut tersinkron. Penghapusan dicatat oleh trigger SQLite di tabel tambahan, jadi skema tetap versi 13 dan backup tetap kompatibel.
- Data yang dibuat terpisah dengan kode sama (mis. kode aset kembar) tidak ditimpa. Data itu dilewati dan ditampilkan sebagai "bentrok" di riwayat.
- Isi pesan dienkripsi AES-256-GCM dengan kode pasangan. *Ganti kode* di komputer memutus HP lama.
- **Hapus data** (reset) hanya berlaku di perangkat itu dan tidak ikut menghapus perangkat lain.
- Dua komputer juga bisa saling sinkron: *Sinkron Wi-Fi → Sinkron dengan komputer lain*.

### B. File backup `.gabak` (ganti seluruh data)
ZIP berisi database + foto, terenkripsi AES-256-GCM dengan passphrase. Formatnya sama persis dengan aplikasi Android.

- **HP → komputer:** di HP *Lainnya → Backup & restore → Simpan backup…*, pindahkan file ke komputer, lalu di komputer *Backup & restore → Pilih file backup…*.
- **Komputer → HP:** di komputer *Backup ke file…*, lalu di HP *Backup & restore → Pilih file backup (.gabak)…*.

> Restore **mengganti seluruh data**. Sebelum itu, versi desktop menyimpan data lama di folder `sebelum-restore`.

## 4. Fitur

Semua fitur aplikasi Android tersedia di desktop.

| Fitur | Catatan desktop |
|---|---|
| Login, akun pertama, kunci aplikasi (PIN / kata sandi) | Terkunci otomatis bila jendela diminimalkan > 1 menit |
| Dashboard | Nilai buku, rusak, garansi, servis, reorder, polis, daftar "perlu tindakan" |
| Aset: tabel, cari, filter, urutkan, pilih banyak, hapus massal | Tabel lebar khusus desktop |
| Detail aset, penyusutan, Write Off, riwayat | Termasuk mutasi, servis, polis asuransi, audit |
| Tambah/ubah aset + foto | Foto dipilih dari file, otomatis dikompres |
| Mutasi & servis (form, jadwal, foto servis) | |
| Stok barang habis pakai (masuk/keluar, reorder) | Scan barcode: scanner USB atau ketik |
| Stock opname (sesi, upload Excel, cek fisik, laporan) | Scanner USB: arahkan ke label, kode langsung diproses |
| Asuransi (polis, aset ditanggung, upload/export Excel) | |
| Import/export Excel & CSV, template import | Hasil export disimpan lewat dialog *Simpan sebagai* |
| Label QR 50×20 mm: PDF, PNG, **cetak langsung** | Dialog printer Windows (atur kertas 50×20 mm, skala 100%) |
| Master data, pengguna & peran, audit log, pengaturan, hapus data | |
| Backup/restore `.gabak` & sinkron Wi-Fi | Lihat bagian 3 |

Layar stok, opname, asuransi, servis, label, dan import/export memakai **kode Compose yang sama dengan aplikasi Android**. Lapisan kompatibilitas kecil (`ui/compat/`) menggantikan kamera dengan input scanner USB, pemilih file Android dengan dialog Windows, dan "Bagikan" dengan "Simpan sebagai".

## 5. Pengembangan

Prasyarat: JDK 17+ (IntelliJ IDEA atau Android Studio).

```bash
./gradlew :app:run          # jalankan aplikasi
./gradlew :app:test         # unit test (domain, Room, backup → restore)
./gradlew :app:packageReleaseMsi   # installer Windows (jalankan di Windows)
./gradlew :app:packagePortableZip  # ZIP portable untuk OS tempat build dijalankan (Windows → AsetGA.exe)
```

Data demo (5.000 aset, akun `admin` / `Admin123!`) untuk mencoba:

```bash
ASETGA_DEMO_DIR=/tmp/asetga-demo ./gradlew :app:test --tests '*DemoDataTest*'
ASETGA_DATA_DIR=/tmp/asetga-demo ./gradlew :app:run
```

### Struktur
```
app/src/main/kotlin/id/perusahaan/asetga/
├── domain/            ← disalin dari Android (model, kalkulasi, validasi, enkripsi backup)
├── data/local/        ← entity, DAO, AppDatabase (skema v13, sama dengan Android)
├── data/repository/   ← disalin dari Android
├── data/file/         ← khusus desktop: AppPaths, PhotoStorage, BackupManager, LabelRenderer (PDFBox), Excel
├── data/sync/         ← server sinkron (HTTP bawaan JDK) & adaptor Room
├── sync/              ← mesin sinkron, Kotlin murni — SAMA dengan aplikasi Android
├── di/AppContainer.kt ← pengganti Hilt
├── ui/compat/         ← pengganti API Android (dialog file, scanner USB, foto)
└── ui/                ← layar desktop + layar hasil port dari Android
```

Bila entity di aplikasi Android berubah (versi skema naik), salin perubahan entity, DAO, dan migrasinya ke sini, lalu naikkan `AppDatabase.VERSION`. Backup dari versi Android yang lebih baru ditolak dengan pesan yang jelas, bukan merusak data.
