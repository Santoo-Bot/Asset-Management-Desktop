package id.perusahaan.asetga.sync

/*
 * Mesin sinkron Aset GA, Kotlin murni (tanpa Android/Room/Compose) agar file-file di paket
 * `id.perusahaan.asetga.sync` bisa disalin apa adanya ke aplikasi Android.
 *
 * Prinsip:
 * - Setiap perangkat mengirim MANIFEST: id + updatedAt semua baris, daftar penghapusan (tombstone), dan nama foto.
 * - Pihak lain membandingkan dengan datanya sendiri; hanya baris yang berbeda yang dikirim.
 * - Konflik: perubahan dengan updatedAt terbaru yang menang (last-writer-wins per baris).
 * - Penghapusan dicatat oleh trigger SQLite ke tabel `sync_tombstones` (tabel tambahan di luar skema Room,
 *   sehingga skema v13 dan file backup tetap kompatibel).
 * - Tidak memakai "waktu sinkron terakhir", jadi tetap benar setelah restore backup atau jam perangkat berbeda.
 */

/** Satu baris tabel: nama kolom → nilai (Long, Double, String, atau null). */
typealias Row = Map<String, Any?>

/** Akses SQL mentah yang disediakan platform (desktop: koneksi Room; Android: SupportSQLiteDatabase). */
interface SyncDatabase {
    suspend fun <T> transaction(block: suspend SyncTx.() -> T): T
}

interface SyncTx {
    suspend fun query(sql: String, args: List<Any?> = emptyList()): List<Row>
    suspend fun exec(sql: String, args: List<Any?> = emptyList())
}

/** Tabel yang disinkronkan, urutan induk → anak (untuk foreign key). */
data class SyncTable(val name: String, val changeColumn: String = "updatedAt")

object SyncSchema {
    val TABLES = listOf(
        SyncTable("users"),
        SyncTable("categories"),
        SyncTable("locations"),
        SyncTable("divisions"),
        SyncTable("departments"),
        SyncTable("vendors"),
        SyncTable("units"),
        SyncTable("asset_statuses"),
        SyncTable("insurance_types"),
        SyncTable("insurers"),
        SyncTable("assets"),
        SyncTable("asset_mutations"),
        SyncTable("service_records"),
        SyncTable("items"),
        SyncTable("stock_txns"),
        SyncTable("audit_sessions"),
        SyncTable("audit_items"),
        SyncTable("insurance_policies"),
        SyncTable("insurance_items"),
        SyncTable("audit_logs", changeColumn = "timestamp"),
    )
    val BY_NAME = TABLES.associateBy { it.name }
    const val TOMBSTONES = "sync_tombstones"

    /** Waktu sekarang (ms) di SQL, dipakai trigger penghapusan. */
    private const val NOW_MS = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"

    val setupSql: List<String> = buildList {
        add("CREATE TABLE IF NOT EXISTS `$TOMBSTONES` (`tableName` TEXT NOT NULL, `rowId` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`tableName`, `rowId`))")
        TABLES.forEach { t ->
            add(
                "CREATE TRIGGER IF NOT EXISTS `sync_del_${t.name}` AFTER DELETE ON `${t.name}` BEGIN " +
                    "INSERT OR REPLACE INTO `$TOMBSTONES` (tableName, rowId, deletedAt) VALUES ('${t.name}', OLD.id, $NOW_MS); END",
            )
        }
    }
}

/** Ringkasan keadaan data satu perangkat. */
data class Manifest(
    /** tabel → (id → updatedAt). */
    val rows: Map<String, Map<String, Long>>,
    /** tabel → (id → deletedAt). */
    val tombstones: Map<String, Map<String, Long>>,
    val photos: Set<String>,
)

/** Rencana pertukaran dari sudut pandang SATU pihak terhadap manifest pihak lain. */
data class SyncPlan(
    /** Baris yang harus dikirim ke pihak lain (lebih baru di sini / tidak ada di sana). */
    val send: Map<String, List<String>>,
    /** Penghapusan yang harus dikirim ke pihak lain. */
    val sendTombstones: Map<String, Map<String, Long>>,
    val photosToSend: Set<String>,
    val photosToReceive: Set<String>,
)

