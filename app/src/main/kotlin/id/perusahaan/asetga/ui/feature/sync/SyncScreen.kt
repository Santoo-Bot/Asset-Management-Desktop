package id.perusahaan.asetga.ui.feature.sync

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.data.file.LabelRenderer
import id.perusahaan.asetga.sync.PairingInfo
import id.perusahaan.asetga.ui.components.ErrorBanner
import id.perusahaan.asetga.ui.components.FormTextField
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.theme.AppTheme
import kotlinx.coroutines.launch
import java.awt.image.BufferedImage
import java.time.format.DateTimeFormatter

@Composable
fun SyncScreen() {
    val c = LocalContainer.current
    val state by c.sync.state.collectAsStateWithLifecycle()
    val isAdmin = c.session.currentUser?.role?.canManageMaster == true
    var hostIndex by remember { mutableStateOf(0) }
    val host = state.addresses.getOrNull(hostIndex) ?: state.addresses.firstOrNull()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Sinkron Wi-Fi", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Sinkron dua arah antara HP dan komputer ini lewat jaringan Wi-Fi/LAN yang sama, tanpa internet. " +
                "Hanya data yang berubah yang dikirim; foto hanya dikirim bila belum ada. Isi pesan terenkripsi dengan kode pasangan.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.error?.let { ErrorBanner(it) }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Section(Icons.Outlined.Wifi, "Server sinkron di komputer ini", Modifier.weight(1.2f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (state.running) "Aktif, siap menerima HP" else "Mati", fontWeight = FontWeight.Medium,
                            color = if (state.running) AppTheme.status.success else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Biarkan aplikasi terbuka selama sinkron.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(state.running, { if (it) c.sync.start() else c.sync.stop() })
                }
                if (state.running) {
                    if (state.addresses.isEmpty()) {
                        ErrorBanner("Komputer ini tidak terhubung ke jaringan Wi-Fi/LAN. Sambungkan ke jaringan yang sama dengan HP.")
                    } else {
                        if (state.addresses.size > 1) {
                            Text("Alamat jaringan (pilih yang satu jaringan dengan HP):", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.addresses.forEachIndexed { i, a -> FilterChip(selected = a == host, onClick = { hostIndex = i }, label = { Text(a) }) }
                            }
                        }
                        Text("Alamat: $host:${state.port}", fontFamily = FontFamily.Monospace)
                    }
                    SelectionContainer {
                        Text("Kode pasangan: ${PairingInfo.formatCode(state.code)}", fontFamily = FontFamily.Monospace)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = c.sync::refreshAddresses) { Text("Perbarui alamat") }
                        if (isAdmin) TextButton(onClick = c.sync::regenerateCode) { Text("Ganti kode (putuskan HP lama)") }
                    }
                    Text(
                        "Bila Windows menampilkan peringatan Firewall, pilih Izinkan untuk jaringan Private.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Section(Icons.Outlined.PhoneAndroid, "Pindai dari HP", Modifier.weight(1f)) {
                if (state.running && host != null) {
                    val qr = remember(host, state.port, state.code) { qrBitmap(c.sync.pairing(host).toUri()) }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Box(Modifier.background(Color.White).padding(12.dp)) { Image(qr, "QR pasangan", Modifier.size(220.dp)) }
                    }
                    Text(
                        "Di HP: Lainnya → Sinkron dengan komputer → Pindai QR. Setelah dipasangkan, HP cukup menekan Sinkron sekarang.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(
                        if (state.running) "QR tampil setelah komputer terhubung ke Wi-Fi/LAN (tekan Perbarui alamat)."
                        else "Nyalakan server sinkron untuk menampilkan QR.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Section(Icons.Outlined.History, "Riwayat sinkron", Modifier.fillMaxWidth()) {
            if (state.log.isEmpty()) Text("Belum ada sinkron sejak aplikasi dibuka. Riwayat lengkap ada di Audit log.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            val fmt = remember { DateTimeFormatter.ofPattern("dd MMM HH:mm:ss") }
            state.log.forEachIndexed { i, e ->
                if (i > 0) HorizontalDivider()
                Column(Modifier.padding(vertical = 6.dp)) {
                    if (e.report != null) {
                        Text("${e.time.format(fmt)} · ${e.report.peer}", fontWeight = FontWeight.Medium)
                        Text(e.report.summary, style = MaterialTheme.typography.bodySmall)
                        e.report.conflicts.take(10).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = AppTheme.status.warning) }
                    } else {
                        Text("${e.time.format(fmt)} · Gagal", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.error)
                        Text(e.error.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Section(Icons.Outlined.Computer, "Sinkron dengan komputer lain (opsional)", Modifier.fillMaxWidth()) {
            OtherComputer()
        }

        Section(null, "Sebelum sinkron pertama kali", Modifier.fillMaxWidth()) {
            Text(
                "Samakan data sekali lewat Backup & restore: buat backup di HP lalu pulihkan di komputer ini (atau sebaliknya). " +
                    "Setelah itu cukup sinkron Wi-Fi. Data yang dibuat terpisah di dua perangkat dengan kode sama (mis. kode aset kembar) " +
                    "akan dilewati dan ditampilkan sebagai bentrok di riwayat.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Bila data diubah di dua perangkat sebelum sinkron, perubahan yang paling akhir yang dipakai.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OtherComputer() {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf<String?>(null) }
    Text(
        "Untuk dua komputer: isi alamat & kode pasangan yang tampil di komputer lain.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FormTextField(address, { address = it.trim() }, "Alamat (mis. 192.168.1.20:8765)", Modifier.weight(1f))
        FormTextField(code, { code = it }, "Kode pasangan", Modifier.weight(1f))
        Button(
            enabled = progress == null && address.isNotBlank() && PairingInfo.normalizeCode(code).length >= 16,
            onClick = {
                val hostPort = address.removePrefix("http://").substringBefore('/')
                val target = PairingInfo(
                    hostPort.substringBefore(':'),
                    hostPort.substringAfter(':', "").toIntOrNull() ?: id.perusahaan.asetga.sync.SYNC_DEFAULT_PORT,
                    PairingInfo.normalizeCode(code),
                    hostPort,
                )
                scope.launch {
                    progress = "Menghubungkan…"
                    runCatching { c.sync.syncWith(target) { progress = it } }
                        .onFailure { c.sync.logError("${target.host}: ${it.message}") }
                    progress = null
                }
            },
        ) { Text("Sinkron sekarang") }
    }
    progress?.let {
        Text(it, style = MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@Composable
private fun Section(icon: ImageVector?, title: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

private fun qrBitmap(content: String): ImageBitmap {
    val m = LabelRenderer.qrMatrix(content)
    val scale = 8
    val img = BufferedImage(m.width * scale, m.height * scale, BufferedImage.TYPE_INT_RGB)
    for (y in 0 until img.height) for (x in 0 until img.width) {
        img.setRGB(x, y, if (m[x / scale, y / scale]) 0x000000 else 0xFFFFFF)
    }
    return img.toComposeImageBitmap()
}
