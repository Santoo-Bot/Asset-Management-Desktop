package id.perusahaan.asetga.ui.feature.asset

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.domain.model.AssetDetail
import id.perusahaan.asetga.ui.components.AsyncPhoto
import id.perusahaan.asetga.ui.feature.insurance.AssetInsuranceSection
import id.perusahaan.asetga.ui.feature.insurance.AssetInsuranceViewModel
import id.perusahaan.asetga.ui.components.ChangeList
import id.perusahaan.asetga.ui.components.DateField
import id.perusahaan.asetga.ui.components.EmptyState
import id.perusahaan.asetga.ui.components.FormTextField
import id.perusahaan.asetga.ui.components.LabeledValue
import id.perusahaan.asetga.ui.components.MoneyField
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.LocalNavigator
import id.perusahaan.asetga.ui.navigation.Screen
import id.perusahaan.asetga.ui.navigation.screenViewModel
import id.perusahaan.asetga.ui.rememberShowMessage
import id.perusahaan.asetga.util.Fmt
import java.io.File
import java.time.LocalDate

@Composable
fun AssetDetailScreen(assetId: String) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val vm = screenViewModel(c, assetId) { AssetDetailViewModel(assetId, c.assets, c.audit, c.session, c.photos) }
    val state by vm.state.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val mutationsFlow = remember(assetId) { c.operations.observeMutations(assetId) }
    val servicesFlow = remember(assetId) { c.operations.observeServices(assetId) }
    val mutations by mutationsFlow.collectAsStateWithLifecycle(emptyList())
    val services by servicesFlow.collectAsStateWithLifecycle(emptyList())
    val busy by vm.busy.collectAsStateWithLifecycle()
    val show = rememberShowMessage()
    var dialog by remember { mutableStateOf<String?>(null) }
    var zoom by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                is DetailEvent.Message -> show(e.text)
                DetailEvent.Deleted -> {
                    show("Aset dihapus permanen")
                    nav.back()
                }
            }
        }
    }

    when (val s = state) {
        AssetDetailState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        AssetDetailState.NotFound -> EmptyState(Icons.Outlined.Inventory2, "Aset tidak ditemukan", "Mungkin sudah dihapus.")
        is AssetDetailState.Loaded -> {
            val d = s.detail
            val a = d.asset
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                    Column(Modifier.weight(1f)) {
                        Text(a.name, style = MaterialTheme.typography.headlineSmall)
                        Text("${a.code} · QR: ${a.qrContent}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = {
                        c.labelSelection.assetIds = listOf(a.id)
                        nav.push(Screen.Labels)
                    }) { Text("Label QR") }
                    Spacer(Modifier.width(8.dp))
                    if (vm.canEdit && !a.status.isWriteOff) {
                        OutlinedButton(onClick = { nav.push(Screen.Mutation(a.id)) }) { Text("Mutasi") }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { nav.push(Screen.ServiceForm(a.id)) }) { Text("Catat servis") }
                        Spacer(Modifier.width(8.dp))
                    }
                    if (vm.canEdit) {
                        if (!a.status.isWriteOff) {
                            OutlinedButton(onClick = { dialog = "dispose" }, enabled = !busy) { Text("Write Off") }
                            Spacer(Modifier.width(8.dp))
                        }
                        Button(onClick = { nav.push(Screen.AssetForm(a.id)) }) {
                            Icon(Icons.Outlined.Edit, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Ubah")
                        }
                    }
                    if (vm.canDelete) {
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { dialog = "delete" }, enabled = !busy) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
                    }
                }
                Row(Modifier.padding(start = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConditionChip(a.condition)
                    AssetStatusChip(a.status)
                    WarrantyChip(d.warrantyStatus)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.width(340.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        val photo = vm.photoFile(a.photoPath)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
                            if (photo != null) {
                                AsyncPhoto(
                                    photo, "Foto ${a.name}",
                                    Modifier.fillMaxWidth().aspectRatio(1f).clickable { zoom = photo },
                                    maxSide = 720,
                                )
                            } else {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                                    Text("Belum ada foto", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        DepreciationCard(d)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        InfoCard("Identitas") {
                            LabeledValue("Kategori", d.categoryName)
                            LabeledValue("Merek / model", a.brandModel ?: "-")
                            LabeledValue("Nomor seri", a.serialNumber ?: "-")
                            LabeledValue("Kelengkapan", a.accessoryList.joinToString(", ").ifEmpty { "-" })
                            LabeledValue("Vendor", d.vendorName ?: "-")
                            LabeledValue("Catatan", a.notes ?: "-")
                        }
                        InfoCard("Penempatan") {
                            LabeledValue("Lokasi", d.locationName)
                            LabeledValue("Pengguna / detail lokasi", a.userLocationDetail ?: "-")
                            LabeledValue("Divisi", d.divisionName ?: "-")
                            LabeledValue("Departemen", d.departmentName ?: "-")
                            LabeledValue("PIC", a.picName ?: "-")
                        }
                        InfoCard("Pengadaan") {
                            LabeledValue("Tanggal perolehan", Fmt.date(a.acquisitionDate))
                            LabeledValue("Harga perolehan", Fmt.rupiah(a.acquisitionCost))
                            LabeledValue("Garansi sampai", Fmt.date(a.warrantyUntil))
                            LabeledValue("Pemohon", a.requester ?: "-")
                            LabeledValue("No. PR / PO / GR", listOf(a.prNumber, a.poNumber, a.grNumber).joinToString(" / ") { it ?: "-" })
                            LabeledValue("No. memo", listOfNotNull(a.memoNumber, a.memoDate?.let(Fmt::date)).joinToString(" · ").ifEmpty { "-" })
                            LabeledValue("Dokumen BAST", a.handoverDoc ?: "-")
                            LabeledValue("Tindak lanjut", a.followUp ?: "-")
                            if (a.disposalDate != null) {
                                LabeledValue("Tanggal write off", Fmt.date(a.disposalDate))
                                LabeledValue("Nilai write off", a.disposalValue?.let(Fmt::rupiah) ?: "-")
                            }
                        }
                    }
                }

                InfoCard("Riwayat mutasi (${mutations.size})") {
                    if (mutations.isEmpty()) Text("Belum ada mutasi", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    mutations.forEachIndexed { i, m ->
                        if (i > 0) HorizontalDivider()
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text("${Fmt.date(m.date)} · ${m.reason}", fontWeight = FontWeight.Medium)
                            Text(
                                listOfNotNull(
                                    "Lokasi: ${m.fromLocation ?: "-"} → ${m.toLocation ?: "-"}",
                                    if (m.fromDepartment != null || m.toDepartment != null) "Departemen: ${m.fromDepartment ?: "-"} → ${m.toDepartment ?: "-"}" else null,
                                    if (m.fromPic != null || m.toPic != null) "PIC: ${m.fromPic ?: "-"} → ${m.toPic ?: "-"}" else null,
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                InfoCard("Riwayat servis (${services.size})") {
                    if (services.isEmpty()) Text("Belum ada servis", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    services.forEachIndexed { i, sv ->
                        if (i > 0) HorizontalDivider()
                        Row(
                            Modifier.clickable(enabled = vm.canEdit) { nav.push(Screen.ServiceForm(a.id, sv.id)) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${Fmt.date(sv.serviceDate)} · ${sv.type.label}${sv.vendorName?.let { " · $it" } ?: ""}", fontWeight = FontWeight.Medium)
                                Text(sv.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                sv.nextServiceDate?.let { Text("Servis berikutnya: ${Fmt.date(it)}", style = MaterialTheme.typography.bodySmall) }
                            }
                            Text(Fmt.rupiah(sv.cost))
                            vm.photoFile(sv.photoPath)?.let { f ->
                                Spacer(Modifier.width(12.dp))
                                AsyncPhoto(f, "Foto servis", Modifier.size(56.dp).clickable { zoom = f }, maxSide = 160)
                            }
                        }
                    }
                }
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    AssetInsuranceSection(
                        onOpenPolicy = { nav.push(Screen.PolicyDetail(it)) },
                        vm = screenViewModel(c, assetId, "insurance") { AssetInsuranceViewModel(assetId, c.insurance) },
                    )
                }
                InfoCard("Riwayat perubahan") {
                    if (history.isEmpty()) Text("Belum ada riwayat", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    history.forEachIndexed { i, h ->
                        if (i > 0) HorizontalDivider()
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text("${Fmt.dateTime(h.timestamp)} · ${h.userName} · ${h.action.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(h.summary)
                            if (h.changes.isNotEmpty()) ChangeList(h.changes)
                        }
                    }
                }
            }

            when (dialog) {
                "dispose" -> DisposeDialog(onDismiss = { dialog = null }) { date, value, note ->
                    dialog = null
                    vm.dispose(date, value, note)
                }
                "delete" -> DeleteDialog(a.name, onDismiss = { dialog = null }) { reason ->
                    dialog = null
                    vm.delete(reason)
                }
            }
        }
    }

    zoom?.let { f ->
        Dialog(onDismissRequest = { zoom = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.size(900.dp).clickable { zoom = null }, contentAlignment = Alignment.Center) {
                AsyncPhoto(f, "Foto", Modifier.fillMaxSize(), maxSide = 1280, contentScale = ContentScale.Fit)
            }
        }
    }
}

@Composable
private fun DepreciationCard(d: AssetDetail) {
    val dep = d.depreciation
    InfoCard("Penyusutan (garis lurus)") {
        LabeledValue("Umur aset", Fmt.age(d.age.years, d.age.months))
        LabeledValue("Umur ekonomis", "${d.usefulLifeYears} tahun")
        LabeledValue("Nilai residu", "${Fmt.percent(d.residualPercent)} · ${Fmt.rupiah(dep.residualValue)}")
        LabeledValue("Penyusutan / tahun", Fmt.rupiah(dep.annualDepreciation))
        LabeledValue("Akumulasi", Fmt.rupiah(dep.accumulated))
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("Nilai buku", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(Fmt.rupiah(dep.bookValue), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun InfoCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun DisposeDialog(onDismiss: () -> Unit, onConfirm: (LocalDate, Long?, String) -> Unit) {
    var date by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    var value by remember { mutableStateOf<Long?>(null) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Write Off aset") },
        text = {
            Column(Modifier.width(400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Aset tetap tercatat, tetapi penyusutan berhenti dan aset tidak ikut daftar aktif.")
                DateField(date, { date = it }, "Tanggal write off", required = true)
                MoneyField(value, { value = it }, "Nilai jual / sisa (opsional)")
                FormTextField(note, { note = it }, "Catatan")
            }
        },
        confirmButton = { Button(onClick = { date?.let { onConfirm(it, value, note) } }, enabled = date != null) { Text("Write Off") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun DeleteDialog(name: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus \"$name\" permanen?") },
        text = {
            Column(Modifier.width(400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Aset beserta foto, riwayat mutasi, servis, opname, dan keanggotaan polis akan dihapus. Tidak bisa dibatalkan.")
                FormTextField(reason, { reason = it }, "Alasan (wajib)")
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason) },
                enabled = reason.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Hapus") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