data class ApplyResult(val applied: Int, val deleted: Int, val conflicts: List<String>)

class SyncEngine(private val db: SyncDatabase) {

    /** Buat tabel tombstone & trigger (idempoten). Panggil setiap kali database dibuka. */
    suspend fun setup() = db.transaction {
        SyncSchema.setupSql.forEach { exec(it) }
    }

    suspend fun manifest(photos: Set<String>): Manifest = db.transaction {
        val rows = SyncSchema.TABLES.associate { t ->
            t.name to query("SELECT id, `${t.changeColumn}` AS ts FROM `${t.name}`")
                .associate { r -> r["id"].toString() to (r["ts"] as Number).toLong() }
        }
        val tomb = HashMap<String, MutableMap<String, Long>>()
        query("SELECT tableName, rowId, deletedAt FROM `${SyncSchema.TOMBSTONES}`").forEach { r ->
            tomb.getOrPut(r["tableName"].toString()) { HashMap() }[r["rowId"].toString()] = (r["deletedAt"] as Number).toLong()
        }
        Manifest(rows, tomb, photos)
    }

    /** Bandingkan manifest [local] (perangkat ini) dengan [remote]: apa yang perlu dikirim & diterima. */
    fun plan(local: Manifest, remote: Manifest): SyncPlan {
        val send = HashMap<String, List<String>>()
        SyncSchema.TABLES.forEach { t ->
            val mine = local.rows[t.name].orEmpty()
            val theirs = remote.rows[t.name].orEmpty()
            val theirTomb = remote.tombstones[t.name].orEmpty()
            val ids = mine.filter { (id, ts) ->
                val remoteTs = theirs[id]
                val deletedThere = theirTomb[id]
                when {
                    deletedThere != null && deletedThere >= ts -> false // sudah dihapus di sana setelah perubahan terakhir di sini
                    remoteTs == null -> true
                    else -> ts > remoteTs
                }
            }.keys.toList()
            if (ids.isNotEmpty()) send[t.name] = ids
        }
        val sendTomb = HashMap<String, Map<String, Long>>()
        local.tombstones.forEach { (table, map) ->
            val theirs = remote.tombstones[table].orEmpty()
            val newer = map.filter { (id, at) -> (theirs[id] ?: Long.MIN_VALUE) < at }
            if (newer.isNotEmpty()) sendTomb[table] = newer
        }
        return SyncPlan(
            send = send,
            sendTombstones = sendTomb,
            photosToSend = local.photos - remote.photos,
            photosToReceive = remote.photos - local.photos,
        )
    }

    /** Ambil isi lengkap baris-baris yang akan dikirim. */
    suspend fun rows(ids: Map<String, List<String>>): Map<String, List<Row>> = db.transaction {
        ids.mapValues { (table, list) ->
            require(table in SyncSchema.BY_NAME) { "Tabel tidak dikenal: $table" }
            list.chunked(500).flatMap { chunk ->
                query("SELECT * FROM `$table` WHERE id IN (${chunk.joinToString(",") { "?" }})", chunk)
            }
        }
    }

