package id.perusahaan.asetga.ui.feature.master

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.domain.model.MasterType
import id.perusahaan.asetga.domain.validation.MasterValidator
import id.perusahaan.asetga.ui.components.EmptyState
import id.perusahaan.asetga.ui.components.ErrorBanner
import id.perusahaan.asetga.ui.components.FormTextField
import id.perusahaan.asetga.ui.components.SelectField
import id.perusahaan.asetga.ui.components.StatusChip
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.LocalNavigator
import id.perusahaan.asetga.ui.navigation.Screen
import id.perusahaan.asetga.ui.navigation.screenViewModel
import id.perusahaan.asetga.ui.rememberShowMessage

@Composable
fun MasterScreen(type: MasterType) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val vm = screenViewModel(c, type) { MasterListViewModel(type, c.masterData, c.settings, c.session) }
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val editor by vm.editor.collectAsStateWithLifecycle()
    val divisions by vm.divisions.collectAsStateWithLifecycle()
    val show = rememberShowMessage()
    LaunchedEffect(vm) { vm.messages.collect(show) }

    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(220.dp).fillMaxHeight().padding(vertical = 16.dp, horizontal = 8.dp)) {
            Text("Master data", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 12.dp, bottom = 8.dp))
            MasterType.entries.forEach { t ->
                NavigationDrawerItem(
                    label = { Text(t.label) },
                    selected = t == type,
                    onClick = { nav.replace(Screen.Master(t)) },
                    modifier = Modifier.height(44.dp),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(type.label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                OutlinedTextField(
                    ui.query, vm::setQuery, placeholder = { Text("Cari ${type.singular}") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, modifier = Modifier.width(280.dp),
                )
                if (vm.canEdit) {
                    Spacer(Modifier.width(12.dp))
                    Button(onClick = vm::openNew) {
                        Icon(Icons.Filled.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah")
                    }
                }
            }
            if (!vm.canEdit) {
                Text("Hanya Admin GA yang dapat mengubah master data.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxSize()) {
                if (ui.rows.isEmpty() && !ui.loading) {
                    EmptyState(Icons.Outlined.Category, "Belum ada ${type.singular}")
                } else {
                    LazyColumn {
                        items(ui.rows, key = { it.id }) { row ->
                            ListItem(
                                modifier = Modifier.clickable(enabled = vm.canEdit) { vm.openEdit(row) },
                                headlineContent = { Text(row.title) },
                                supportingContent = row.subtitle?.let { { Text(it) } },
                                trailingContent = {
                                    row.badge?.let {
                                        StatusChip(it, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    editor?.let { e ->
        val f = e.form
        AlertDialog(
            onDismissRequest = vm::closeEditor,
            title = { Text(if (e.isNew) "Tambah ${type.singular}" else "Ubah ${type.singular}") },
            text = {
                Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    e.message?.let { ErrorBanner(it) }
                    FormTextField(f.name, { v -> vm.updateForm { it.copy(name = v) } }, "Nama", required = true, error = e.errors[MasterValidator.FIELD_NAME])
                    when (type) {
                        MasterType.CATEGORY -> {
                            FormTextField(f.codePrefix, { v -> vm.updateForm { it.copy(codePrefix = v.uppercase()) } }, "Prefix kode", required = true, error = e.errors[MasterValidator.FIELD_PREFIX])
                            FormTextField(f.usefulLifeYears, { v -> vm.updateForm { it.copy(usefulLifeYears = v.filter(Char::isDigit)) } }, "Umur ekonomis (tahun)", required = true, error = e.errors[MasterValidator.FIELD_LIFE])
                            FormTextField(
                                f.residualPercent, { v -> vm.updateForm { it.copy(residualPercent = v) } }, "Nilai residu (%)",
                                error = e.errors[MasterValidator.FIELD_RESIDUAL], supporting = "Kosongkan untuk memakai nilai default",
                            )
                        }
                        MasterType.LOCATION -> FormTextField(f.address, { v -> vm.updateForm { it.copy(address = v) } }, "Alamat")
                        MasterType.DEPARTMENT -> SelectField(
                            "Divisi", divisions, divisions.firstOrNull { it.id == f.divisionId }, { it.name },
                            { d -> vm.updateForm { it.copy(divisionId = d?.id) } }, noneLabel = "Tanpa divisi",
                        )
                        MasterType.VENDOR, MasterType.INSURER -> {
                            FormTextField(f.phone, { v -> vm.updateForm { it.copy(phone = v) } }, "Telepon")
                            FormTextField(f.email, { v -> vm.updateForm { it.copy(email = v) } }, "Email")
                            FormTextField(f.address, { v -> vm.updateForm { it.copy(address = v) } }, "Alamat")
                        }
                        else -> Unit
                    }
                }
            },
            confirmButton = { Button(onClick = vm::save, enabled = !e.saving) { Text("Simpan") } },
            dismissButton = {
                Row {
                    if (!e.isNew) {
                        val row = ui.rows.firstOrNull { it.id == f.id }
                        if (row != null) TextButton(onClick = { vm.delete(row) }, enabled = !e.saving) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = vm::closeEditor) { Text("Batal") }
                }
            },
        )
    }
}
