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

        fun default(): AppPaths {
            System.getenv("ASETGA_DATA_DIR")?.takeIf { it.isNotBlank() }?.let { return AppPaths(File(it)) }
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val home = System.getProperty("user.home")
            val base = when {
                os.contains("win") -> System.getenv("LOCALAPPDATA")?.let(::File) ?: File(home, "AppData/Local")
                os.contains("mac") -> File(home, "Library/Application Support")
                else -> System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File) ?: File(home, ".local/share")
            }
            return AppPaths(File(base, APP_DIR))
        }
    }
}
