package id.perusahaan.asetga.ui.feature.asset

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import id.perusahaan.asetga.domain.model.AssetCondition
import id.perusahaan.asetga.domain.model.AssetListItem
import id.perusahaan.asetga.domain.model.AssetSort
import id.perusahaan.asetga.ui.components.EmptyState
import id.perusahaan.asetga.ui.components.FormTextField
import id.perusahaan.asetga.ui.components.collectAsPagedItems
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.LocalNavigator
import id.perusahaan.asetga.ui.navigation.Screen
import id.perusahaan.asetga.ui.navigation.screenViewModel
import id.perusahaan.asetga.ui.rememberShowMessage
import id.perusahaan.asetga.util.Fmt

@Composable
fun AssetListScreen() {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val vm = screenViewModel(c) { AssetListViewModel(c.assets, c.masterData, c.session, c.photos) }
    val filter by vm.filter.collectAsStateWithLifecycle()
    val count by vm.count.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val locations by vm.locations.collectAsStateWithLifecycle()
    val statuses by vm.statuses.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val items = vm.assets.collectAsPagedItems()
    val show = rememberShowMessage()
    var askDelete by remember { mutableStateOf(false) }

    LaunchedEffect(vm) { vm.messages.collect(show) }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Aset", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(12.dp))
            count?.let { Text("${Fmt.number(it.toLong())} aset", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.weight(1f))
            if (vm.canEdit) {
                Button(onClick = { nav.push(Screen.AssetForm(null)) }) {
                    Icon(Icons.Filled.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah aset")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = filter.query,
                onValueChange = vm::setQuery,
                placeholder = { Text("Cari kode, nama, PIC…", maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (filter.query.isNotEmpty()) IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Filled.Clear, "Hapus") } },
                singleLine = true,
                modifier = Modifier.width(340.dp),
            )
            FilterMenu("Kategori", categories, categories.firstOrNull { it.id == filter.categoryId }, { it.name }) { vm.setCategory(it?.id) }
            FilterMenu("Lokasi", locations, locations.firstOrNull { it.id == filter.locationId }, { it.name }) { vm.setLocation(it?.id) }
            FilterMenu("Status", statuses, statuses.firstOrNull { it.id == filter.status?.id }, { it.name }) { vm.setStatus(it?.status) }
            FilterMenu("Kondisi", AssetCondition.entries, filter.condition, { it.label }) { vm.setCondition(it) }
            FilterMenu("Urutkan", AssetSort.entries, filter.sort, { it.label }, allowNone = false) { it?.let(vm::setSort) }
            if (filter.activeFilterCount > 0) TextButton(onClick = vm::resetFilters) { Text("Reset filter") }
        }
        if (selection.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${Fmt.number(selection.size.toLong())} dipilih", Modifier.weight(1f))
                    TextButton(onClick = vm::selectAll) { Text("Pilih semua hasil filter") }
                    TextButton(onClick = vm::clearSelection) { Text("Batal pilih") }
                    OutlinedButton(onClick = {
                        c.labelSelection.assetIds = selection.toList()
                        vm.clearSelection()
                        nav.push(Screen.Labels)
                    }) { Text("Cetak label QR") }
                    Spacer(Modifier.width(8.dp))
                    if (vm.canDelete) {
                        Button(
                            onClick = { askDelete = true },
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        ) { Text("Hapus permanen") }
                    }
                }
            }
        }
        if (busy || items.loadState.refresh is LoadState.Loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp)) else Spacer(Modifier.height(12.dp))

        Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxSize()) {
            Column {
                HeaderRow(showCheck = vm.canEdit)
                HorizontalDivider()
                if (items.itemCount == 0 && items.loadState.refresh !is LoadState.Loading) {
                    EmptyState(
                        Icons.Outlined.Inventory2,
                        if (filter.query.isBlank() && filter.activeFilterCount == 0) "Belum ada aset" else "Tidak ada aset yang cocok",
                        if (filter.query.isBlank() && filter.activeFilterCount == 0) "Tambah aset baru atau pulihkan data dari backup HP." else "Ubah kata kunci atau filter.",
                    )
                } else {
                    val listState = rememberLazyListState()
                    Box(Modifier.fillMaxSize()) {
                        LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = listState) {
                            items(count = items.itemCount, key = { i -> items.peek(i)?.id ?: "p$i" }) { i ->
                                val item = items[i]
                                if (item == null) {
                                    Box(Modifier.fillMaxWidth().height(ROW_HEIGHT))
                                } else {
                                    AssetRow(
                                        item = item,
                                        photo = vm.photoFile(item.photoPath),
                                        checked = item.id in selection,
                                        showCheck = vm.canEdit,
                                        onCheck = { vm.toggleSelection(item.id) },
                                        onClick = { nav.push(Screen.AssetDetail(item.id)) },
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                        VerticalScrollbar(rememberScrollbarAdapter(listState), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                    }
                }
            }
        }
    }

    if (askDelete) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Hapus ${selection.size} aset secara permanen?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Aset beserta foto, riwayat mutasi, servis, opname, dan keanggotaan polis akan dihapus. Tidak bisa dibatalkan.")
                    FormTextField(reason, { reason = it }, "Alasan (wajib, tercatat di audit log)")
                }
            },
            confirmButton = {
                Button(
                    onClick = { vm.deleteSelected(reason); askDelete = false },
                    enabled = reason.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Batal") } },
        )
    }
}

