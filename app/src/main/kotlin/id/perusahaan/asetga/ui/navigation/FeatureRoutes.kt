package id.perusahaan.asetga.ui.navigation

import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.perusahaan.asetga.ui.compat.ScannerInput
import id.perusahaan.asetga.ui.feature.data.ImportExportScreen
import id.perusahaan.asetga.ui.feature.data.ImportExportViewModel
import id.perusahaan.asetga.ui.feature.insurance.InsuranceAssetPickerScreen
import id.perusahaan.asetga.ui.feature.insurance.InsuranceAssetPickerViewModel
import id.perusahaan.asetga.ui.feature.insurance.InsuranceListScreen
import id.perusahaan.asetga.ui.feature.insurance.InsuranceListViewModel
import id.perusahaan.asetga.ui.feature.insurance.PolicyDetailScreen
import id.perusahaan.asetga.ui.feature.insurance.PolicyDetailViewModel
import id.perusahaan.asetga.ui.feature.insurance.PolicyFormScreen
import id.perusahaan.asetga.ui.feature.insurance.PolicyFormViewModel
import id.perusahaan.asetga.ui.feature.label.LabelScreen
import id.perusahaan.asetga.ui.feature.label.LabelViewModel
import id.perusahaan.asetga.ui.feature.operation.MutationFormScreen
import id.perusahaan.asetga.ui.feature.operation.MutationFormViewModel
import id.perusahaan.asetga.ui.feature.operation.ServiceFormScreen
import id.perusahaan.asetga.ui.feature.operation.ServiceFormViewModel
import id.perusahaan.asetga.ui.feature.operation.ServiceListScreen
import id.perusahaan.asetga.ui.feature.operation.ServiceListViewModel
import id.perusahaan.asetga.ui.feature.opname.OpnameAssetPickerScreen
import id.perusahaan.asetga.ui.feature.opname.OpnameAssetPickerViewModel
import id.perusahaan.asetga.ui.feature.opname.OpnameListScreen
import id.perusahaan.asetga.ui.feature.opname.OpnameListViewModel
import id.perusahaan.asetga.ui.feature.opname.OpnameSessionScreen
import id.perusahaan.asetga.ui.feature.opname.OpnameSessionViewModel
import id.perusahaan.asetga.ui.feature.stock.ItemDetailScreen
import id.perusahaan.asetga.ui.feature.stock.ItemDetailViewModel
import id.perusahaan.asetga.ui.feature.stock.ItemFormScreen
import id.perusahaan.asetga.ui.feature.stock.ItemFormViewModel
import id.perusahaan.asetga.ui.feature.stock.StockListScreen
import id.perusahaan.asetga.ui.feature.stock.StockListViewModel
import id.perusahaan.asetga.ui.feature.sync.SyncScreen

/**
 * Layar-layar yang kodenya sama dengan aplikasi Android (stok, opname, asuransi, servis, label, import/export).
 * Mengembalikan false bila [screen] bukan salah satunya.
 */
