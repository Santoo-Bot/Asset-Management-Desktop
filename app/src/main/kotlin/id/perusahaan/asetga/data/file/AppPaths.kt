package id.perusahaan.asetga.data.file

import id.perusahaan.asetga.data.local.AppDatabase
import java.io.File

/**
 * Lokasi data lokal aplikasi desktop. Strukturnya meniru Android agar isi backup bisa langsung dipakai:
 *
 * ```
 * <root>/databases/aset_ga.db   ← database (sama dengan context.getDatabasePath di Android)
 * <root>/photos/<uuid>.jpg      ← foto (path relatif "photos/..." tersimpan di database)
 * ```
 *
 * Default:
 * - Windows: `%LOCALAPPDATA%\AsetGA`
 * - macOS:   `~/Library/Application Support/AsetGA`
 * - Linux:   `$XDG_DATA_HOME/AsetGA` atau `~/.local/share/AsetGA`
 *
 * Dapat diganti dengan variabel lingkungan `ASETGA_DATA_DIR` (mis. untuk menaruh data di drive D:).
 * Versi portable (ZIP) menyimpan data di folder `data` di samping AsetGA.exe, lihat [portableRoot].
 */
class AppPaths(val root: File) {
    /** Padanan `context.filesDir` di Android: path foto di database relatif terhadap folder ini. */
    val filesDir: File get() = root
    val databaseDir: File get() = File(root, "databases")
    val databaseFile: File get() = File(databaseDir, AppDatabase.NAME)
    val photoDir: File get() = File(root, PhotoStorage.DIR)
    val tempDir: File get() = File(root, "tmp")
    /** Salinan data sebelum restore terakhir, untuk berjaga-jaga. */
    val preRestoreDir: File get() = File(root, "sebelum-restore")
    val logDir: File get() = File(root, "logs")

    fun ensureDirs() {
        listOf(root, databaseDir, photoDir, tempDir, logDir).forEach { it.mkdirs() }
    }

    companion object {
        const val APP_DIR = "AsetGA"

        /** Nama file penanda versi portable (diletakkan di samping AsetGA.exe). */
        const val PORTABLE_MARKER = "portable.txt"

        fun default(): AppPaths {
            System.getenv("ASETGA_DATA_DIR")?.takeIf { it.isNotBlank() }?.let { return AppPaths(File(it)) }
            portableRoot()?.let { return AppPaths(it) }
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val home = System.getProperty("user.home")
            val base = when {
                os.contains("win") -> System.getenv("LOCALAPPDATA")?.let(::File) ?: File(home, "AppData/Local")
                os.contains("mac") -> File(home, "Library/Application Support")
                else -> System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File) ?: File(home, ".local/share")
            }
            return AppPaths(File(base, APP_DIR))
        }

        /** Folder aplikasi (berisi AsetGA.exe); jpackage mengisi properti `jpackage.app-path`. */
        fun appDir(): File? = System.getProperty("jpackage.app-path")?.let { File(it).absoluteFile.parentFile }

        /**
         * Versi portable: bila ada [PORTABLE_MARKER] di folder aplikasi, data disimpan di `<folder aplikasi>/data`
         * (bisa dibawa di flashdisk). Bila folder itu tidak bisa ditulisi (mis. di Program Files), pakai lokasi biasa.
         */
        fun portableRoot(): File? {
            val dir = appDir() ?: return null
            if (!File(dir, PORTABLE_MARKER).isFile) return null
            val data = File(dir, "data")
            return data.takeIf { runCatching { it.mkdirs() || it.isDirectory }.getOrDefault(false) && it.canWrite() }
        }

        val isPortable: Boolean get() = portableRoot() != null
    }
}
