package id.perusahaan.asetga.ui.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.perusahaan.asetga.data.file.BackupManager
import id.perusahaan.asetga.data.file.BackupProgress
import id.perusahaan.asetga.data.file.PhotoStorage
import id.perusahaan.asetga.domain.model.AppResult
import id.perusahaan.asetga.domain.security.BackupCrypto
import id.perusahaan.asetga.util.Fmt
import id.perusahaan.asetga.util.fileSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class BackupUiState(
    val photoCount: Int = 0,
    val photoBytes: Long = 0,
    val busy: Boolean = false,
    val progress: BackupProgress? = null,
    val message: String? = null,
    val error: String? = null,
    /** Restore sudah diperiksa & siap diterapkan (menunggu konfirmasi pengguna). */
    val pendingRestore: BackupManager.PreparedRestore? = null,
)

class BackupViewModel(
    private val backup: BackupManager,
    private val photos: PhotoStorage,
    private val firstRun: Boolean = false,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    init {
        refreshStats()
    }

    fun suggestedFileName() = backup.suggestedFileName()

    fun refreshStats() {
        viewModelScope.launch {
            val (count, bytes) = withContext(Dispatchers.IO) { photos.stats() }
            _state.update { it.copy(photoCount = count, photoBytes = bytes) }
        }
    }

    fun clearMessages() = _state.update { it.copy(message = null, error = null) }

    fun validatePassphrase(pass: String, confirm: String?): String? = when {
        pass.length < BackupCrypto.MIN_PASSPHRASE -> "Passphrase minimal ${BackupCrypto.MIN_PASSPHRASE} karakter"
        confirm != null && pass != confirm -> "Konfirmasi passphrase tidak sama"
        else -> null
    }

    fun backupTo(target: File, passphrase: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, progress = null, message = null, error = null) }
        viewModelScope.launch {
            val r = backup.backup(target, passphrase) { p -> _state.update { it.copy(progress = p) } }
            _state.update {
                when (r) {
                    is AppResult.Success -> it.copy(busy = false, progress = null, message = "Backup tersimpan: ${target.name} (${Fmt.fileSize(r.value)})")
                    is AppResult.Failure -> it.copy(busy = false, progress = null, error = r.message)
                }
            }
        }
    }

    fun prepareRestore(source: File, passphrase: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, progress = null, message = null, error = null) }
        viewModelScope.launch {
            val r = backup.prepareRestore(source, passphrase, firstRun) { p -> _state.update { it.copy(progress = p) } }
            _state.update {
                when (r) {
                    is AppResult.Success -> it.copy(busy = false, progress = null, pendingRestore = r.value)
                    is AppResult.Failure -> it.copy(busy = false, progress = null, error = r.message)
                }
            }
        }
    }

    fun cancelRestore() {
        _state.value.pendingRestore?.let(BackupManager::discard)
        _state.update { it.copy(pendingRestore = null) }
    }

    /** Diambil oleh layar untuk diterapkan oleh AppRoot (container dibuat ulang). */
    fun takePendingRestore(): BackupManager.PreparedRestore? {
        val p = _state.value.pendingRestore
        _state.update { it.copy(pendingRestore = null) }
        return p
    }

    override fun onCleared() {
        _state.value.pendingRestore?.let(BackupManager::discard)
    }
}
