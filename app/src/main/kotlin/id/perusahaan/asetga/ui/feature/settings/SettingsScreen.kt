package id.perusahaan.asetga.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.data.file.ResetScope
import id.perusahaan.asetga.domain.model.ThemeMode
import id.perusahaan.asetga.ui.components.FormTextField
import id.perusahaan.asetga.ui.components.PasswordField
import id.perusahaan.asetga.ui.components.PhotoCache
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.screenViewModel
import id.perusahaan.asetga.ui.rememberShowMessage
import id.perusahaan.asetga.util.Fmt
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen() {
    val c = LocalContainer.current
    val vm = screenViewModel(c) { SettingsViewModel(c.settings, c.users, c.session, c.reset) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val user = c.session.currentUser
    val isAdmin = user?.role?.canManageMaster == true
    val show = rememberShowMessage()
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(vm) { vm.messages.collect(show) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).widthIn(max = 820.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Pengaturan", style = MaterialTheme.typography.headlineSmall)

        Section("Tampilan") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { m ->
                    FilterChip(selected = settings.themeMode == m, onClick = { vm.setTheme(m) }, label = { Text(m.label) })
                }
            }
        }

        Section("Keamanan") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Kunci aplikasi")
                    Text(
                        "Minta PIN / kata sandi saat aplikasi dibuka atau setelah jendela diminimalkan lebih dari 1 menit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(settings.appLockEnabled, vm::setAppLock)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { dialog = "pin" }) { Text(if (user?.hasPin == true) "Ubah PIN" else "Atur PIN") }
                OutlinedButton(onClick = { dialog = "password" }) { Text("Ganti kata sandi") }
            }
        }

        if (isAdmin) {
            Section("Perusahaan & penyusutan") {
                var company by remember(settings.companyName) { mutableStateOf(settings.companyName) }
                var residual by remember(settings.defaultResidualPercent) { mutableStateOf(Fmt.qty(settings.defaultResidualPercent)) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormTextField(company, { company = it }, "Nama perusahaan pada label", Modifier.weight(1f))
                    Button(onClick = { vm.setCompanyName(company) }) { Text("Simpan") }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormTextField(residual, { residual = it }, "Nilai residu default (%)", Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                    Button(onClick = { vm.setDefaultResidual(residual) }) { Text("Simpan") }
                }
            }
            Section("Hapus data") {
                Text("Tindakan ini tidak bisa dibatalkan. Buat backup terlebih dahulu.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                ResetScope.entries.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.label)
                            Text(s.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { dialog = "reset:${s.name}" }) { Text("Hapus…", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }

        Section("Tentang") {
            Text(
                "Aset GA Desktop · versi ${System.getProperty("asetga.version") ?: "dev"}" +
                    if (id.perusahaan.asetga.data.file.AppPaths.isPortable) " · portable" else "",
            )
            Text("Data: ${c.paths.root.absolutePath}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    when (val d = dialog) {
        "pin" -> PinDialog(onDismiss = { dialog = null }) { pin ->
            scope.launch {
                val err = vm.setPin(pin)
                if (err == null) dialog = null else show(err)
            }
        }
        "password" -> PasswordDialog(onDismiss = { dialog = null }) { cur, new, confirm ->
            scope.launch {
                val err = vm.changePassword(cur, new, confirm)
                if (err == null) dialog = null else show(err)
            }
        }
        null -> Unit
        else -> if (d.startsWith("reset:")) {
            val s = ResetScope.valueOf(d.removePrefix("reset:"))
            var typed by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("Hapus ${s.label.lowercase()}?") },
                text = {
                    Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.description)
                        FormTextField(typed, { typed = it }, "Ketik HAPUS untuk konfirmasi")
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            dialog = null
                            PhotoCache.clear()
                            vm.resetData(s)
                        },
                        enabled = typed.trim() == "HAPUS",
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text("Hapus") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Batal") } },
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun PinDialog(onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PIN pembuka kunci") },
        text = {
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("4–8 angka. PIN berlaku untuk akun Anda di komputer ini.")
                PasswordField(pin, { pin = it.filter(Char::isDigit).take(8) }, "PIN baru", keyboardType = KeyboardType.NumberPassword)
            }
        },
        confirmButton = { Button(onClick = { onSave(pin) }, enabled = pin.length >= 4) { Text("Simpan") } },
        dismissButton = {
            Row {
                TextButton(onClick = { onSave(null) }) { Text("Hapus PIN") }
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        },
    )
}

@Composable
private fun PasswordDialog(onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var cur by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ganti kata sandi") },
        text = {
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordField(cur, { cur = it }, "Kata sandi saat ini")
                PasswordField(new, { new = it }, "Kata sandi baru")
                PasswordField(confirm, { confirm = it }, "Ulangi kata sandi baru")
            }
        },
        confirmButton = { Button(onClick = { onSave(cur, new, confirm) }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
