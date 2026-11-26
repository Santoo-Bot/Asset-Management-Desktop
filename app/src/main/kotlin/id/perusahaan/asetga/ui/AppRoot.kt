package id.perusahaan.asetga.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.MainViewModel
import id.perusahaan.asetga.RootState
import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.data.file.BackupManager
import id.perusahaan.asetga.di.AppContainer
import id.perusahaan.asetga.ui.components.PhotoCache
import id.perusahaan.asetga.ui.feature.auth.LockScreen
import id.perusahaan.asetga.ui.feature.auth.LoginScreen
import id.perusahaan.asetga.ui.feature.auth.SetupScreen
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.LocalSnackbar
import id.perusahaan.asetga.ui.navigation.screenViewModel
import id.perusahaan.asetga.ui.theme.AsetGaTheme

/** Aksi tingkat aplikasi yang butuh membuat ulang seluruh container (mis. setelah restore). */
class AppActions(
    val applyRestore: (BackupManager.PreparedRestore) -> Unit,
)

val LocalAppActions = staticCompositionLocalOf<AppActions> { error("AppActions belum disediakan") }

@Composable
fun AppRoot(paths: AppPaths, minimized: Boolean = false) {
    // generation naik setiap kali container dibuat ulang → seluruh layar & ViewModel ikut dibuat ulang.
    var generation by remember { mutableIntStateOf(0) }
    var container by remember { mutableStateOf(AppContainer(paths)) }
    DisposableEffect(Unit) { onDispose { container.close() } }

    val actions = remember {
        AppActions(
            applyRestore = { prepared ->
                container.close()
                try {
                    BackupManager.applyRestore(paths, prepared)
                } finally {
                    PhotoCache.clear()
                    container = AppContainer(paths)
                    generation++
                }
            },
        )
    }

    key(generation) {
        val snackbar = remember { SnackbarHostState() }
        CompositionLocalProvider(
            LocalContainer provides container,
            LocalAppActions provides actions,
            LocalSnackbar provides snackbar,
        ) {
            val c = container
            val vm = screenViewModel(c) { MainViewModel(c.users, c.settings, c.session) }
            // Sama seperti di HP: aplikasi terkunci bila jendela diminimalkan lebih lama dari batas waktu.
            LaunchedEffect(minimized) { if (minimized) c.session.onAppBackgrounded() else c.session.onAppForegrounded() }
            val theme by vm.themeMode.collectAsStateWithLifecycle()
            val root by vm.rootState.collectAsStateWithLifecycle()
            AsetGaTheme(theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (val r = root) {
                        RootState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        RootState.NeedsSetup -> SetupScreen()
                        RootState.LoggedOut -> LoginScreen()
                        is RootState.Locked -> LockScreen(r.user)
                        is RootState.Active -> MainShell(r.user)
                    }
                }
            }
        }
    }
}
