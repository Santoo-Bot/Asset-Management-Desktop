package id.perusahaan.asetga.ui.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.perusahaan.asetga.di.AppContainer
import id.perusahaan.asetga.domain.model.MasterType

/** Halaman-halaman aplikasi desktop. */
sealed interface Screen {
    data object Dashboard : Screen
    data object Assets : Screen
    data class AssetDetail(val id: String) : Screen
    data class AssetForm(val id: String?) : Screen
    data class Master(val type: MasterType = MasterType.CATEGORY) : Screen
    data object Users : Screen
    data object AuditLog : Screen
    data object Backup : Screen
    data object Settings : Screen
}

/** Riwayat navigasi sederhana (tumpukan halaman). */
@Stable
class Navigator(start: Screen) {
    private val stack = mutableStateListOf(start)

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun push(screen: Screen) {
        if (stack.last() != screen) stack.add(screen)
    }

    /** Pindah ke menu utama (sidebar): riwayat dikosongkan. */
    fun root(screen: Screen) {
        stack.clear()
        stack.add(screen)
    }

    fun replace(screen: Screen) {
        stack[stack.lastIndex] = screen
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
}

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer belum disediakan") }
val LocalNavigator = staticCompositionLocalOf<Navigator> { error("Navigator belum disediakan") }
val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("Snackbar belum disediakan") }

/**
 * ViewModel yang hidup selama layar tampil: dibuat sekali per [keys] dan dibersihkan (onCleared)
 * saat layar ditutup, sama seperti perilaku ViewModel per tujuan navigasi di Android.
 */
@Composable
inline fun <reified VM : ViewModel> screenViewModel(vararg keys: Any?, crossinline create: () -> VM): VM {
    val store = remember(*keys) { ViewModelStore() }
    DisposableEffect(store) { onDispose { store.clear() } }
    return remember(store) {
        ViewModelProvider.create(store, viewModelFactory { initializer { create() } })[VM::class]
    }
}
