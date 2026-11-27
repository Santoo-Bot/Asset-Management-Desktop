# Integrasi sinkron Wi-Fi untuk aplikasi Android

File `0001-sinkron-wifi-dengan-desktop.patch` menambahkan menu **Lainnya → Sinkron dengan komputer** ke aplikasi Android [Aset GA](https://github.com/Santoo-Bot/Asset-Management), sehingga HP bisa sinkron dua arah dengan Aset GA Desktop.

Status pengujian (sudah dijalankan pada kode Android commit terbaru):
- `./gradlew testDebugUnitTest`: **109 test lolos**, termasuk test baru `AndroidSyncTest`.
- `./gradlew assembleDebug`: APK berhasil dibangun.

## Cara memasang patch

Di komputer yang punya clone repo Android:

```bash
cd Asset-Management
git checkout main
git pull
git am /path/ke/Asset-Management-Desktop/android-integration/0001-sinkron-wifi-dengan-desktop.patch
git push
```

GitHub Actions di repo Android akan membangun APK baru seperti biasa (tab Releases).

Tanpa terminal: buka sesi Claude Code dengan repo `Asset-Management` yang diberi akses tulis, lalu minta Claude menerapkan patch ini.

## Isi perubahan

| File | Perubahan |
|---|---|
| `sync/SyncEngine.kt`, `sync/SyncProtocol.kt`, `sync/SyncPeer.kt` | Mesin sinkron. Isinya **identik** dengan `app/src/main/kotlin/id/perusahaan/asetga/sync/` di repo desktop. Bila salah satu diubah, salin ke repo lainnya. |
| `data/sync/AndroidSync.kt` | Adaptor database (Room) + `SyncManager`. Pasangan dan id perangkat disimpan di SharedPreferences, jadi tidak ikut tersalin lewat backup. |
| `ui/feature/sync/SyncScreen.kt` | Layar: pindai QR komputer, *Sinkron sekarang*, riwayat terakhir, dan bentrok. |
| `di/AppModule.kt` | Memasang trigger pencatat penghapusan saat database dibuka. |
| `data/file/DataResetManager.kt` | Reset data di HP tidak ikut menghapus data di komputer. |
| `AndroidManifest.xml`, `res/xml/network_security_config.xml` | Izin `INTERNET` dan HTTP ke IP lokal. Isi pesan tetap terenkripsi AES-256-GCM dengan kode pasangan. |
| `MoreScreen.kt`, `MainScaffold.kt`, `Routes.kt` | Menu dan navigasi. |

Skema database **tetap versi 13**. Tabel `sync_tombstones` dan trigger-nya berada di luar skema Room, jadi file backup `.gabak` tetap bisa dipertukarkan dengan versi lama.
