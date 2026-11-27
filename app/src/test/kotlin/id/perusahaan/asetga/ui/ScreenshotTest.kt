package id.perusahaan.asetga.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.Density
import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.di.AppContainer
import id.perusahaan.asetga.domain.model.AppResult
import id.perusahaan.asetga.domain.model.ThemeMode
import id.perusahaan.asetga.ui.feature.auth.LoginScreen
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.LocalSnackbar
import id.perusahaan.asetga.ui.navigation.Screen
import id.perusahaan.asetga.ui.theme.AsetGaTheme
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Bukan test biasa: merender layar-layar utama ke PNG untuk pemeriksaan visual.
 * Jalankan: ASETGA_DEMO_DIR=<folder data demo> ASETGA_SCREENSHOT_DIR=<output> ./gradlew :app:test --tests '*ScreenshotTest*'
 */
class ScreenshotTest {
    @Test
    fun renderScreens() {
        val demo = System.getenv("ASETGA_DEMO_DIR")
        val out = System.getenv("ASETGA_SCREENSHOT_DIR")
        assumeTrue(!demo.isNullOrBlank() && !out.isNullOrBlank())
        File(out!!).mkdirs()
        val c = AppContainer(AppPaths(File(demo!!)))
        val user = runBlocking { (c.users.authenticate("admin", "Admin123!") as AppResult.Success).value }
        c.session.login(user)
        // Aset pertama yang punya foto (foto demo dipasang pada aset dengan kode terkecil).
        val firstAsset = runBlocking { c.assets.get(c.assets.filteredIds(id.perusahaan.asetga.domain.model.AssetFilter()).first()) }!!

        val screens = listOf(
            "01-dashboard" to Screen.Dashboard,
            "02-aset" to Screen.Assets,
            "03-detail" to Screen.AssetDetail(firstAsset.id),
            "04-form" to Screen.AssetForm(firstAsset.id),
            "05-master" to Screen.Master(),
            "06-backup" to Screen.Backup,
            "07-pengaturan" to Screen.Settings,
            "10-servis" to Screen.Services,
            "11-stok" to Screen.Stock,
            "12-opname" to Screen.Opname,
            "13-asuransi" to Screen.Insurance,
            "14-import-export" to Screen.ImportExport,
            "15-mutasi" to Screen.Mutation(firstAsset.id),
            "16-form-servis" to Screen.ServiceForm(firstAsset.id),
            "17-label" to Screen.Labels,
            "18-sinkron" to Screen.Sync,
        )
        c.sync.start()
        c.labelSelection.assetIds = runBlocking { c.assets.filteredIds(id.perusahaan.asetga.domain.model.AssetFilter()).take(3) }
        val only = System.getenv("ASETGA_SCREENSHOT_ONLY")
        screens.filter { only == null || it.first.startsWith(only) }.forEach { (name, screen) -> render(c, File(out, "$name.png"), ThemeMode.LIGHT) { MainShell(user, screen) } }
        render(c, File(out, "08-aset-gelap.png"), ThemeMode.DARK) { MainShell(user, Screen.Assets) }
        render(c, File(out, "09-login.png"), ThemeMode.LIGHT) { LoginScreen() }
        c.close()
    }

    private object ResumedOwner : androidx.lifecycle.LifecycleOwner {
        override val lifecycle = androidx.lifecycle.LifecycleRegistry.createUnsafe(this).apply {
            currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        }
    }

    private fun render(c: AppContainer, file: File, theme: ThemeMode, content: @androidx.compose.runtime.Composable () -> Unit) {
        val scene = ImageComposeScene(1360, 860, Density(1f)) {
            CompositionLocalProvider(
                androidx.lifecycle.compose.LocalLifecycleOwner provides ResumedOwner,
                LocalContainer provides c,
                LocalSnackbar provides remember { SnackbarHostState() },
                LocalAppActions provides remember { AppActions(applyRestore = {}) },
            ) {
                AsetGaTheme(theme) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
                }
            }
        }
        try {
            var t = 0L
            // Beri waktu Room, paging, dan pemuat foto untuk menyelesaikan pekerjaan latar belakang.
            repeat(30) {
                scene.render(t)
                t += 100_000_000L
                Thread.sleep(100)
            }
            val img = scene.render(t)
            file.writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally {
            scene.close()
        }
    }
}
