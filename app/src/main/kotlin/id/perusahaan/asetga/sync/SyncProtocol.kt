package id.perusahaan.asetga.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/*
 * Protokol sinkron (HTTP di jaringan lokal, isi terenkripsi AES-256-GCM dengan kunci dari kode pasangan):
 *
 *   1. POST /sync/exchange   klien kirim manifest; server balas baris & penghapusan untuk klien,
 *                            daftar baris/penghapusan/foto yang server butuhkan, dan foto yang ditawarkan.
 *   2. POST /sync/push       klien kirim baris & penghapusan yang diminta server.
 *   3. GET  /sync/photo/{n}  klien unduh foto yang belum dimiliki.
 *      PUT  /sync/photo/{n}  klien unggah foto yang belum dimiliki server.
 */

const val SYNC_PROTOCOL_VERSION = 1
const val SYNC_DEFAULT_PORT = 8765

val SyncJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Serializable
data class DeviceInfo(val id: String, val name: String, val platform: String, val protocol: Int = SYNC_PROTOCOL_VERSION)

@Serializable
data class ManifestDto(
    val rows: Map<String, Map<String, Long>>,
    val tombstones: Map<String, Map<String, Long>>,
    val photos: List<String>,
) {
    fun toManifest() = Manifest(rows, tombstones, photos.toSet())

    companion object {
        fun of(m: Manifest) = ManifestDto(m.rows, m.tombstones, m.photos.sorted())
    }
}

@Serializable
data class ExchangeRequest(val device: DeviceInfo, val manifest: ManifestDto)

@Serializable
data class ExchangeResponse(
    val device: DeviceInfo,
    /** Baris untuk diterapkan klien. */
    val rows: Map<String, List<JsonObject>>,
    val tombstones: Map<String, Map<String, Long>>,
    /** Id baris yang server minta dari klien. */
    val wantRows: Map<String, List<String>>,
    val wantTombstones: Map<String, List<String>>,
    /** Foto yang dimiliki server tetapi belum ada di klien. */
    val photosOffered: List<String>,
    /** Foto yang dimiliki klien tetapi belum ada di server. */
    val photosWanted: List<String>,
)

@Serializable
data class PushRequest(
    val device: DeviceInfo,
    val rows: Map<String, List<JsonObject>>,
    val tombstones: Map<String, Map<String, Long>>,
)

@Serializable
data class PushResponse(val applied: Int, val deleted: Int, val conflicts: List<String>)

/** Hasil satu kali sinkron, dari sudut pandang perangkat yang menjalankannya. */
data class SyncReport(
    val peer: String,
    val received: Int,
    val sent: Int,
    val deletedHere: Int,
    val deletedThere: Int,
    val photosReceived: Int,
    val photosSent: Int,
    val conflicts: List<String>,
) {
    val summary: String
        get() = "$received perubahan diterima, $sent dikirim" +
            (if (deletedHere + deletedThere > 0) ", ${deletedHere + deletedThere} penghapusan" else "") +
            (if (photosReceived + photosSent > 0) ", foto: $photosReceived diterima / $photosSent dikirim" else "") +
            (if (conflicts.isNotEmpty()) ", ${conflicts.size} bentrok dilewati" else "")
}

// ---------------- Konversi baris ----------------

fun Row.toJson(): JsonObject = JsonObject(mapValues { (_, v) ->
    when (v) {
        null -> JsonNull
        is Number -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(if (v) 1 else 0)
        else -> JsonPrimitive(v.toString())
    }
})

fun JsonObject.toRow(): Row = mapValues { (_, e) -> e.toValue() }

private fun JsonElement.toValue(): Any? = when {
    this is JsonNull -> null
    this is JsonPrimitive && isString -> content
    this is JsonPrimitive -> longOrNull ?: doubleOrNull ?: content
    else -> toString()
}

// ---------------- Alamat pasangan (isi QR) ----------------

/** Isi QR di layar komputer: asetga-sync://host:port?k=KODE&n=NamaKomputer */
data class PairingInfo(val host: String, val port: Int, val code: String, val name: String) {
    fun toUri(): String = "asetga-sync://$host:$port?k=$code&n=${URLEncoder.encode(name, "UTF-8")}"

    companion object {
        fun parse(text: String): PairingInfo? = runCatching {
            val uri = URI(text.trim())
            if (uri.scheme != "asetga-sync") return null
            val q = uri.rawQuery.orEmpty().split('&').mapNotNull {
                val i = it.indexOf('='); if (i < 0) null else it.substring(0, i) to URLDecoder.decode(it.substring(i + 1), "UTF-8")
            }.toMap()
            PairingInfo(uri.host, if (uri.port > 0) uri.port else SYNC_DEFAULT_PORT, q["k"] ?: return null, q["n"] ?: uri.host)
        }.getOrNull()

        /** Kode acak 20 karakter (100 bit), tanpa huruf yang mudah tertukar. */
        fun newCode(random: SecureRandom = SecureRandom()): String {
            val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            return (1..20).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        }

        /** Tampilan kode untuk diketik manual: XXXX-XXXX-XXXX-XXXX-XXXX. */
        fun formatCode(code: String) = code.chunked(4).joinToString("-")
        fun normalizeCode(text: String) = text.uppercase().filter { it.isLetterOrDigit() }
    }
}

// ---------------- Enkripsi isi pesan ----------------

/** AES-256-GCM dengan kunci SHA-256 dari kode pasangan. Kode salah → dekripsi gagal (ditolak). */
class SyncCrypto(code: String) {
    private val key = SecretKeySpec(
        MessageDigest.getInstance("SHA-256").digest("asetga-sync-v1|${PairingInfo.normalizeCode(code)}".toByteArray()),
        "AES",
    )
    private val random = SecureRandom()

    fun encrypt(plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also(random::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        return iv + c.doFinal(plain)
    }

    fun decrypt(data: ByteArray): ByteArray {
        if (data.size < 28) throw SecurityException("Pesan tidak valid")
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
        }
        return try {
            c.doFinal(data, 12, data.size - 12)
        } catch (e: Exception) {
            throw SecurityException("Kode pasangan salah")
        }
    }
}