    /**
     * Terapkan data dari pihak lain dalam satu transaksi: penghapusan dulu (anak → induk), lalu baris
     * (induk → anak). Baris yang bentrok (mis. kode aset sama dengan id berbeda) dilewati & dilaporkan.
     */
    suspend fun apply(rows: Map<String, List<Row>>, tombstones: Map<String, Map<String, Long>>): ApplyResult = db.transaction {
        var deleted = 0
        var applied = 0
        val conflicts = ArrayList<String>()

        SyncSchema.TABLES.reversed().forEach { t ->
            tombstones[t.name].orEmpty().forEach { (id, deletedAt) ->
                val local = query("SELECT `${t.changeColumn}` AS ts FROM `${t.name}` WHERE id = ?", listOf(id)).firstOrNull()
                var deletedNow = false
                if (local != null && (local["ts"] as Number).toLong() <= deletedAt) {
                    try {
                        exec("DELETE FROM `${t.name}` WHERE id = ?", listOf(id))
                        deleted++
                        deletedNow = true
                    } catch (e: Exception) {
                        conflicts += "Gagal menghapus ${label(t.name)} $id: masih dipakai data lain"
                    }
                }
                // Simpan tombstone dengan waktu hapus ASLI (trigger baru saja mencatat "sekarang"), agar
                // perubahan yang dibuat di perangkat lain setelah penghapusan tetap menang.
                // (Tanpa UPSERT: SQLite Android 8 belum mendukungnya.)
                val existing = query(
                    "SELECT deletedAt FROM `${SyncSchema.TOMBSTONES}` WHERE tableName = ? AND rowId = ?", listOf(t.name, id),
                ).firstOrNull()?.get("deletedAt") as? Number
                when {
                    existing == null -> exec(
                        "INSERT INTO `${SyncSchema.TOMBSTONES}` (tableName, rowId, deletedAt) VALUES (?, ?, ?)", listOf(t.name, id, deletedAt),
                    )
                    deletedNow || existing.toLong() < deletedAt -> exec(
                        "UPDATE `${SyncSchema.TOMBSTONES}` SET deletedAt = ? WHERE tableName = ? AND rowId = ?", listOf(deletedAt, t.name, id),
                    )
                }
            }
        }

        SyncSchema.TABLES.forEach { t ->
            rows[t.name].orEmpty().forEach { row ->
                val id = row["id"]?.toString() ?: return@forEach
                val ts = (row[t.changeColumn] as? Number)?.toLong() ?: return@forEach
                val tomb = query("SELECT deletedAt FROM `${SyncSchema.TOMBSTONES}` WHERE tableName = ? AND rowId = ?", listOf(t.name, id)).firstOrNull()
                if (tomb != null && (tomb["deletedAt"] as Number).toLong() >= ts) return@forEach
                val local = query("SELECT `${t.changeColumn}` AS ts FROM `${t.name}` WHERE id = ?", listOf(id)).firstOrNull()
                if (local != null && (local["ts"] as Number).toLong() >= ts) return@forEach
                val cols = row.keys.toList()
                try {
                    if (local == null) {
                        exec(
                            "INSERT INTO `${t.name}` (${cols.joinToString { "`$it`" }}) VALUES (${cols.joinToString { "?" }})",
                            cols.map { row[it] },
                        )
                    } else {
                        val set = cols.filter { it != "id" }
                        exec(
                            "UPDATE `${t.name}` SET ${set.joinToString { "`$it` = ?" }} WHERE id = ?",
                            set.map { row[it] } + id,
                        )
                    }
                    applied++
                } catch (e: Exception) {
                    conflicts += "${label(t.name)} ${row["code"] ?: row["name"] ?: row["username"] ?: id}: ${conflictReason(e)}"
                }
            }
        }
        ApplyResult(applied, deleted, conflicts)
    }

    private fun conflictReason(e: Exception): String {
        val m = e.message.orEmpty()
        return when {
            m.contains("UNIQUE", ignoreCase = true) -> "kode/nama sudah dipakai data lain di perangkat ini"
            m.contains("FOREIGN KEY", ignoreCase = true) -> "data induk (kategori/lokasi/dll.) belum ada"
            else -> m.take(120)
        }
    }

    companion object {
        private val LABELS = mapOf(
            "users" to "Pengguna", "categories" to "Kategori", "locations" to "Lokasi", "divisions" to "Divisi",
            "departments" to "Departemen", "vendors" to "Vendor", "units" to "Satuan", "asset_statuses" to "Status",
            "insurance_types" to "Tipe asuransi", "insurers" to "Perusahaan asuransi", "assets" to "Aset",
            "asset_mutations" to "Mutasi", "service_records" to "Servis", "items" to "Barang", "stock_txns" to "Transaksi stok",
            "audit_sessions" to "Sesi opname", "audit_items" to "Item opname", "insurance_policies" to "Polis",
            "insurance_items" to "Aset polis", "audit_logs" to "Audit log",
        )

        fun label(table: String) = LABELS[table] ?: table

        /** Nama file foto yang aman (mencegah path traversal). */
        val PHOTO_NAME = Regex("^[A-Za-z0-9._-]{1,128}$")
    }
}
