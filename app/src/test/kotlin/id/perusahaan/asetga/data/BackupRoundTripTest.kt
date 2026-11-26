package id.perusahaan.asetga.data

import androidx.room.useReaderConnection
import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.data.file.BackupManager
import id.perusahaan.asetga.data.local.AppDatabase
import id.perusahaan.asetga.di.AppContainer
import id.perusahaan.asetga.domain.model.AppResult
import id.perusahaan.asetga.domain.model.Role
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupRoundTripTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun <T> AppResult<T>.ok(): T = when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> throw AssertionError(message + " " + fieldErrors)
    }

    @Test
    fun newDatabase_isSeeded_andHasSchemaVersion13() = runBlocking {
        AppContainer(AppPaths(tmp.newFolder("a"))).use { c ->
            val categories = c.masterData.observeCategories().first()
            assertEquals(7, categories.size)
            val statuses = c.masterData.observeStatuses().first()
            assertEquals(5, statuses.size)
            val hash = c.db.useReaderConnection { t ->
                t.usePrepared("SELECT identity_hash FROM room_master_table") { st -> st.step(); st.getText(0) }
            }
            println("Room identity hash = $hash")
            assertTrue(hash.isNotBlank())
        }
        assertEquals(AppDatabase.VERSION, BackupManager.userVersion(File(tmp.root, "a/databases/${AppDatabase.NAME}")))
    }

    @Test
    fun backup_thenRestoreIntoAnotherFolder_keepsUsersAndPhotos() = runBlocking {
        val src = AppPaths(tmp.newFolder("src"))
        val backupFile = File(tmp.root, "test.gabak")
        AppContainer(src).use { c ->
            val admin = c.users.createUser("admin", "Admin GA", Role.ADMIN, "Rahasia123!").ok()
            c.session.login(admin)
            File(src.photoDir, "foto-1.jpg").writeBytes(ByteArray(5000) { it.toByte() })
            File(src.photoDir, "foto-2.jpg").writeBytes(ByteArray(7000) { (it * 3).toByte() })
            val size = c.backup.backup(backupFile, "passphrase-uji").ok()
            assertTrue(size > 0)
        }

        val dst = AppPaths(tmp.newFolder("dst"))
        AppContainer(dst).use { c ->
            val admin2 = c.users.createUser("lain", "Admin Lain", Role.ADMIN, "Rahasia123!").ok()
            c.session.login(admin2)
            assertTrue(c.backup.prepareRestore(backupFile, "salah-passphrase") is AppResult.Failure)
            val prepared = c.backup.prepareRestore(backupFile, "passphrase-uji").ok()
            assertEquals(2, prepared.photoCount)
            c.close()
            BackupManager.applyRestore(dst, prepared)
        }

        AppContainer(dst).use { c ->
            val users = c.users.observeUsers().first().map { it.username }
            assertEquals(listOf("admin"), users)
            assertTrue(c.users.authenticate("admin", "Rahasia123!") is AppResult.Success)
            assertEquals(2, c.photos.stats().first)
            // Data lama disimpan di folder "sebelum-restore".
            assertTrue(File(dst.preRestoreDir, "databases/${AppDatabase.NAME}").exists())
        }
    }
}
