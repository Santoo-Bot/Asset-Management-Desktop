package id.perusahaan.asetga.ui.feature.users

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.domain.model.Role
import id.perusahaan.asetga.domain.security.CredentialRules
import id.perusahaan.asetga.ui.components.ErrorBanner
import id.perusahaan.asetga.ui.components.FormTextField
import id.perusahaan.asetga.ui.components.PasswordField
import id.perusahaan.asetga.ui.components.SelectField
import id.perusahaan.asetga.ui.components.StatusChip
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.screenViewModel
import id.perusahaan.asetga.ui.rememberShowMessage

@Composable
fun UsersScreen() {
    val c = LocalContainer.current
    val vm = screenViewModel(c) { UsersViewModel(c.users, c.session) }
    val users by vm.users.collectAsStateWithLifecycle()
    val editor by vm.editor.collectAsStateWithLifecycle()
    val show = rememberShowMessage()
    LaunchedEffect(vm) { vm.messages.collect(show) }

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pengguna & peran", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Button(onClick = vm::openNew) {
                Icon(Icons.Filled.Add, null)
                Spacer(Modifier.width(6.dp))
                Text("Tambah pengguna")
            }
        }
        Text(
            "Admin GA: semua akses · Staf GA: kelola aset, mutasi, servis, stok · Viewer: hanya melihat",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxSize()) {
            LazyColumn {
                items(users, key = { it.id }) { u ->
                    ListItem(
                        modifier = Modifier.clickable { vm.openEdit(u) },
                        headlineContent = { Text(u.fullName + if (u.id == vm.currentUserId) " (Anda)" else "") },
                        supportingContent = { Text("@${u.username}") },
                        trailingContent = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (!u.isActive) StatusChip("Nonaktif", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                                StatusChip(u.role.label, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    editor?.let { e ->
        val isNew = e.existing == null
        AlertDialog(
            onDismissRequest = vm::close,
            title = { Text(if (isNew) "Tambah pengguna" else "Ubah ${e.existing?.fullName}") },
            text = {
                Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    e.message?.let { ErrorBanner(it) }
                    if (isNew) {
                        FormTextField(e.username, { v -> vm.update { it.copy(username = v.trim()) } }, "Username", required = true, error = e.errors[CredentialRules.FIELD_USERNAME])
                    }
                    FormTextField(e.fullName, { v -> vm.update { it.copy(fullName = v) } }, "Nama lengkap", required = true, error = e.errors[CredentialRules.FIELD_FULL_NAME])
                    SelectField("Peran", Role.entries, e.role, { it.label }, { r -> r?.let { v -> vm.update { it.copy(role = v) } } }, required = true)
                    PasswordField(
                        e.password, { v -> vm.update { it.copy(password = v) } },
                        if (isNew) "Kata sandi" else "Kata sandi baru (opsional)",
                        error = e.errors[CredentialRules.FIELD_PASSWORD],
                        supporting = if (isNew) null else "Kosongkan bila tidak diubah",
                    )
                    if (!isNew) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Akun aktif", Modifier.weight(1f))
                            Switch(e.isActive, { v -> vm.update { it.copy(isActive = v) } })
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = vm::save, enabled = !e.saving) { Text("Simpan") } },
            dismissButton = {
                Row {
                    if (!isNew && e.existing?.id != vm.currentUserId) {
                        TextButton(onClick = vm::delete) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = vm::close) { Text("Batal") }
                }
            },
        )
    }
}
