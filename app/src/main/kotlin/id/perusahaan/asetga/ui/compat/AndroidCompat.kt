package id.perusahaan.asetga.ui.compat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import id.perusahaan.asetga.ui.components.FileDialogs
import id.perusahaan.asetga.ui.components.FormTextField
import java.io.File

/*
 * Padanan desktop untuk API Android yang dipakai layar-layar hasil salinan dari aplikasi Android.
 * Nama & bentuk pemanggilannya sengaja dibuat sama agar kode layar hampir tidak perlu diubah.
 */

/** Pengganti androidx.activity.result.contract.ActivityResultContracts (hanya yang dipakai). */
object ActivityResultContracts {
    class OpenDocument
}

class OpenDocumentLauncher internal constructor(private val onResult: (File?) -> Unit) {
    /** [mimeTypes] diterjemahkan ke ekstensi file untuk dialog Buka. */
    fun launch(mimeTypes: Array<String>) {
        val ext = mimeTypes.flatMap { mime ->
            when (mime) {
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> listOf("xlsx")
                "text/csv", "text/comma-separated-values" -> listOf("csv")
                "application/pdf" -> listOf("pdf")
                else -> emptyList()
            }
        }.toSet()
        onResult(FileDialogs.openFile("Pilih file", ext).firstOrNull())
    }
}

/** Pengganti rememberLauncherForActivityResult(OpenDocument()): membuka dialog Buka file Windows. */
@Composable
fun rememberLauncherForActivityResult(
    @Suppress("UNUSED_PARAMETER") contract: ActivityResultContracts.OpenDocument,
    onResult: (File?) -> Unit,
): OpenDocumentLauncher = remember { OpenDocumentLauncher(onResult) }

/** Di desktop tidak ada izin kamera: konten (kolom scanner) langsung ditampilkan. */
@Composable
fun CameraPermissionGate(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") fallback: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(modifier) { content() }
}

/**
 * Pengganti kamera pemindai: kolom input untuk scanner barcode/QR USB. Scanner seperti ini bekerja
 * seperti keyboard (mengetik kode lalu Enter), jadi kode langsung diproses. Bisa juga diketik manual.
 */
@Composable
fun BarcodeScannerView(onCode: (String) -> Unit, paused: Boolean, modifier: Modifier = Modifier) {
    ScannerInput(onCode, paused, modifier)
}

@Composable
fun ScannerInput(onCode: (String) -> Unit, paused: Boolean = false, modifier: Modifier = Modifier, label: String = "Scan atau ketik kode, lalu Enter") {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val submit = {
        val code = text.trim()
        if (code.isNotEmpty() && !paused) {
            onCode(code)
            text = ""
        }
    }
    LaunchedEffect(paused) { if (!paused) runCatching { focus.requestFocus() } }
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.QrCodeScanner, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                enabled = !paused,
                modifier = Modifier.weight(1f).focusRequester(focus).onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                        submit(); true
                    } else {
                        false
                    }
                },
            )
        }
        Text(
            "Gunakan scanner barcode/QR USB (bekerja seperti keyboard) atau ketik kode aset / kode QR.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ManualCodeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier) { Text("Ketik kode manual") }
}

@Composable
fun ManualCodeDialog(onDismiss: () -> Unit, onSubmit: (String) -> Unit, title: String = "Masukkan kode") {
    var code by remember { mutableStateOf("") }
    val submit = { if (code.isNotBlank()) onSubmit(code.trim()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Box(Modifier.width(360.dp)) {
                FormTextField(code, { code = it }, "Kode (scan atau ketik)", imeAction = ImeAction.Done, onImeAction = submit)
            }
        },
        confirmButton = { TextButton(onClick = submit, enabled = code.isNotBlank()) { Text("Cari") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

/** Pengganti PhotoPicker Android: pilih foto dari file (tanpa kamera). */
@Composable
fun PhotoPicker(
    photoFile: File?,
    busy: Boolean,
    onPicked: (File) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
            if (busy) androidx.compose.material3.CircularProgressIndicator()
            else id.perusahaan.asetga.ui.components.AsyncPhoto(photoFile, "Foto", Modifier.size(140.dp), maxSide = 400)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { FileDialogs.openFile("Pilih foto", id.perusahaan.asetga.data.file.PhotoStorage.SUPPORTED_EXTENSIONS).firstOrNull()?.let(onPicked) },
                enabled = !busy,
            ) { Text(if (photoFile == null) "Pilih foto…" else "Ganti foto…") }
            if (photoFile != null) TextButton(onClick = onRemove) { Text("Hapus foto") }
        }
    }
}
