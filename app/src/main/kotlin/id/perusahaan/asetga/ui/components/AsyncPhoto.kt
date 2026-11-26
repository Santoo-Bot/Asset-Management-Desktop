package id.perusahaan.asetga.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max

/**
 * Pemuat foto ringan untuk desktop (pengganti Coil). Dirancang untuk ribuan foto:
 * - foto didekode dengan subsampling sesuai ukuran tampilan (thumbnail tidak memuat gambar penuh),
 * - hasilnya disimpan di cache LRU berbatas memori,
 * - jumlah dekode paralel dibatasi agar daftar panjang tetap lancar saat di-scroll.
 */
object PhotoCache {
    private const val MAX_BYTES = 192L * 1024 * 1024
    private val decodeLimit = Semaphore(4)
    private var usedBytes = 0L
    private val cache = object : LinkedHashMap<String, ImageBitmap>(256, 0.75f, true) {}

    private fun key(file: File, maxSide: Int) = "${file.absolutePath}|${file.lastModified()}|$maxSide"

    fun peek(file: File, maxSide: Int): ImageBitmap? = synchronized(cache) { cache[key(file, maxSide)] }

    suspend fun load(file: File, maxSide: Int): ImageBitmap? {
        peek(file, maxSide)?.let { return it }
        return decodeLimit.withPermit {
            withContext(Dispatchers.IO) {
                peek(file, maxSide) ?: decode(file, maxSide)?.also { put(key(file, maxSide), it) }
            }
        }
    }

    fun clear() = synchronized(cache) {
        cache.clear()
        usedBytes = 0
    }

    private fun put(key: String, bmp: ImageBitmap) = synchronized(cache) {
        cache.put(key, bmp)?.let { usedBytes -= it.bytes() }
        usedBytes += bmp.bytes()
        val it = cache.entries.iterator()
        while (usedBytes > MAX_BYTES && it.hasNext()) {
            val e = it.next()
            usedBytes -= e.value.bytes()
            it.remove()
        }
    }

    private fun ImageBitmap.bytes(): Long = width.toLong() * height * 4

    private fun decode(file: File, maxSide: Int): ImageBitmap? = runCatching {
        ImageIO.createImageInputStream(file).use { input ->
            val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: return null
            try {
                reader.input = input
                val w = reader.getWidth(0)
                val h = reader.getHeight(0)
                // Subsampling: hanya baca sebagian piksel bila gambar jauh lebih besar dari tampilan.
                var step = 1
                while (max(w, h) / (step * 2) >= maxSide) step *= 2
                val param = reader.defaultReadParam.apply { if (step > 1) setSourceSubsampling(step, step, 0, 0) }
                val img = reader.read(0, param)
                scaleDown(img, maxSide).toComposeImageBitmap()
            } finally {
                reader.dispose()
            }
        }
    }.getOrNull()

    private fun scaleDown(img: BufferedImage, maxSide: Int): BufferedImage {
        val longest = max(img.width, img.height)
        if (longest <= maxSide) return img
        val scale = maxSide.toDouble() / longest
        val w = (img.width * scale).toInt().coerceAtLeast(1)
        val h = (img.height * scale).toInt().coerceAtLeast(1)
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(img, 0, 0, w, h, null)
        g.dispose()
        return out
    }
}

/** Tampilkan foto dari [file]. [maxSide] = resolusi maksimal yang didekode (px). */
@Composable
fun AsyncPhoto(
    file: File?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxSide: Int = 256,
    contentScale: ContentScale = ContentScale.Crop,
) {
    if (file == null) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
        return
    }
    var bitmap by remember(file, maxSide) { mutableStateOf(PhotoCache.peek(file, maxSide)) }
    var failed by remember(file, maxSide) { mutableStateOf(false) }
    LaunchedEffect(file, maxSide) {
        if (bitmap == null) {
            bitmap = PhotoCache.load(file, maxSide)
            failed = bitmap == null
        }
    }
    val b = bitmap
    if (b != null) {
        Image(b, contentDescription, modifier, contentScale = contentScale)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            if (failed) Icon(Icons.Outlined.BrokenImage, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
