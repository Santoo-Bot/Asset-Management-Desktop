package id.perusahaan.asetga.ui.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.data.file.BackupManager
import id.perusahaan.asetga.ui.LocalAppActions
import id.perusahaan.asetga.ui.components.ErrorBanner
import id.perusahaan.asetga.ui.components.FileDialogs
import id.perusahaan.asetga.ui.components.PasswordField
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.screenViewModel
import id.perusahaan.asetga.util.Fmt
import id.perusahaan.asetga.util.fileSize
import java.io.File

@Composable
fun BackupScreen() {
    val c = LocalContainer.current
    val vm = screenViewModel(c) { BackupViewModel(c.backup, c.photos) }
    val state by vm.state.collectAsStateWithLifecycle()
    val canRestore = c.session.currentUser?.role?.canManageMaster == true
    var askBackupPass by remember { mutableStateOf<File?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Backup & restore", style = MaterialTheme.typography.headlineSmall)
        Text(
            "File backup (.gabak) berisi database dan seluruh foto, terenkripsi AES-256 dengan passphrase. " +
                "Formatnya sama dengan aplikasi Android, jadi bisa dipindahkan bolak-balik antara HP dan komputer.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        StatusArea(state, onDismiss = vm::clearMessages)

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            SectionCard(Icons.Outlined.Backup, "Buat backup", Modifier.weight(1f)) {
                Text("Foto tersimpan: ${Fmt.number(state.photoCount.toLong())} file (${Fmt.fileSize(state.photoBytes)})", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Simpan ke flashdisk, folder Google Drive / OneDrive, atau kirim ke HP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        FileDialogs.saveFile("Simpan backup", vm.suggestedFileName(), BackupManager.EXTENSION)?.let { askBackupPass = it }
                    },
                    enabled = !state.busy,
                ) { Text("Backup ke file…") }
            }
            SectionCard(Icons.Outlined.Restore, "Pulihkan dari backup", Modifier.weight(1f)) {
                Text(
                    "Mengganti SELURUH data di komputer ini dengan isi file backup (mis. dari HP). " +
                        "Data lama disimpan dulu di folder \"sebelum-restore\".",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (canRestore) {
                    RestoreButton(vm, state.busy)
                } else {
                    Text("Hanya Admin GA yang dapat me-restore data.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        SectionCard(Icons.Outlined.PhoneAndroid, "Sinkron HP ⇄ Komputer (lewat file backup)", Modifier.fillMaxWidth()) {
            Steps(
                "Dari HP ke komputer",
                listOf(
                    "Di HP: Lainnya → Backup & restore → Simpan backup…, simpan ke Google Drive atau penyimpanan HP.",
                    "Pindahkan file .gabak ke komputer (Google Drive untuk desktop, kabel USB, atau WhatsApp Web).",
                    "Di sini: Pulihkan dari backup → pilih file → masukkan passphrase yang sama.",
                ),
            )
            Steps(
                "Dari komputer ke HP",
                listOf(
                    "Di sini: Backup ke file… lalu simpan ke folder Google Drive / kirim ke HP.",
                    "Di HP: Lainnya → Backup & restore → Pilih file backup (.gabak)…, lalu pilih file tersebut.",
                ),
            )
            Text(
                "Catatan: restore selalu mengganti seluruh data. Pastikan hanya satu perangkat yang dipakai mengubah data " +
                    "di antara dua sinkronisasi agar tidak ada perubahan yang tertimpa. Untuk sinkron per perubahan (dua arah) " +
                    "tanpa mengganti seluruh data, gunakan menu Sinkron Wi-Fi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard(Icons.Outlined.FolderOpen, "Lokasi data di komputer ini", Modifier.fillMaxWidth()) {
            Text(c.paths.root.absolutePath, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                "Database: databases/aset_ga.db · Foto: photos/. Folder ini tidak terhapus saat aplikasi diperbarui.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = { FileDialogs.reveal(c.paths.root) }) { Text("Buka folder") }
        }
    }

    askBackupPass?.let { target ->
        PassphraseDialog(
            title = "Passphrase backup",
            description = "Passphrase ini WAJIB diingat: tanpa passphrase, file backup tidak bisa dibuka (juga di HP).",
            confirm = true,
            validate = vm::validatePassphrase,
            onDismiss = { askBackupPass = null },
            onConfirm = { pass ->
                askBackupPass = null
                vm.backupTo(target, pass)
            },
        )
    }
    RestoreConfirm(vm, state)
}

/** Restore saat aplikasi baru dipasang (dari layar Selamat datang). */
@Composable
fun FirstRunRestore(onBack: () -> Unit) {
    val c = LocalContainer.current
    val vm = screenViewModel(c, "first-run") { BackupViewModel(c.backup, c.photos, firstRun = true) }
    val state by vm.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(
            Modifier.widthIn(max = 520.dp).padding(32.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            Column(Modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pulihkan data dari HP", style = MaterialTheme.typography.headlineSmall)
                Steps(
                    null,
                    listOf(
                        "Di HP: Lainnya → Backup & restore → Simpan backup…",
                        "Pindahkan file .gabak ke komputer ini (Google Drive, kabel USB, dll.).",
                        "Klik tombol di bawah, pilih file, lalu masukkan passphrase-nya.",
                        "Setelah selesai, masuk dengan akun yang sama seperti di HP.",
                    ),
                )
                StatusArea(state, onDismiss = vm::clearMessages)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RestoreButton(vm, state.busy)
                    TextButton(onClick = onBack, enabled = !state.busy) { Text("Kembali") }
                }
            }
        }
    }
    RestoreConfirm(vm, state)
}

@Composable
private fun RestoreButton(vm: BackupViewModel, busy: Boolean) {
    var source by remember { mutableStateOf<File?>(null) }
    Button(
        onClick = { FileDialogs.openFile("Pilih file backup", setOf(BackupManager.EXTENSION)).firstOrNull()?.let { source = it } },
        enabled = !busy,
    ) { Text("Pilih file backup…") }
    source?.let { file ->
        PassphraseDialog(
            title = "Passphrase untuk ${file.name}",
            description = "Masukkan passphrase yang dipakai saat backup dibuat.",
            confirm = false,
            validate = { p, _ -> if (p.isEmpty()) "Isi passphrase" else null },
            onDismiss = { source = null },
            onConfirm = { pass ->
                source = null
                vm.prepareRestore(file, pass)
            },
        )
    }
}

@Composable
private fun RestoreConfirm(vm: BackupViewModel, state: BackupUiState) {
    val actions = LocalAppActions.current
    val pending = state.pendingRestore ?: return
    AlertDialog(
        onDismissRequest = vm::cancelRestore,
        title = { Text("Ganti data dengan isi backup?") },
        text = {
            Text(
                "File backup valid: ${Fmt.number(pending.photoCount.toLong())} foto, skema database versi ${pending.schemaVersion}.\n\n" +
                    "Seluruh data di komputer ini akan diganti. Data lama dipindahkan ke folder \"sebelum-restore\". " +
                    "Setelah itu Anda perlu masuk kembali.",
            )
        },
        confirmButton = {
            Button(
                onClick = { vm.takePendingRestore()?.let(actions.applyRestore) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Ganti data") }
        },
        dismissButton = { TextButton(onClick = vm::cancelRestore) { Text("Batal") } },
    )
}

@Composable
private fun StatusArea(state: BackupUiState, onDismiss: () -> Unit) {
    state.progress?.let { p ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(p.label, style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(progress = { if (p.total == 0) 0f else p.done.toFloat() / p.total }, modifier = Modifier.fillMaxWidth())
        }
    } ?: if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Unit
    state.error?.let { ErrorBanner(it) }
    state.message?.let { msg ->
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(msg, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onDismiss) { Text("Tutup") }
            }
        }
    }
}

@Composable
private fun SectionCard(icon: ImageVector, title: String, modifier: Modifier, content: @Composable () -> Unit) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun Steps(title: String?, steps: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (title != null) Text(title, style = MaterialTheme.typography.titleSmall)
        steps.forEachIndexed { i, s ->
            Row {
                Text("${i + 1}.", Modifier.width(20.dp), style = MaterialTheme.typography.bodyMedium)
                Text(s, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
fun PassphraseDialog(
    title: String,
    description: String,
    confirm: Boolean,
    validate: (String, String?) -> String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var pass by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val submit = {
        error = validate(pass, if (confirm) again else null)
        if (error == null) onConfirm(pass)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.width(380.dp)) {
                Text(description, style = MaterialTheme.typography.bodyMedium)
                PasswordField(pass, { pass = it; error = null }, "Passphrase", onImeAction = if (confirm) null else submit)
                if (confirm) PasswordField(again, { again = it; error = null }, "Ulangi passphrase", onImeAction = submit)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { Button(onClick = submit) { Text("Lanjut") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
