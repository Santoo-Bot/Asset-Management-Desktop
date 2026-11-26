package id.perusahaan.asetga.ui.feature.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.perusahaan.asetga.domain.model.User
import id.perusahaan.asetga.domain.security.CredentialRules
import id.perusahaan.asetga.ui.AppIcon
import id.perusahaan.asetga.ui.feature.backup.FirstRunRestore
import id.perusahaan.asetga.ui.components.ErrorBanner
import id.perusahaan.asetga.ui.components.FormTextField
import id.perusahaan.asetga.ui.components.PasswordField
import id.perusahaan.asetga.ui.navigation.LocalContainer
import id.perusahaan.asetga.ui.navigation.screenViewModel

@Composable
private fun authViewModel(): AuthViewModel {
    val c = LocalContainer.current
    return screenViewModel(c) { AuthViewModel(c.users, c.settings, c.session) }
}

/** Kartu di tengah jendela dengan logo & judul. */
@Composable
private fun AuthCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        Card(
            modifier = Modifier.padding(32.dp).width(440.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(Modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(48.dp)) { AppIcon.drawIcon(this) }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Aset GA", style = MaterialTheme.typography.titleLarge)
                        Text("Manajemen Aset & Inventaris", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                content()
            }
        }
    }
}

@Composable
private fun SubmitButton(text: String, loading: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = !loading, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(text)
    }
}

/** Pertama kali dibuka: buat akun Admin GA, atau pulihkan dari backup HP. */
@Composable
fun SetupScreen() {
    val vm = authViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showRestore by remember { mutableStateOf(false) }

    if (showRestore) {
        FirstRunRestore(onBack = { showRestore = false })
        return
    }
    AuthCard("Selamat datang", "Buat akun Admin GA pertama untuk mulai memakai aplikasi di komputer ini.") {
        state.message?.let { ErrorBanner(it) }
        FormTextField(fullName, { fullName = it }, "Nama lengkap", error = state.fieldErrors[CredentialRules.FIELD_FULL_NAME], required = true)
        FormTextField(username, { username = it.trim() }, "Username", error = state.fieldErrors[CredentialRules.FIELD_USERNAME], required = true)
        PasswordField(password, { password = it }, "Kata sandi", error = state.fieldErrors[CredentialRules.FIELD_PASSWORD])
        PasswordField(
            confirm, { confirm = it }, "Ulangi kata sandi", error = state.fieldErrors[CredentialRules.FIELD_CONFIRM],
            imeAction = ImeAction.Done, onImeAction = { vm.setupAdmin(fullName, username, password, confirm) },
        )
        SubmitButton("Buat akun Admin", state.loading) { vm.setupAdmin(fullName, username, password, confirm) }
        TextButton(onClick = { showRestore = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Sudah punya data di HP? Pulihkan dari file backup (.gabak)")
        }
    }
}

@Composable
fun LoginScreen() {
    val vm = authViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AuthCard("Masuk", "Gunakan akun yang sama seperti di aplikasi Android (setelah data dipulihkan).") {
        state.message?.let { ErrorBanner(it) }
        FormTextField(username, { username = it.trim() }, "Username")
        PasswordField(password, { password = it }, "Kata sandi", imeAction = ImeAction.Done, onImeAction = { vm.login(username, password) })
        SubmitButton("Masuk", state.loading) { vm.login(username, password) }
    }
}

/** Aplikasi terkunci: buka dengan PIN (bila diatur) atau kata sandi. */
@Composable
fun LockScreen(user: User) {
    val vm = authViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    var usePin by remember(user.id) { mutableStateOf(user.hasPin) }
    var secret by remember { mutableStateOf("") }
    val submit = {
        if (usePin) vm.unlockWithPin(user, secret) else vm.unlockWithPassword(user, secret)
        secret = ""
    }
    AuthCard("Aplikasi terkunci", "Halo ${user.fullName}, masukkan ${if (usePin) "PIN" else "kata sandi"} untuk melanjutkan.") {
        state.message?.let { ErrorBanner(it) }
        PasswordField(
            secret, { secret = if (usePin) it.filter(Char::isDigit).take(8) else it },
            if (usePin) "PIN" else "Kata sandi",
            keyboardType = if (usePin) KeyboardType.NumberPassword else KeyboardType.Password,
            imeAction = ImeAction.Done, onImeAction = submit,
        )
        SubmitButton("Buka", state.loading, submit)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (user.hasPin) {
                TextButton(onClick = { usePin = !usePin; secret = "" }) { Text(if (usePin) "Pakai kata sandi" else "Pakai PIN") }
            } else {
                Spacer(Modifier.width(1.dp))
            }
            TextButton(onClick = vm::switchUser) { Text("Ganti pengguna") }
        }
    }
}
