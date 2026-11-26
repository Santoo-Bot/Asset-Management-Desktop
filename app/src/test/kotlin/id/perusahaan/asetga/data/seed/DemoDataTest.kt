package id.perusahaan.asetga.data.seed

import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.di.AppContainer
import id.perusahaan.asetga.domain.model.AppResult
import id.perusahaan.asetga.domain.model.Role
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Bukan test biasa: membuat folder data demo (5.000 aset contoh, akun admin/Admin123!) untuk mencoba aplikasi.
 * Jalankan: ASETGA_DEMO_DIR=/path ./gradlew :app:test --tests '*DemoDataTest*'
 */
class DemoDataTest {
    @Test
    fun createDemoData() = runBlocking {
        val dir = System.getenv("ASETGA_DEMO_DIR")
        assumeTrue("ASETGA_DEMO_DIR tidak diisi", !dir.isNullOrBlank())
        AppContainer(AppPaths(File(dir!!))).use { c ->
            if (c.db.userDao().count() == 0) {
                val r = c.users.createUser("admin", "Admin Demo", Role.ADMIN, "Admin123!")
                check(r is AppResult.Success) { r.toString() }
            }
            DebugSampleDataSeeder(c.db).seedIfNeeded()
        }
    }
}
