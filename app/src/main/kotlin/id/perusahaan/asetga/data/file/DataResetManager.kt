package id.perusahaan.asetga.data.file

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import id.perusahaan.asetga.data.local.AppDatabase
import id.perusahaan.asetga.data.local.DefaultData
import id.perusahaan.asetga.domain.model.AppResult
import id.perusahaan.asetga.domain.model.AuditAction
import id.perusahaan.asetga.domain.model.AuditEntityType
import id.perusahaan.asetga.domain.repository.AuditLogRepository
import id.perusahaan.asetga.domain.session.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ResetScope(val label: String, val description: String) {
    OPERATIONAL(
        "Data operasional",
        "Aset & foto, mutasi, servis, stok & transaksi, stock opname, polis asuransi, dan audit log. Pengguna, master data, dan pengaturan tetap.",
    ),
    EVERYTHING(
        "Semua (seperti baru dipasang)",
        "Seluruh data termasuk pengguna & master data. Kategori dan satuan bawaan dibuat ulang, lalu Anda membuat akun Admin baru.",
    ),
}

/** Menghapus seluruh data sesuai [ResetScope]. Khusus Admin GA; tidak bisa dibatalkan. */
class DataResetManager(
    private val paths: AppPaths,
    private val db: AppDatabase,
    private val audit: AuditLogRepository,
    private val session: SessionManager,
) {
    suspend fun reset(scope: ResetScope): AppResult<Unit> = withContext(Dispatchers.IO) {
        if (session.currentUser?.role?.canManageMaster != true) return@withContext AppResult.Failure("Hanya Admin GA yang dapat menghapus seluruh data")
        db.useWriterConnection { t ->
            t.immediateTransaction {
                // Urutan anak → induk agar foreign key tidak dilanggar.
                val tables = OPERATIONAL_TABLES + if (scope == ResetScope.EVERYTHING) MASTER_TABLES else emptyList()
                tables.forEach { table -> t.usePrepared("DELETE FROM `$table`") { it.step() } }
                // Reset = mulai dari nol di perangkat ini saja: penghapusan massal ini TIDAK boleh ikut
                // tersinkron ke HP. Sinkron berikutnya akan mengambil kembali data dari perangkat lain.
                t.usePrepared("DELETE FROM `${id.perusahaan.asetga.sync.SyncSchema.TOMBSTONES}`") { it.step() }
                if (scope == ResetScope.EVERYTHING) {
                    t.usePrepared("DELETE FROM app_settings") { it.step() }
                    // Data bawaan (kategori, satuan, status, pengaturan) dibuat ulang.
                    DefaultData.seedStatements().forEach { (sql, args) ->
                        t.usePrepared(sql) { st ->
                            args.forEachIndexed { i, a ->
                                when (a) {
                                    is String -> st.bindText(i + 1, a)
                                    is Number -> st.bindLong(i + 1, a.toLong())
                                    else -> st.bindText(i + 1, a.toString())
                                }
                            }
                            st.step()
                        }
                    }
                }
            }
        }
        paths.photoDir.deleteRecursively()
        paths.photoDir.mkdirs()
        if (scope == ResetScope.EVERYTHING) {
            session.logout()
        } else {
            audit.log(AuditEntityType.SYSTEM, "reset", AuditAction.DELETE, "Seluruh data operasional dihapus")
        }
        AppResult.Success(Unit)
    }

    companion object {
        val OPERATIONAL_TABLES = listOf(
            "insurance_items", "insurance_policies", "audit_items", "audit_sessions", "stock_txns", "items",
            "service_records", "asset_mutations", "assets", "audit_logs",
        )
        val MASTER_TABLES = listOf(
            "insurance_types", "insurers", "departments", "divisions", "categories", "locations", "vendors", "units", "users",
        )
    }
}