@Composable
fun FeatureScreen(screen: Screen): Boolean {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    when (screen) {
        is Screen.Mutation -> MutationFormScreen(
            onBack = nav::back,
            onSaved = { nav.backWithMessage("Mutasi dicatat") },
            vm = screenViewModel(c, screen) { MutationFormViewModel(screen.assetId, c.assets, c.masterData, c.operations) },
        )
        is Screen.ServiceForm -> ServiceFormScreen(
            onBack = nav::back,
            onSaved = { nav.backWithMessage("Servis disimpan") },
            vm = screenViewModel(c, screen) { ServiceFormViewModel(screen.assetId, screen.serviceId, c.assets, c.masterData, c.operations, c.photos) },
        )
        Screen.Services -> ServiceListScreen(
            onBack = nav::back,
            onOpenAsset = { nav.push(Screen.AssetDetail(it)) },
            vm = screenViewModel(c) { ServiceListViewModel(c.operations) },
        )

        Screen.Stock -> WithScanner("Scan barcode barang") { scanned, consume, openScan ->
            StockListScreen(
                scannedCode = scanned,
                onScanConsumed = consume,
                onScan = openScan,
                onOpenItem = { nav.push(Screen.ItemDetail(it)) },
                onAddItem = { barcode -> nav.push(Screen.ItemForm(barcode = barcode)) },
                vm = screenViewModel(c) { StockListViewModel(c.stock, c.session) },
            )
        }
        is Screen.ItemDetail -> ItemDetailScreen(
            onBack = nav::back,
            onEdit = { nav.push(Screen.ItemForm(id = it)) },
            vm = screenViewModel(c, screen) { ItemDetailViewModel(screen.id, c.stock, c.session) },
        )
        is Screen.ItemForm -> ItemFormScreen(
            onBack = nav::back,
            onSaved = { id, isNew -> if (isNew) nav.replace(Screen.ItemDetail(id)) else nav.back() },
            vm = screenViewModel(c, screen) { ItemFormViewModel(screen.id, screen.barcode, c.stock, c.masterData) },
        )

        Screen.Opname -> OpnameListScreen(
            onBack = nav::back,
            onOpenSession = { nav.push(Screen.OpnameSession(it)) },
            vm = screenViewModel(c) { OpnameListViewModel(c.opname, c.session) },
        )
        is Screen.OpnameSession -> OpnameSessionScreen(
            onBack = nav::back,
            onOpenAsset = { nav.push(Screen.AssetDetail(it)) },
            onPickAssets = { nav.push(Screen.OpnameAssetPicker(it)) },
            message = nav.pendingMessage,
            onMessageConsumed = { nav.pendingMessage = null },
            vm = screenViewModel(c, screen) { OpnameSessionViewModel(screen.id, c.opname, c.opnameFiles, c.session) },
        )
        is Screen.OpnameAssetPicker -> OpnameAssetPickerScreen(
            onDone = nav::backWithMessage,
            onBack = nav::back,
            vm = screenViewModel(c, screen) { OpnameAssetPickerViewModel(screen.sessionId, c.assets, c.opname, c.masterData) },
        )

        Screen.Insurance -> InsuranceListScreen(
            onBack = nav::back,
            onOpenPolicy = { nav.push(Screen.PolicyDetail(it)) },
            onAddPolicy = { nav.push(Screen.PolicyForm()) },
            onOpenMaster = { nav.push(Screen.Master(id.perusahaan.asetga.domain.model.MasterType.INSURER)) },
            vm = screenViewModel(c) { InsuranceListViewModel(c.insurance, c.masterData, c.session) },
        )
        is Screen.PolicyForm -> PolicyFormScreen(
            onBack = nav::back,
            onSaved = { id, isNew -> if (isNew) nav.replace(Screen.PolicyDetail(id)) else nav.back() },
            vm = screenViewModel(c, screen) { PolicyFormViewModel(screen.id, c.insurance, c.masterData) },
        )
        is Screen.PolicyDetail -> WithScanner("Scan aset untuk polis") { scanned, consume, openScan ->
            PolicyDetailScreen(
                onBack = nav::back,
                onEdit = { nav.push(Screen.PolicyForm(it)) },
                onPickAssets = { nav.push(Screen.InsuranceAssetPicker(it)) },
                onScan = openScan,
                onOpenAsset = { nav.push(Screen.AssetDetail(it)) },
                scannedCode = scanned,
                onScanConsumed = consume,
                message = nav.pendingMessage,
                onMessageConsumed = { nav.pendingMessage = null },
                vm = screenViewModel(c, screen) { PolicyDetailViewModel(screen.id, c.insurance, c.insuranceFiles, c.session) },
            )
        }
        is Screen.InsuranceAssetPicker -> InsuranceAssetPickerScreen(
            onDone = nav::backWithMessage,
            onBack = nav::back,
            vm = screenViewModel(c, screen) { InsuranceAssetPickerViewModel(screen.policyId, c.assets, c.insurance, c.masterData) },
        )

        Screen.Labels -> LabelScreen(
            onBack = nav::back,
            vm = screenViewModel(c, c.labelSelection.assetIds) { LabelViewModel(c.paths, c.labelSelection, c.assets, c.settings) },
        )
        Screen.ImportExport -> ImportExportScreen(
            onBack = nav::back,
            vm = screenViewModel(c) { ImportExportViewModel(c.exportImport, c.session) },
        )
        Screen.Sync -> SyncScreen()
        else -> return false
    }
    return true
}

/**
 * Pengganti layar scan kamera Android: dialog dengan kolom untuk scanner USB / ketik manual.
 * [content] menerima (kode hasil scan, tandai sudah dipakai, buka dialog scan).
 */
@Composable
private fun WithScanner(title: String, content: @Composable (String?, () -> Unit, () -> Unit) -> Unit) {
    var scanned by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf(false) }
    content(scanned, { scanned = null }, { open = true })
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                ScannerInput(
                    onCode = { code ->
                        open = false
                        scanned = code
                    },
                    modifier = Modifier.width(420.dp),
                )
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { open = false }) { Text("Tutup") } },
        )
    }
}
