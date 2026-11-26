package id.perusahaan.asetga.data.file

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.exif.ExifIFD0Directory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.File
import java.util.UUID
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Menyimpan foto aset/servis di folder data aplikasi (`<data>/photos`), sudah dikompres dengan aturan
 * yang sama seperti versi Android: sisi terpanjang maks. [MAX_SIDE] px, JPEG kualitas [QUALITY],
 * orientasi EXIF diterapkan. Path yang disimpan di database relatif ("photos/<uuid>.jpg") sehingga
 * file backup bisa dipertukarkan dengan HP.
 */
class PhotoStorage(private val paths: AppPaths) {
    private val photoDir: File get() = paths.photoDir.apply { mkdirs() }

    fun resolve(relativePath: String?): File? = relativePath?.let { File(paths.filesDir, it) }?.takeIf { it.exists() }

    /** Kompres gambar dari [source] (file di komputer) lalu simpan. Mengembalikan path relatif, atau null bila gagal. */
    suspend fun importCompressed(source: File): String? = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = ImageIO.read(source) ?: return@runCatching null
            val rotation = exifRotation(source)
            val output = transform(decoded, rotation)
            val name = "${UUID.randomUUID()}.jpg"
            writeJpeg(output, File(photoDir, name), QUALITY / 100f)
            "$DIR/$name"
        }.getOrNull()
    }

    fun delete(relativePath: String?) {
        relativePath?.let { File(paths.filesDir, it).delete() }
    }

    /** Hapus file foto yang tidak lagi dirujuk data mana pun. Mengembalikan jumlah file yang dihapus. */
    suspend fun deleteUnreferenced(referenced: Collection<String>): Int = withContext(Dispatchers.IO) {
        val keep = referenced.toHashSet()
        paths.photoDir.listFiles().orEmpty().count { file -> file.isFile && "$DIR/${file.name}" !in keep && file.delete() }
    }

    /** Jumlah & total ukuran foto (untuk ditampilkan di halaman Backup). */
    fun stats(): Pair<Int, Long> {
        val files = paths.photoDir.listFiles().orEmpty().filter { it.isFile }
        return files.size to files.sumOf { it.length() }
    }

    private fun exifRotation(file: File): Int = runCatching {
        val dir = ImageMetadataReader.readMetadata(file).getFirstDirectoryOfType(ExifIFD0Directory::class.java)
        when (dir?.getInt(ExifIFD0Directory.TAG_ORIENTATION)) {
            6 -> 90
            3 -> 180
            8 -> 270
            else -> 0
        }
    }.getOrDefault(0)

    /** Perkecil (bila perlu) dan putar sesuai EXIF; hasil selalu RGB (JPEG tidak mendukung alpha). */
    private fun transform(src: BufferedImage, rotation: Int): BufferedImage {
        val scale = minOf(1.0, MAX_SIDE.toDouble() / max(src.width, src.height))
        val w = (src.width * scale).roundToInt().coerceAtLeast(1)
        val h = (src.height * scale).roundToInt().coerceAtLeast(1)
        val swap = rotation == 90 || rotation == 270
        val out = BufferedImage(if (swap) h else w, if (swap) w else h, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.color = java.awt.Color.WHITE
            g.fillRect(0, 0, out.width, out.height)
            val t = AffineTransform()
            when (rotation) {
                90 -> { t.translate(h.toDouble(), 0.0); t.rotate(Math.toRadians(90.0)) }
                180 -> { t.translate(w.toDouble(), h.toDouble()); t.rotate(Math.toRadians(180.0)) }
                270 -> { t.translate(0.0, w.toDouble()); t.rotate(Math.toRadians(270.0)) }
            }
            t.scale(scale, scale)
            g.drawImage(src, t, null)
        } finally {
            g.dispose()
        }
        return out
    }

    private fun writeJpeg(image: BufferedImage, target: File, quality: Float) {
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        try {
            ImageIO.createImageOutputStream(target).use { out ->
                writer.output = out
                val param = writer.defaultWriteParam.apply {
                    compressionMode = ImageWriteParam.MODE_EXPLICIT
                    compressionQuality = quality
                }
                writer.write(null, IIOImage(image, null, null), param)
            }
        } finally {
            writer.dispose()
        }
    }

    companion object {
        const val DIR = "photos"
        const val MAX_SIDE = 1280
        const val QUALITY = 80
        val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "bmp", "gif")
    }
}
