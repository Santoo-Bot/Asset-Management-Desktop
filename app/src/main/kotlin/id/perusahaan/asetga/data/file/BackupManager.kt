package id.perusahaan.asetga.data.file

import androidx.room.useWriterConnection
import id.perusahaan.asetga.data.local.AppDatabase
import id.perusahaan.asetga.domain.model.AppResult
import id.perusahaan.asetga.domain.model.AuditAction
import id.perusahaan.asetga.domain.model.AuditEntityType
import id.perusahaan.asetga.domain.repository.AuditLogRepository
import id.perusahaan.asetga.domain.security.BackupCrypto
import id.perusahaan.asetga.domain.session.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Kemajuan backup/restore untuk progress bar: [done] dari [total] langkah (foto + database). */
data class BackupProgress(val done: Int, val total: Int, val label: String)

/**
 * Backup = ZIP berisi database + folder foto, lalu dienkripsi (AES-256-GCM, [BackupCrypto]).
 *
 * Formatnya SAMA PERSIS dengan aplikasi Android (`.gabak`, `manifest.txt`, `db/aset_ga.db`, `photos/...`)
 * sehingga file backup dari HP bisa di-restore di komputer dan sebaliknya.
 */
class BackupManager(
    private val paths: AppPaths,
    private val db: AppDatabase,
    private val audit: AuditLogRepository,
    private val session: SessionManager,
) {
    fun suggestedFileName(): String =
        "aset-ga-backup-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.gabak"

    suspend fun backup(
        target: File,
        passphrase: String,
        onProgress: (BackupProgress) -> Unit = {},
    ): AppResult<Long> = withContext(Dispatchers.IO) {
        if (session.currentUser?.role?.canEditData != true) return@withContext AppResult.Failure("Anda tidak memiliki akses backup")
        if (passphrase.length < BackupCrypto.MIN_PASSPHRASE) return@withContext AppResult.Failure("Passphrase minimal ${BackupCrypto.MIN_PASSPHRASE} karakter")
        // Catat dulu agar log backup ikut tersimpan di dalam file backup.
        audit.log(AuditEntityType.SYSTEM, "backup", AuditAction.UPDATE, "Backup data dibuat (desktop)")

        paths.tempDir.mkdirs()
        val snapshot = File(paths.tempDir, "snapshot-${System.nanoTime()}.db")
        val partial = File(target.parentFile, target.name + ".part")
        try {
            // Salinan database yang konsisten walau aplikasi sedang berjalan.
            snapshotDatabase(snapshot)
            val photos = paths.photoDir.listFiles()?.filter { it.isFile }.orEmpty()
            val total = photos.size + 1
            onProgress(BackupProgress(0, total, "Menyalin database"))

            BufferedOutputStream(partial.outputStream(), BUFFER).use { raw ->
                BackupCrypto.encrypting(raw, passphrase.toCharArray()).use { enc ->
                    ZipOutputStream(BufferedOutputStream(enc, BUFFER)).use { zip ->
                        zip.putNextEntry(ZipEntry(MANIFEST))
                        zip.write("app=aset-ga\nformat=1\ncreated=${LocalDateTime.now()}\nsource=desktop\n".toByteArray())
                        zip.closeEntry()

                        zip.setLevel(Deflater.DEFAULT_COMPRESSION)
                        zip.putNextEntry(ZipEntry(DB_ENTRY))
                        snapshot.inputStream().use { it.copyTo(zip, BUFFER) }
                        zip.closeEntry()
                        onProgress(BackupProgress(1, total, "Database tersalin"))

                        // JPEG sudah terkompres: simpan tanpa kompresi ulang agar jauh lebih cepat.
                        zip.setLevel(Deflater.NO_COMPRESSION)
                        photos.forEachIndexed { i, f ->
                            zip.putNextEntry(ZipEntry("${PhotoStorage.DIR}/${f.name}"))
                            f.inputStream().use { it.copyTo(zip, BUFFER) }
                            zip.closeEntry()
                            onProgress(BackupProgress(i + 2, total, "Foto ${i + 1} dari ${photos.size}"))
                        }
                    }
                }
            }
            if (target.exists() && !target.delete()) throw IOException("File tujuan tidak dapat ditimpa")
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
            AppResult.Success(target.length())
        } catch (e: Exception) {
            partial.delete()
            AppResult.Failure("Backup gagal: ${e.message}")
        } finally {
            snapshot.delete()
        }
    }

    private suspend fun snapshotDatabase(out: File) {
        out.delete()
        val escaped = out.absolutePath.replace("'", "''")
        db.useWriterConnection { t ->
            t.usePrepared("VACUUM INTO '$escaped'") { it.step() }
        }
        if (!isSqlite(out)) throw IOException("Gagal menyalin database")
    }

    /**
     * Tahap 1 restore: dekripsi & periksa file backup ke folder sementara. Data lama BELUM diubah.
     * Bila valid, kembalikan [PreparedRestore] yang kemudian diterapkan dengan [applyRestore]
     * setelah database ditutup.
     */
    suspend fun prepareRestore(
        source: File,
        passphrase: String,
        /** True saat aplikasi baru dipasang (belum ada akun): restore boleh tanpa login. */
        firstRun: Boolean = false,
        onProgress: (BackupProgress) -> Unit = {},
    ): AppResult<PreparedRestore> = withContext(Dispatchers.IO) {
        if (firstRun) {
            if (db.userDao().count() > 0) return@withContext AppResult.Failure("Sudah ada akun di komputer ini. Masuk sebagai Admin GA untuk restore.")
        } else if (session.currentUser?.role?.canManageMaster != true) {
            return@withContext AppResult.Failure("Hanya Admin GA yang dapat me-restore data")
        }
        val work = File(paths.tempDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            onProgress(BackupProgress(0, 2, "Mendekripsi file backup"))
            val zipFile = File(work, "backup.zip")
            source.inputStream().buffered(BUFFER).use { inp ->
                zipFile.outputStream().buffered(BUFFER).use { BackupCrypto.decrypt(inp, it, passphrase.toCharArray()) }
            }
            onProgress(BackupProgress(1, 2, "Membuka isi backup"))

            val extracted = File(work, "data").apply { mkdirs() }
            var hasDb = false
            var photoCount = 0
            ZipInputStream(zipFile.inputStream().buffered(BUFFER)).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    val name = e.name
                    // Tolak path traversal (../) dan entri di luar daftar yang dikenal.
                    val allowed = name == DB_ENTRY || name == MANIFEST || (name.startsWith("${PhotoStorage.DIR}/") && !name.contains(".."))
                    if (allowed && !e.isDirectory) {
                        val out = File(extracted, name)
                        if (!out.canonicalPath.startsWith(extracted.canonicalPath + File.separator)) throw IOException("Entri backup tidak valid")
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zip.copyTo(it, BUFFER) }
                        if (name == DB_ENTRY) hasDb = true else if (name != MANIFEST) photoCount++
                    }
                    e = zip.nextEntry
                }
            }
            zipFile.delete()
            val newDb = File(extracted, DB_ENTRY)
            if (!hasDb || !isSqlite(newDb)) {
                work.deleteRecursively()
                return@withContext AppResult.Failure("Backup tidak berisi database yang valid")
            }
            val version = userVersion(newDb)
            if (version > AppDatabase.VERSION) {
                work.deleteRecursively()
                return@withContext AppResult.Failure(
                    "Backup ini dibuat oleh versi aplikasi yang lebih baru (skema $version). Perbarui Aset GA Desktop terlebih dahulu.",
                )
            }
            onProgress(BackupProgress(2, 2, "Backup valid"))
            AppResult.Success(PreparedRestore(work, newDb, File(extracted, PhotoStorage.DIR), photoCount, version))
        } catch (e: BackupCrypto.WrongPassphraseException) {
            work.deleteRecursively()
            AppResult.Failure(e.message ?: "Passphrase salah")
        } catch (e: BackupCrypto.NotABackupException) {
            work.deleteRecursively()
            AppResult.Failure(e.message ?: "Bukan file backup")
        } catch (e: Exception) {
            work.deleteRecursively()
            AppResult.Failure("Restore gagal: ${e.message}")
        }
    }

    data class PreparedRestore(
        internal val workDir: File,
        internal val dbFile: File,
        internal val photoDir: File,
        val photoCount: Int,
        val schemaVersion: Int,
    )

    companion object {
        const val DB_ENTRY = "db/${AppDatabase.NAME}"
        const val MANIFEST = "manifest.txt"
        const val EXTENSION = "gabak"
        private const val BUFFER = 256 * 1024

        /**
         * Tahap 2 restore. WAJIB dipanggil setelah database ditutup. Data lama dipindahkan ke
         * folder "sebelum-restore" (bukan dihapus) sehingga masih bisa dikembalikan secara manual.
         */
        fun applyRestore(paths: AppPaths, prepared: PreparedRestore) {
            try {
                val keep = paths.preRestoreDir
                keep.deleteRecursively()
                keep.mkdirs()
                val db = paths.databaseFile
                listOf(db, File(db.path + "-wal"), File(db.path + "-shm")).forEach { f ->
                    if (f.exists()) moveOrCopy(f, File(keep, "databases/${f.name}"))
                }
                if (paths.photoDir.exists()) moveOrCopy(paths.photoDir, File(keep, PhotoStorage.DIR))

                paths.databaseDir.mkdirs()
                moveOrCopy(prepared.dbFile, db)
                if (prepared.photoDir.exists()) moveOrCopy(prepared.photoDir, paths.photoDir)
                paths.photoDir.mkdirs()
            } finally {
                prepared.workDir.deleteRecursively()
            }
        }

        fun discard(prepared: PreparedRestore) {
            prepared.workDir.deleteRecursively()
        }

        private fun moveOrCopy(from: File, to: File) {
            to.parentFile?.mkdirs()
            if (to.exists()) to.deleteRecursively()
            if (!from.renameTo(to)) {
                from.copyRecursively(to, overwrite = true)
                from.deleteRecursively()
            }
        }

        fun isSqlite(file: File): Boolean = runCatching {
            file.inputStream().use { val head = ByteArray(16); it.read(head) == 16 && String(head, 0, 15, Charsets.US_ASCII) == "SQLite format 3" }
        }.getOrDefault(false)

        /** PRAGMA user_version dibaca langsung dari header file SQLite (offset 60, big-endian). */
        fun userVersion(file: File): Int = file.inputStream().use { input ->
            val head = ByteArray(64)
            if (input.read(head) < 64) return 0
            ((head[60].toInt() and 0xFF) shl 24) or ((head[61].toInt() and 0xFF) shl 16) or
                ((head[62].toInt() and 0xFF) shl 8) or (head[63].toInt() and 0xFF)
        }
    }
}
