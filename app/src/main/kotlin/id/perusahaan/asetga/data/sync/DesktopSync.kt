package id.perusahaan.asetga.data.sync

import androidx.room.PooledConnection
import androidx.room.RoomDatabase
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteStatement
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.data.file.CrashLog
import id.perusahaan.asetga.sync.DeviceInfo
import id.perusahaan.asetga.sync.PairingInfo
import id.perusahaan.asetga.sync.PhotoFiles
import id.perusahaan.asetga.sync.Row
import id.perusahaan.asetga.sync.SYNC_DEFAULT_PORT
import id.perusahaan.asetga.sync.SyncDatabase
import id.perusahaan.asetga.sync.SyncEngine
import id.perusahaan.asetga.sync.SyncHost
import id.perusahaan.asetga.sync.SyncReport
import id.perusahaan.asetga.sync.SyncTx
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Akses SQL untuk mesin sinkron lewat koneksi tulis Room, sehingga perubahan hasil sinkron
 * langsung memicu pembaruan tampilan (Flow Room) seperti perubahan biasa.
 */
class RoomSyncDatabase(private val db: RoomDatabase) : SyncDatabase {
    override suspend fun <T> transaction(block: suspend SyncTx.() -> T): T =
        db.useWriterConnection { c -> c.immediateTransaction { RoomTx(this).block() } }

    private class RoomTx(private val c: PooledConnection) : SyncTx {
        override suspend fun query(sql: String, args: List<Any?>): List<Row> = c.usePrepared(sql) { st ->
            bind(st, args)
            val names = st.getColumnNames()
            val out = ArrayList<Row>()
            while (st.step()) {
                val row = LinkedHashMap<String, Any?>(names.size)
                names.forEachIndexed { i, n ->
                    row[n] = when (st.getColumnType(i)) {
                        SQLITE_INTEGER -> st.getLong(i)
                        SQLITE_FLOAT -> st.getDouble(i)
                        SQLITE_NULL -> null
                        SQLITE_BLOB -> st.getBlob(i)
                        else -> st.getText(i)
                    }
                }
                out += row
            }
            out
        }

        override suspend fun exec(sql: String, args: List<Any?>) {
            c.usePrepared(sql) { st ->
                bind(st, args)
                st.step()
            }
        }

        private fun bind(st: SQLiteStatement, args: List<Any?>) {
            args.forEachIndexed { i, a ->
                val idx = i + 1
                when (a) {
                    null -> st.bindNull(idx)
                    is String -> st.bindText(idx, a)
                    is Long -> st.bindLong(idx, a)
                    is Int -> st.bindLong(idx, a.toLong())
                    is Boolean -> st.bindLong(idx, if (a) 1 else 0)
                    is Double -> st.bindDouble(idx, a)
                    is Float -> st.bindDouble(idx, a.toDouble())
                    is ByteArray -> st.bindBlob(idx, a)
                    else -> st.bindText(idx, a.toString())
                }
            }
        }

        companion object {
            // Kode tipe kolom SQLite (androidx.sqlite.SQLITE_DATA_*).
            const val SQLITE_INTEGER = 1
            const val SQLITE_FLOAT = 2
            const val SQLITE_BLOB = 4
            const val SQLITE_NULL = 5
        }
    }
}

/** Identitas komputer ini untuk sinkron (disimpan di luar database agar tidak ikut tersalin lewat backup). */
object DesktopDevice {
    fun info(paths: AppPaths): DeviceInfo {
        val f = File(paths.root, "sync-device-id")
        val id = f.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
            ?: UUID.randomUUID().toString().also { f.writeText(it) }
        return DeviceInfo(id = id, name = computerName(), platform = "desktop")
    }

    fun computerName(): String =
        System.getenv("COMPUTERNAME") ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull() ?: "Komputer"