private val ROW_HEIGHT = 64.dp

private data class Col(val title: String, val width: Dp? = null, val weight: Float = 1f, val align: TextAlign = TextAlign.Start)

private val COLUMNS = listOf(
    Col("Kode", width = 136.dp),
    Col("Nama aset", weight = 2f),
    Col("Kategori", weight = 1.3f),
    Col("Lokasi", weight = 1.3f),
    Col("PIC", weight = 0.9f),
    Col("Kondisi", width = 76.dp),
    Col("Status", width = 140.dp),
    Col("Harga perolehan", width = 136.dp, align = TextAlign.End),
)

@Composable
private fun RowScope.cell(col: Col, content: @Composable () -> Unit) {
    val m = if (col.width != null) Modifier.width(col.width) else Modifier.weight(col.weight)
    Box(m.padding(horizontal = 8.dp), contentAlignment = if (col.align == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart) { content() }
}

@Composable
private fun HeaderRow(showCheck: Boolean) {
    Row(Modifier.fillMaxWidth().height(44.dp).padding(start = 8.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showCheck) Spacer(Modifier.width(40.dp))
        Spacer(Modifier.width(56.dp))
        COLUMNS.forEach { col ->
            cell(col) { Text(col.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = col.align) }
        }
    }
}

@Composable
private fun AssetRow(
    item: AssetListItem,
    photo: java.io.File?,
    checked: Boolean,
    showCheck: Boolean,
    onCheck: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(ROW_HEIGHT)
            .background(if (checked) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showCheck) Checkbox(checked = checked, onCheckedChange = { onCheck() }, modifier = Modifier.size(40.dp))
        AssetThumb(photo, size = 48.dp)
        Spacer(Modifier.width(8.dp))
        val t = MaterialTheme.typography.bodyMedium
        cell(COLUMNS[0]) { Text(item.code, style = t, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        cell(COLUMNS[1]) { Text(item.name, style = t, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        cell(COLUMNS[2]) { Text(item.categoryName, style = t, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        cell(COLUMNS[3]) { Text(item.locationName, style = t, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        cell(COLUMNS[4]) { Text(item.picName ?: "-", style = t, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        cell(COLUMNS[5]) { ConditionChip(item.condition) }
        cell(COLUMNS[6]) { AssetStatusChip(item.status) }
        cell(COLUMNS[7]) { Text(Fmt.rupiah(item.acquisitionCost), style = t, textAlign = TextAlign.End) }
    }
}

/** Tombol filter dengan menu pilihan; [allowNone] menambahkan opsi "Semua". */
@Composable
fun <T> FilterMenu(
    label: String,
    options: List<T>,
    selected: T?,
    itemLabel: (T) -> String,
    allowNone: Boolean = true,
    onSelect: (T?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null && allowNone,
            onClick = { open = true },
            label = { Text(selected?.let { "$label: ${itemLabel(it)}" } ?: label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (allowNone) DropdownMenuItem(text = { Text("Semua") }, onClick = { onSelect(null); open = false })
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(itemLabel(o), fontWeight = if (o == selected) FontWeight.SemiBold else null) },
                    onClick = { onSelect(o); open = false },
                )
            }
        }
    }
}
