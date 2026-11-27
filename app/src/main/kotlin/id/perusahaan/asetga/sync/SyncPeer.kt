package id.perusahaan.asetga.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Folder foto (`<filesDir>/photos`), sama di Android & desktop. */
class PhotoFiles(private val dir: File) {
    fun names(): Set<String> = dir.listFiles().orEmpty().filter { it.isFile && SyncEngine.PHOTO_NAME.matches(it.name) }.map { it.name }.toSet()

    fun read(name: String): ByteArray? = file(name)?.takeIf { it.isFile }?.readBytes()

    fun write(name: String, bytes: ByteArray) {
        val target = file(name) ?: throw IOException("Nama foto tidak valid")
        dir.mkdirs()
        val tmp = File(dir, "$name.part")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun file(name: String): File? = if (SyncEngine.PHOTO_NAME.matches(name) && !name.endsWith(".part")) File(dir, name) else null
}

/**
 * Sisi SERVER (komputer yang menampilkan QR). Tidak bergantung pada pustaka HTTP tertentu:
 * pemanggil meneruskan body terenkripsi dan mengirim balik hasilnya.
 */
class SyncHost(
    private val engine: SyncEngine,
    private val photos: PhotoFiles,
    private val self: DeviceInfo,
    code: String,
    /** Dipanggil setelah data klien diterapkan (mis. untuk audit log & tampilan). */
    private val onSynced: suspend (SyncReport) -> Unit = {},
) {
    private val crypto = SyncCrypto(code)
    private val mutex = Mutex()
    private var pending: Pending? = null

    private class Pending(val peer: DeviceInfo, val sentRows: Int, val sentTombstones: Int, val photosOffered: Int)

    suspend fun exchange(body: ByteArray): ByteArray = mutex.withLock {
        val req = SyncJson.decodeFromString(ExchangeRequest.serializer(), String(crypto.decrypt(body)))
        if (req.device.protocol != SYNC_PROTOCOL_VERSION) throw IllegalStateException("Versi aplikasi berbeda; perbarui kedua aplikasi")
        val local = engine.manifest(photos.names())
        val remote = req.manifest.toManifest()
        val mine = engine.plan(local, remote)
        val theirs = engine.plan(remote, local)
        val rows = engine.rows(mine.send).mapValues { (_, list) -> list.map { it.toJson() } }
        pending = Pending(req.device, rows.values.sumOf { it.size }, mine.sendTombstones.values.sumOf { it.size }, mine.photosToSend.size)
        val resp = ExchangeResponse(
            device = self,
            rows = rows,
            tombstones = mine.sendTombstones,
            wantRows = theirs.send,
            wantTombstones = theirs.sendTombstones.mapValues { it.value.keys.toList() },
            photosOffered = mine.photosToSend.sorted(),
            photosWanted = mine.photosToReceive.sorted(),
        )
        crypto.encrypt(SyncJson.encodeToString(ExchangeResponse.serializer(), resp).toByteArray())
    }

    suspend fun push(body: ByteArray): ByteArray = mutex.withLock {
        val req = SyncJson.decodeFromString(PushRequest.serializer(), String(crypto.decrypt(body)))
        val result = engine.apply(req.rows.mapValues { (_, l) -> l.map { it.toRow() } }, req.tombstones)
        val p = pending
        onSynced(
            SyncReport(
                peer = req.device.name,
                received = result.applied,
                sent = p?.sentRows ?: 0,
                deletedHere = result.deleted,
                deletedThere = p?.sentTombstones ?: 0,
                photosReceived = 0,
                photosSent = p?.photosOffered ?: 0,
                conflicts = result.conflicts,
            ),
        )
        crypto.encrypt(SyncJson.encodeToString(PushResponse.serializer(), PushResponse(result.applied, result.deleted, result.conflicts)).toByteArray())
    }

    fun getPhoto(name: String): ByteArray? = photos.read(name)?.let(crypto::encrypt)

    fun putPhoto(name: String, body: ByteArray) = photos.write(name, crypto.decrypt(body))
}

/**
 * Sisi KLIEN (HP, atau komputer lain): menjalankan seluruh alur sinkron terhadap [pairing].
 * Memakai HttpURLConnection sehingga jalan di Android maupun desktop.
 */
class SyncClient(
    private val engine: SyncEngine,
    private val photos: PhotoFiles,
    private val self: DeviceInfo,
    private val pairing: PairingInfo,
) {
    private val crypto = SyncCrypto(pairing.code)
    private val base = "http://${pairing.host}:${pairing.port}/sync"

    /** [onProgress] menerima teks langkah yang sedang berjalan. */
    suspend fun sync(onProgress: (String) -> Unit = {}): SyncReport = withContext(Dispatchers.IO) {
        onProgress("Membandingkan data…")
        val manifest = engine.manifest(photos.names())
        val exReq = ExchangeRequest(self, ManifestDto.of(manifest))
        val ex = SyncJson.decodeFromString(
            ExchangeResponse.serializer(),
            String(crypto.decrypt(post("/exchange", crypto.encrypt(SyncJson.encodeToString(ExchangeRequest.serializer(), exReq).toByteArray())))),
        )

        onProgress("Menerapkan perubahan dari ${ex.device.name}…")
        val applied = engine.apply(ex.rows.mapValues { (_, l) -> l.map { it.toRow() } }, ex.tombstones)

        onProgress("Mengirim perubahan…")
        val myRows = engine.rows(ex.wantRows).mapValues { (_, l) -> l.map { it.toJson() } }
        val myTombs = manifest.tombstones.mapNotNull { (table, map) ->
            val want = ex.wantTombstones[table]?.toSet() ?: return@mapNotNull null
            table to map.filterKeys { it in want }
        }.toMap()
        val push = SyncJson.decodeFromString(
            PushResponse.serializer(),
            String(crypto.decrypt(post("/push", crypto.encrypt(SyncJson.encodeToString(PushRequest.serializer(), PushRequest(self, myRows, myTombs)).toByteArray())))),
        )

        var received = 0
        ex.photosOffered.filter { SyncEngine.PHOTO_NAME.matches(it) }.forEachIndexed { i, name ->
            onProgress("Mengunduh foto ${i + 1}/${ex.photosOffered.size}…")
            photos.write(name, crypto.decrypt(request("GET", "/photo/$name", null)))
            received++
        }
        var sent = 0
        ex.photosWanted.forEachIndexed { i, name ->
            val bytes = photos.read(name) ?: return@forEachIndexed
            onProgress("Mengirim foto ${i + 1}/${ex.photosWanted.size}…")
            request("PUT", "/photo/$name", crypto.encrypt(bytes))
            sent++
        }
        SyncReport(
            peer = ex.device.name,
            received = applied.applied,
            sent = push.applied,
            deletedHere = applied.deleted,
            deletedThere = push.deleted,
            photosReceived = received,
            photosSent = sent,
            conflicts = applied.conflicts + push.conflicts.map { "${ex.device.name}: $it" },
        )
    }

    private fun post(path: String, body: ByteArray) = request("POST", path, body)

    private fun request(method: String, path: String, body: ByteArray?): ByteArray {
        val conn = URL(base + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 8_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("Content-Type", "application/octet-stream")
            if (body != null) {
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            if (code == 403) throw SecurityException("Kode pasangan salah atau sudah diganti di komputer")
            if (code !in 200..299) {
                val msg = conn.errorStream?.use { String(it.readBytes()) }.orEmpty()
                throw IOException("Server menolak ($code)${if (msg.isNotBlank()) ": $msg" else ""}")
            }
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}
