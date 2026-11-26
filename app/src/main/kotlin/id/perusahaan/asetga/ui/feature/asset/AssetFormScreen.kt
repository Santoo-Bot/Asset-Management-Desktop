package id.perusahaan.asetga.ui.feature.asset

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.data.file.PhotoStorage
import id.perusahaan.asetga.domain.model.AssetCondition
import id.perusahaan.asetga.domain.validation.AssetValidator
import id.perusahaan.asetga.ui.components.AsyncPhoto
import id.perusahaan.asetga.ui.components.DateField
import id.perusahaan.asetga.ui.components.FileDialogs
import id.perusahaan.asetga.ui.components.FormTextField
import id.perusahaan.asetga.ui.components.MoneyField
import id.perusahaan.asetga.ui.components.SelectField
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.LocalNavigator
import id.perusahaan.asetga.ui.navigation.Screen
import id.perusahaan.asetga.ui.navigation.screenViewModel
import id.perusahaan.asetga.ui.rememberShowMessage

@Composable
fun AssetFormScreen(editId: String?) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val vm = screenViewModel(c, editId) { AssetFormViewModel(editId, c.assets, c.masterData, c.photos) }
    val state by vm.state.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()
    val vendors by vm.vendors.collectAsStateWithLifecycle()
    val statuses by vm.statuses.collectAsStateWithLifecycle()
    val show = rememberShowMessage()

    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                is AssetFormEvent.Message -> show(e.text)
                is AssetFormEvent.Saved -> {
                    show("Aset disimpan")
                    if (editId == null) nav.replace(Screen.AssetDetail(e.assetId)) else nav.back()
                }
            }
        }
    }

    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val i = state.input
    val err = state.errors

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
            Text(if (state.isNew) "Tambah aset" else "Ubah aset", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = nav::back) { Text("Batal") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = vm::save, enabled = !state.saving && !state.photoBusy) {
                if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Simpan")
            }
        }
        Row(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FormCard("Identitas aset") {
                    FormTextField(
                        i.code, { v -> vm.update { it.copy(code = v.uppercase()) } }, "Kode aset", required = true,
                        error = err[AssetValidator.FIELD_CODE],
                        supporting = if (state.isNew && state.suggestedCode.isNotEmpty()) "Usulan otomatis: ${state.suggestedCode}" else null,
                    )
                    FormTextField(i.name, { v -> vm.update { it.copy(name = v) } }, "Nama aset", required = true, error = err[AssetValidator.FIELD_NAME])
                    SelectField(
                        "Kategori", options.categories, options.categories.firstOrNull { it.id == i.categoryId }, { "${it.name} (${it.codePrefix})" },
                        { cat -> vm.update { it.copy(categoryId = cat?.id) } }, required = true, error = err[AssetValidator.FIELD_CATEGORY],
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FormTextField(i.brandModel, { v -> vm.update { it.copy(brandModel = v) } }, "Merek / model", Modifier.weight(1f))
                        FormTextField(i.serialNumber, { v -> vm.update { it.copy(serialNumber = v) } }, "Nomor seri", Modifier.weight(1f))
                    }
                    FormTextField(i.accessories, { v -> vm.update { it.copy(accessories = v) } }, "Kelengkapan", supporting = "Pisahkan dengan koma, mis. Charger, Casing")
                    FormTextField(
                        i.qrCode, { v -> vm.update { it.copy(qrCode = v) } }, "Kode QR", required = true, error = err[AssetValidator.FIELD_QR],
                        supporting = "Isi label QR; default sama dengan kode aset",
                    )
                }
                FormCard("Penempatan") {
                    SelectField(
                        "Lokasi", options.locations, options.locations.firstOrNull { it.id == i.locationId }, { it.name },
                        { l -> vm.update { it.copy(locationId = l?.id) } }, required = true, error = err[AssetValidator.FIELD_LOCATION],
                    )
                    FormTextField(i.userLocationDetail, { v -> vm.update { it.copy(userLocationDetail = v) } }, "Pengguna / detail lokasi")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SelectField(
                            "Divisi", options.divisions, options.divisions.firstOrNull { it.id == i.divisionId }, { it.name },
                            vm::selectDivision, Modifier.weight(1f), noneLabel = "Tanpa divisi",
                        )
                        SelectField(
                            "Departemen", options.departments, options.departments.firstOrNull { it.id == i.departmentId }, { it.name },
                            vm::selectDepartment, Modifier.weight(1f), noneLabel = "Tanpa departemen",
                        )
                    }
                    FormTextField(i.picName, { v -> vm.update { it.copy(picName = v) } }, "PIC (penanggung jawab)")
                }
                FormCard("Kondisi & status") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SelectField(
                            "Kondisi", AssetCondition.entries, i.condition, { it.label },
                            { cond -> cond?.let { v -> vm.update { it.copy(condition = v) } } }, Modifier.weight(1f), required = true,
                        )
                        SelectField(
                            "Status", statuses, statuses.firstOrNull { it.id == i.status.id }, { it.name },
                            { st -> st?.let { v -> vm.update { it.copy(status = v.status) } } }, Modifier.weight(1f), required = true,
                            error = err[AssetValidator.FIELD_STATUS],
                        )
                    }
                    if (i.status.isWriteOff) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DateField(i.disposalDate, { d -> vm.update { it.copy(disposalDate = d) } }, "Tanggal write off", Modifier.weight(1f), error = err[AssetValidator.FIELD_DISPOSAL_DATE])
                            MoneyField(i.disposalValue, { v -> vm.update { it.copy(disposalValue = v) } }, "Nilai write off", Modifier.weight(1f))
                        }
                    }
                    FormTextField(i.notes, { v -> vm.update { it.copy(notes = v) } }, "Catatan", singleLine = false, minLines = 2)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FormCard("Foto") {
                    val photo = vm.photoFile()
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
                            if (state.photoBusy) CircularProgressIndicator()
                            else if (photo != null) AsyncPhoto(photo, "Foto aset", Modifier.fillMaxSize().aspectRatio(1f), maxSide = 512)
                            else AsyncPhoto(null, null, Modifier.fillMaxSize())
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    FileDialogs.openFile("Pilih foto aset", PhotoStorage.SUPPORTED_EXTENSIONS).firstOrNull()?.let(vm::onPhotoPicked)
                                },
                                enabled = !state.photoBusy,
                            ) { Text(if (photo == null) "Pilih foto…" else "Ganti foto…") }
                            if (photo != null) TextButton(onClick = vm::removePhoto) { Text("Hapus foto") }
                            Text(
                                "Foto otomatis diperkecil (maks. ${PhotoStorage.MAX_SIDE} px) seperti di HP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                FormCard("Pengadaan") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DateField(
                            i.acquisitionDate, { d -> vm.update { it.copy(acquisitionDate = d) } }, "Tanggal perolehan", Modifier.weight(1f),
                            required = true, error = err[AssetValidator.FIELD_ACQ_DATE],
                        )
                        MoneyField(
                            i.acquisitionCost, { v -> vm.update { it.copy(acquisitionCost = v) } }, "Harga perolehan", Modifier.weight(1f),
                            required = true, error = err[AssetValidator.FIELD_COST],
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DateField(i.warrantyUntil, { d -> vm.update { it.copy(warrantyUntil = d) } }, "Garansi sampai", Modifier.weight(1f), error = err[AssetValidator.FIELD_WARRANTY])
                        SelectField(
                            "Vendor", vendors, vendors.firstOrNull { it.id == i.vendorId }, { it.name },
                            { v -> vm.update { it.copy(vendorId = v?.id) } }, Modifier.weight(1f), noneLabel = "Tanpa vendor",
                            error = err[AssetValidator.FIELD_VENDOR],
                        )
                    }
                    FormTextField(i.requester, { v -> vm.update { it.copy(requester = v) } }, "Pemohon")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FormTextField(i.prNumber, { v -> vm.update { it.copy(prNumber = v) } }, "No. PR", Modifier.weight(1f))
                        FormTextField(i.poNumber, { v -> vm.update { it.copy(poNumber = v) } }, "No. PO", Modifier.weight(1f))
                        FormTextField(i.grNumber, { v -> vm.update { it.copy(grNumber = v) } }, "No. GR", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FormTextField(i.memoNumber, { v -> vm.update { it.copy(memoNumber = v) } }, "No. memo", Modifier.weight(1f))
                        DateField(i.memoDate, { d -> vm.update { it.copy(memoDate = d) } }, "Tanggal memo", Modifier.weight(1f))
                    }
                    FormTextField(i.handoverDoc, { v -> vm.update { it.copy(handoverDoc = v) } }, "Dokumen BAST")
                    FormTextField(i.followUp, { v -> vm.update { it.copy(followUp = v) } }, "Tindak lanjut")
                }
            }
        }
    }
}

@Composable
private fun FormCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