    /** Alamat IPv4 di jaringan lokal (Wi-Fi/LAN) yang bisa dihubungi HP. */
    fun lanAddresses(): List<String> = runCatching {
        val all = NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { ni -> ni.inetAddresses.toList().filterIsInstance<Inet4Address>().map { ni to it } }
            .filter { (_, a) -> !a.isLinkLocalAddress }
        // Utamakan alamat jaringan lokal (192.168.x, 10.x, 172.16–31.x); jaringan kantor tertentu memakai rentang lain.
        all.filter { (_, a) -> a.isSiteLocalAddress }.ifEmpty { all }
            // Utamakan adaptor Wi-Fi / Ethernet fisik di atas adaptor virtual (VPN, Hyper-V, VirtualBox).
            .sortedBy { (ni, _) ->
                val n = (ni.displayName + " " + ni.name).lowercase()
                when {
                    listOf("virtual", "vmware", "hyper-v", "vbox", "docker", "vpn", "tap", "wsl").any { it in n } -> 2
                    listOf("wi-fi", "wifi", "wlan", "wireless").any { it in n } -> 0
                    else -> 1
                }
            }
            .map { it.second.hostAddress }
            .distinct()
    }.getOrDefault(emptyList())
}

/**
 * Server sinkron di komputer (HTTP bawaan JDK). Hanya menerima permintaan yang terenkripsi dengan
 * kode pasangan yang sedang tampil; kode bisa diganti kapan saja untuk memutus perangkat lama.
 */
class DesktopSyncServer(
    paths: AppPaths,
    db: RoomDatabase,
    val code: String,
    onSynced: suspend (SyncReport) -> Unit,
) : AutoCloseable {
    private val engine = SyncEngine(RoomSyncDatabase(db))
    private val host = SyncHost(engine, PhotoFiles(paths.photoDir), DesktopDevice.info(paths), code, onSynced)
    private val server: HttpServer
    private val executor = Executors.newFixedThreadPool(2)
    val port: Int

    init {
        server = runCatching { HttpServer.create(InetSocketAddress(SYNC_DEFAULT_PORT), 0) }
            .getOrElse { HttpServer.create(InetSocketAddress(0), 0) }
        port = server.address.port
        server.createContext("/sync/") { ex -> handle(ex) }
        server.executor = executor
        server.start()
    }

    fun pairing(host: String) = PairingInfo(host, port, code, DesktopDevice.computerName())

    private fun handle(ex: HttpExchange) {
        try {
            val path = ex.requestURI.path.removePrefix("/sync")
            val body = ex.requestBody.use { it.readBytes() }
            val (status, out) = when {
                ex.requestMethod == "POST" && path == "/exchange" -> 200 to runBlocking { host.exchange(body) }
                ex.requestMethod == "POST" && path == "/push" -> 200 to runBlocking { host.push(body) }
                ex.requestMethod == "GET" && path.startsWith("/photo/") ->
                    host.getPhoto(path.removePrefix("/photo/"))?.let { 200 to it } ?: (404 to "Foto tidak ada".toByteArray())
                ex.requestMethod == "PUT" && path.startsWith("/photo/") -> {
                    host.putPhoto(path.removePrefix("/photo/"), body)
                    200 to ByteArray(0)
                }
                else -> 404 to "Tidak dikenal".toByteArray()
            }
            send(ex, status, out)
        } catch (e: SecurityException) {
            send(ex, 403, (e.message ?: "Ditolak").toByteArray())
        } catch (e: Exception) {
            CrashLog.write(e, "sync-server")
            send(ex, 500, (e.message ?: "Galat").toByteArray())
        }
    }

    private fun send(ex: HttpExchange, status: Int, body: ByteArray) {
        runCatching {
            ex.responseHeaders.add("Content-Type", "application/octet-stream")
            ex.sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
            if (body.isNotEmpty()) ex.responseBody.use { it.write(body) } else ex.close()
        }
    }

    override fun close() {
        server.stop(0)
        executor.shutdownNow()
    }
}
