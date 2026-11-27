package id.perusahaan.asetga.ui.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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

    // Operasi aset
    data class Mutation(val assetId: String) : Screen
    data class ServiceForm(val assetId: String, val serviceId: String? = null) : Screen
    data object Services : Screen

    // Stok
    data object Stock : Screen
    data class ItemDetail(val id: String) : Screen
    data class ItemForm(val id: String? = null, val barcode: String? = null) : Screen

    // Stock opname
    data object Opname : Screen
    data class OpnameSession(val id: String) : Screen
    data class OpnameAssetPicker(val sessionId: String) : Screen

    // Asuransi
    data object Insurance : Screen
    data class PolicyForm(val id: String? = null) : Screen
    data class PolicyDetail(val id: String) : Screen
    data class InsuranceAssetPicker(val policyId: String) : Screen

    // File
    data object Labels : Screen
    data object ImportExport : Screen
    data object Sync : Screen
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

    /** Pesan untuk layar sebelumnya (mis. hasil pemilih aset), ditampilkan setelah kembali. */
    var pendingMessage: String? by androidx.compose.runtime.mutableStateOf(null)

    /** Kembali sambil menitipkan pesan untuk layar sebelumnya. */
    fun backWithMessage(message: String) {
        pendingMessage = message
        back()
    }
}

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer belum disediakan") }
val LocalNavigator = staticCompositionLocalOf<Navigator> { error("Navigator belum disediakan") }
/** False di layar menu utama: tombol kembali di AppTopBar layar hasil port Android disembunyikan. */
val LocalCanGoBack = staticCompositionLocalOf { true }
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
