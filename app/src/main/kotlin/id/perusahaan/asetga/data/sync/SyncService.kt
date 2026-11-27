package id.perusahaan.asetga.data.sync

import androidx.room.RoomDatabase
import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.domain.model.AuditAction
import id.perusahaan.asetga.domain.model.AuditEntityType
import id.perusahaan.asetga.domain.repository.AuditLogRepository
import id.perusahaan.asetga.sync.PairingInfo
import id.perusahaan.asetga.sync.PhotoFiles
import id.perusahaan.asetga.sync.SyncClient
import id.perusahaan.asetga.sync.SyncEngine
import id.perusahaan.asetga.sync.SyncReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.LocalDateTime

data class SyncLogEntry(val time: LocalDateTime, val report: SyncReport?, val error: String? = null)

data class SyncServiceState(
    val running: Boolean = false,
    val port: Int = 0,
    val code: String = "",
    val addresses: List<String> = emptyList(),
    val error: String? = null,
    val log: List<SyncLogEntry> = emptyList(),
)

/**
 * Mengelola server sinkron selama aplikasi terbuka. Kode pasangan disimpan di folder data
 * (bukan di database) supaya HP yang sudah dipasangkan tetap bisa sinkron setelah aplikasi dibuka ulang.
 */
class SyncService(
    private val paths: AppPaths,
    private val db: RoomDatabase,
    private val audit: AuditLogRepository,
) : AutoCloseable {
    private val codeFile get() = File(paths.root, "sync-code")
    private val enabledFile get() = File(paths.root, "sync-enabled")
    private var server: DesktopSyncServer? = null

    private val _state = MutableStateFlow(SyncServiceState(code = loadOrCreateCode()))
    val state: StateFlow<SyncServiceState> = _state.asStateFlow()

    /** Nyalakan otomatis bila terakhir kali dibiarkan menyala. */
    fun autoStart() {
        if (enabledFile.exists()) start()
    }

    fun start() {
        if (server != null) return
        runCatching {
            DesktopSyncServer(paths, db, _state.value.code) { report -> onSynced(report) }
        }.onSuccess { s ->
            server = s
            enabledFile.writeText("1")
            _state.update { it.copy(running = true, port = s.port, addresses = DesktopDevice.lanAddresses(), error = null) }
        }.onFailure { e ->
            _state.update { it.copy(running = false, error = "Server sinkron gagal dinyalakan: ${e.message}") }
        }
    }

    fun stop() {
        server?.close()
        server = null
        enabledFile.delete()
        _state.update { it.copy(running = false) }
    }

    /** Ganti kode pasangan: HP yang memakai kode lama tidak bisa sinkron lagi sampai memindai QR baru. */
    fun regenerateCode() {
        val wasRunning = server != null
        server?.close()
        server = null
        val code = PairingInfo.newCode()
        codeFile.writeText(code)
        _state.update { it.copy(code = code, running = false) }
        if (wasRunning) start()
    }

    fun refreshAddresses() = _state.update { it.copy(addresses = DesktopDevice.lanAddresses()) }

    fun pairing(host: String): PairingInfo = PairingInfo(host, _state.value.port, _state.value.code, DesktopDevice.computerName())

    /** Komputer ini sebagai KLIEN: sinkron dengan komputer lain yang menampilkan kode pasangan. */
    suspend fun syncWith(target: PairingInfo, onProgress: (String) -> Unit): SyncReport {
        val report = SyncClient(SyncEngine(RoomSyncDatabase(db)), PhotoFiles(paths.photoDir), DesktopDevice.info(paths), target).sync(onProgress)
        onSynced(report)
        return report
    }

    fun logError(message: String) = _state.update { it.copy(log = (listOf(SyncLogEntry(LocalDateTime.now(), null, message)) + it.log).take(50)) }

    private suspend fun onSynced(report: SyncReport) {
        _state.update { it.copy(log = (listOf(SyncLogEntry(LocalDateTime.now(), report)) + it.log).take(50)) }
        runCatching { audit.log(AuditEntityType.SYSTEM, "sync", AuditAction.UPDATE, "Sinkron dengan ${report.peer}: ${report.summary}") }
    }

    private fun loadOrCreateCode(): String =
        codeFile.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.length >= 16 }
            ?: PairingInfo.newCode().also { paths.root.mkdirs(); codeFile.writeText(it) }

    override fun close() {
        server?.close()
        server = null
    }
}
