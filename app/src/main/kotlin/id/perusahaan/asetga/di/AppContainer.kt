package id.perusahaan.asetga.di

import androidx.room.Room
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.data.file.BackupManager
import id.perusahaan.asetga.data.file.DataResetManager
import id.perusahaan.asetga.data.file.ExportImportService
import id.perusahaan.asetga.data.file.InsuranceFileService
import id.perusahaan.asetga.data.file.OpnameFileService
import id.perusahaan.asetga.ui.feature.label.LabelSelection
import id.perusahaan.asetga.data.file.PhotoStorage
import id.perusahaan.asetga.data.local.AppDatabase
import id.perusahaan.asetga.data.local.DefaultData
import id.perusahaan.asetga.data.local.Migrations
import id.perusahaan.asetga.data.repository.AssetRepositoryImpl
import id.perusahaan.asetga.data.repository.AuditLogRepositoryImpl
import id.perusahaan.asetga.data.repository.DashboardRepositoryImpl
import id.perusahaan.asetga.data.repository.InsuranceRepositoryImpl
import id.perusahaan.asetga.data.repository.MasterDataRepositoryImpl
import id.perusahaan.asetga.data.repository.OperationRepositoryImpl
import id.perusahaan.asetga.data.repository.OpnameRepositoryImpl
import id.perusahaan.asetga.data.repository.SettingsRepositoryImpl
import id.perusahaan.asetga.data.repository.StockRepositoryImpl
import id.perusahaan.asetga.data.repository.UserRepositoryImpl
import id.perusahaan.asetga.domain.repository.AssetRepository
import id.perusahaan.asetga.domain.repository.AuditLogRepository
import id.perusahaan.asetga.domain.repository.DashboardRepository
import id.perusahaan.asetga.domain.repository.InsuranceRepository
import id.perusahaan.asetga.domain.repository.MasterDataRepository
import id.perusahaan.asetga.domain.repository.OperationRepository
import id.perusahaan.asetga.domain.repository.OpnameRepository
import id.perusahaan.asetga.domain.repository.SettingsRepository
import id.perusahaan.asetga.domain.repository.StockRepository
import id.perusahaan.asetga.domain.repository.UserRepository
import id.perusahaan.asetga.domain.security.PasswordHasher
import id.perusahaan.asetga.domain.session.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.time.Clock

/**
 * Pengganti Hilt di desktop: merakit database, repository, dan layanan file sekali saat aplikasi dibuka.
 * Repository yang dipakai adalah kode yang sama dengan aplikasi Android.
 *
 * Setelah restore, container lama ditutup ([close]) lalu dibuat ulang dengan database yang baru.
 */
class AppContainer(val paths: AppPaths, val clock: Clock = Clock.systemDefaultZone()) : AutoCloseable {

    init {
        paths.ensureDirs()
    }

    val db: AppDatabase = createDatabase(paths)

    init {
        // Bersihkan sisa fitur sinkron Wi-Fi (sudah dihapus) bila sempat terpasang oleh versi uji sebelumnya.
        runBlocking { removeLegacySyncObjects(db) }
    }

    val session = SessionManager(clock)
    val passwordHasher = PasswordHasher()

    val settings: SettingsRepository = SettingsRepositoryImpl(db.settingsDao())
    val audit: AuditLogRepository = AuditLogRepositoryImpl(db.auditLogDao(), session, clock)
    val users: UserRepository = UserRepositoryImpl(db.userDao(), passwordHasher, session, audit, clock)
    val masterData: MasterDataRepository = MasterDataRepositoryImpl(
        db, db.assetDao(), db.categoryDao(), db.locationDao(), db.divisionDao(), db.departmentDao(), db.vendorDao(),
        db.unitDao(), db.masterUsageDao(), db.insuranceTypeDao(), db.insurerDao(), session, audit, clock,
    )
    val assets: AssetRepository = AssetRepositoryImpl(
        db, db.assetDao(), db.categoryDao(), db.locationDao(), db.departmentDao(), db.divisionDao(), settings, session, audit, clock,
    )
    val operations: OperationRepository = OperationRepositoryImpl(
        db, db.assetDao(), db.mutationDao(), db.serviceDao(), db.locationDao(), db.departmentDao(), db.vendorDao(), session, audit, clock,
    )
    val stock: StockRepository = StockRepositoryImpl(db, db.stockDao(), db.unitDao(), db.locationDao(), session, audit, clock)
    val dashboard: DashboardRepository = DashboardRepositoryImpl(db.assetDao(), db.serviceDao(), db.stockDao(), db.insuranceDao(), settings, clock)
    val opname: OpnameRepository = OpnameRepositoryImpl(db, db.opnameDao(), db.assetDao(), session, audit, clock)
    val insurance: InsuranceRepository = InsuranceRepositoryImpl(
        db, db.insuranceDao(), db.insuranceTypeDao(), db.insurerDao(), db.assetDao(), session, audit, clock,
    )

    val photos = PhotoStorage(paths)
    val backup = BackupManager(paths, db, audit, session)
    val reset = DataResetManager(paths, db, audit, session)
    val exportImport = ExportImportService(
        paths, db.assetDao(), db.serviceDao(), db.stockDao(), db.categoryDao(), db.locationDao(), db.departmentDao(),
        db.divisionDao(), db.vendorDao(), db.assetStatusDao(), assets, settings, audit, session, clock,
    )
    val opnameFiles = OpnameFileService(paths)
    val insuranceFiles = InsuranceFileService(paths, db.insuranceDao())
    val labelSelection = LabelSelection()

    override fun close() {
        db.close()
    }

    companion object {
        fun createDatabase(paths: AppPaths): AppDatabase {
            paths.databaseDir.mkdirs()
            return Room.databaseBuilder<AppDatabase>(name = paths.databaseFile.absolutePath)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .addCallback(DefaultData.callback)
                .addMigrations(*Migrations.ALL)
                .build()
        }

        /** Tabel & trigger sisa fitur sinkron Wi-Fi yang sudah dihapus (idempoten, aman bila tidak ada). */
        private suspend fun removeLegacySyncObjects(db: AppDatabase) {
            val tables = listOf(
                "users", "categories", "locations", "divisions", "departments", "vendors", "units", "asset_statuses",
                "insurance_types", "insurers", "assets", "asset_mutations", "service_records", "items", "stock_txns",
                "audit_sessions", "audit_items", "insurance_policies", "insurance_items", "audit_logs",
            )
            db.useWriterConnection { t ->
                tables.forEach { name -> t.usePrepared("DROP TRIGGER IF EXISTS `sync_del_$name`") { it.step() } }
                t.usePrepared("DROP TABLE IF EXISTS `sync_tombstones`") { it.step() }
            }
        }
    }
}
