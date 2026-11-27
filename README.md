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

Saat ini sinkron memakai **file backup `.gabak`** (ZIP berisi database + foto, terenkripsi AES-256-GCM dengan passphrase). Formatnya sama persis dengan aplikasi Android.

**Dari HP ke komputer**
1. Di HP: *Lainnya → Backup & restore → Simpan backup…* (simpan ke Google Drive atau penyimpanan HP).
2. Pindahkan file `.gabak` ke komputer (Google Drive untuk desktop, kabel USB, WhatsApp Web, dll.).
3. Di komputer: *Backup & sinkron → Pilih file backup…*, lalu masukkan passphrase yang sama.

**Dari komputer ke HP**
1. Di komputer: *Backup & sinkron → Backup ke file…*.
2. Di HP: *Lainnya → Backup & restore → Pilih file backup (.gabak)…*.

> Restore **mengganti seluruh data**. Pastikan hanya satu perangkat yang dipakai mengubah data di antara dua sinkronisasi. Sebelum mengganti data, versi desktop menyimpan data lama di folder `sebelum-restore`.

## 4. Fitur

| Fitur | Desktop | Catatan |
|---|---|---|
| Login, akun pertama, kunci aplikasi (PIN / kata sandi) | ✅ | Terkunci otomatis bila jendela diminimalkan > 1 menit |
| Dashboard (nilai buku, rusak, garansi, servis, reorder, polis) | ✅ | |
| Daftar aset: tabel, cari, filter, urutkan, hapus massal | ✅ | |
| Detail aset: foto, penyusutan, riwayat mutasi/servis/perubahan, Write Off | ✅ | |
| Tambah/ubah aset + foto dari file | ✅ | |
| Master data (kategori, lokasi, divisi, departemen, vendor, satuan, status, asuransi) | ✅ | |
| Pengguna & peran, audit log, pengaturan, hapus data | ✅ | |
| Backup / restore `.gabak` (kompatibel Android) | ✅ | |
| Mutasi & servis (input baru) | ⏳ | Data dari HP sudah tampil di detail aset |
| Stok barang, stock opname, asuransi (layar kelola) | ⏳ | Data & repository sudah ada, tinggal layar |
| Import/export Excel, cetak label QR | ⏳ | |
| Sinkron otomatis dua arah lewat Wi-Fi | ⏳ | Lihat rencana di bawah |

### Rencana sinkron otomatis (tahap 2)
Semua tabel sudah memakai ID UUID serta kolom `updatedAt` / `deletedAt` / `syncState`, jadi siap untuk sinkron per baris:
- Desktop menjalankan server kecil di jaringan lokal. HP dipasangkan dengan memindai QR di layar komputer.
- Hanya baris yang berubah sejak sinkron terakhir yang dikirim. Foto (`photos/<uuid>.jpg`, tidak pernah berubah) cukup dikirim bila belum ada di perangkat tujuan.
- Butuh pembaruan kecil di aplikasi Android: penanda hapus (tombstone) dan layar "Sinkron dengan Desktop".

## 5. Pengembangan

Prasyarat: JDK 17+ (IntelliJ IDEA atau Android Studio).

```bash
./gradlew :app:run          # jalankan aplikasi
./gradlew :app:test         # unit test (domain, Room, backup → restore)
./gradlew :app:packageReleaseMsi   # installer Windows (jalankan di Windows)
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
├── data/file/         ← khusus desktop: AppPaths, PhotoStorage, BackupManager, DataResetManager
├── di/AppContainer.kt ← pengganti Hilt
└── ui/                ← layar desktop (sidebar, tabel, dialog)
```

Bila entity di aplikasi Android berubah (versi skema naik), salin perubahan entity, DAO, dan migrasinya ke sini, lalu naikkan `AppDatabase.VERSION`. Backup dari versi Android yang lebih baru ditolak dengan pesan yang jelas, bukan merusak data.
