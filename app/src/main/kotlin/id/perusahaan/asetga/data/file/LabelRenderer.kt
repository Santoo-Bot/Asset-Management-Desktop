package id.perusahaan.asetga.data.file

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import java.io.File

/** [qr] = isi QR (kode QR khusus atau kode aset); dicetak sebagai simbol QR dan teks. */
data class LabelData(val code: String, val category: String, val qr: String = code)

/**
 * Label aset 50 × 20 mm (sama dengan aplikasi Android): simbol QR, teks kode QR, dan kategori.
 * - PDF (PDFBox): satu label per halaman 50 × 20 mm, QR digambar sebagai vektor → tajam di printer label.
 * - PNG/pratinjau (Java2D).
 */
object LabelRenderer {
    private const val MM = 72f / 25.4f
    const val LABEL_W_MM = 50
    const val LABEL_H_MM = 20
    private val CELL_W = LABEL_W_MM * MM
    private val CELL_H = LABEL_H_MM * MM
    private val PAD = 1.5f * MM

    fun qrMatrix(content: String): BitMatrix = QRCodeWriter().encode(
        content, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8"),
    )

    /** Persegi QR yang harus diisi, dalam satuan point (gabungan modul berurutan per baris). */
    private fun qrRects(content: String, left: Float, top: Float, size: Float): List<Rectangle2D.Float> {
        val m = qrMatrix(content)
        val module = size / m.width
        val out = ArrayList<Rectangle2D.Float>()
        for (y in 0 until m.height) {
            var x = 0
            while (x < m.width) {
                if (m[x, y]) {
                    val start = x
                    while (x < m.width && m[x, y]) x++
                    out += Rectangle2D.Float(left + start * module, top + y * module, (x - start) * module, module)
                } else {
                    x++
                }
            }
        }
        return out
    }

    private val qrSize get() = CELL_H - 2 * PAD
    private val textLeft get() = PAD + qrSize + 1.5f * MM
    private val textWidth get() = CELL_W - PAD - textLeft

    // ---------------- PDF ----------------

    fun pageCount(total: Int): Int = total

    fun writePdf(labels: List<LabelData>, out: File) {
        PDDocument().use { doc ->
            val bold = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)
            val regular = PDType1Font(Standard14Fonts.FontName.HELVETICA)
            labels.forEach { label ->
                val page = PDPage(PDRectangle(CELL_W, CELL_H))
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    // PDF: titik (0,0) di kiri bawah → balik sumbu Y.
                    cs.setNonStrokingColor(Color.BLACK)
                    qrRects(label.qr, PAD, PAD, qrSize).forEach { r -> cs.addRect(r.x, CELL_H - r.y - r.height, r.width, r.height) }
                    cs.fill()

                    var codeSize = 8f
                    while (codeSize > 4f && bold.getStringWidth(safe(label.qr)) / 1000 * codeSize > textWidth) codeSize -= 0.25f
                    val code = ellipsize(safe(label.qr), textWidth) { bold.getStringWidth(it) / 1000 * codeSize }
                    val catSize = 6.5f
                    val catLines = wrap(safe(label.category), textWidth, 2) { regular.getStringWidth(it) / 1000 * catSize }
                    val codeH = codeSize * 1.15f
                    val catH = catLines.size * catSize * 1.15f
                    val gap = 1.5f
                    var y = (CELL_H - (codeH + gap + catH)) / 2 // dari atas
                    cs.beginText()
                    cs.setFont(bold, codeSize)
                    cs.newLineAtOffset(textLeft, CELL_H - y - codeSize)
                    cs.showText(code)
                    cs.endText()
                    y += codeH + gap
                    cs.setNonStrokingColor(Color(60, 60, 60))
                    catLines.forEach { line ->
                        cs.beginText()
                        cs.setFont(regular, catSize)
                        cs.newLineAtOffset(textLeft, CELL_H - y - catSize)
                        cs.showText(line)
                        cs.endText()
                        y += catSize * 1.15f
                    }
                }
            }
            doc.save(out)
        }
    }

    /** Font standar PDF hanya mendukung WinAnsi; karakter lain diganti '?'. */
    private fun safe(text: String): String = text.map { c -> if (c.code in 32..126 || c.code in 160..255) c else '?' }.joinToString("")

    // ---------------- Gambar (pratinjau & PNG) ----------------

    fun renderPage(labels: List<LabelData>, page: Int, scale: Float): BufferedImage =
        renderSingle(labels.getOrElse(page) { labels.first() }, scale)

    /** [scale] 4 ≈ 288 dpi. */
    fun renderSingle(label: LabelData, scale: Float = 4f): BufferedImage {
        val img = BufferedImage((CELL_W * scale).toInt(), (CELL_H * scale).toInt(), BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = Color.WHITE
            g.fillRect(0, 0, img.width, img.height)
            g.scale(scale.toDouble(), scale.toDouble())
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
            g.color = Color.BLACK
            qrRects(label.qr, PAD, PAD, qrSize).forEach(g::fill)

            var codeFont = Font(Font.SANS_SERIF, Font.BOLD, 1).deriveFont(8f)
            while (codeFont.size2D > 4f && g.getFontMetrics(codeFont).stringWidth(label.qr) > textWidth) codeFont = codeFont.deriveFont(codeFont.size2D - 0.25f)
            val codeFm = g.getFontMetrics(codeFont)
            val code = ellipsize(label.qr, textWidth) { codeFm.getStringBounds(it, g).width.toFloat() }
            val catFont = Font(Font.SANS_SERIF, Font.PLAIN, 1).deriveFont(6.5f)
            val catFm = g.getFontMetrics(catFont)
            val catLines = wrap(label.category, textWidth, 2) { catFm.getStringBounds(it, g).width.toFloat() }
            val codeH = codeFm.ascent + codeFm.descent
            val catH = catLines.size * catFm.height
            val gap = 1.5f
            var y = (CELL_H - (codeH + gap + catH)) / 2
            g.font = codeFont
            g.drawString(code, textLeft, y + codeFm.ascent)
            y += codeH + gap
            g.font = catFont
            g.color = Color(60, 60, 60)
            catLines.forEach { line ->
                g.drawString(line, textLeft, y + catFm.ascent)
                y += catFm.height
            }
        } finally {
            g.dispose()
        }
        return img
    }

    // ---------------- Teks ----------------

    private fun ellipsize(text: String, width: Float, measure: (String) -> Float): String {
        if (measure(text) <= width) return text
        var t = text
        while (t.isNotEmpty() && measure("$t...") > width) t = t.dropLast(1)
        return "$t..."
    }

    private fun wrap(text: String, width: Float, maxLines: Int, measure: (String) -> Float): List<String> {
        val words = text.split(' ').filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = ""
        for (w in words) {
            val candidate = if (current.isEmpty()) w else "$current $w"
            if (measure(candidate) <= width || current.isEmpty()) current = candidate else { lines += current; current = w }
        }
        if (current.isNotEmpty()) lines += current
        if (lines.size <= maxLines) return lines.map { ellipsize(it, width, measure) }
        val kept = lines.take(maxLines).toMutableList()
        // Sisa teks yang tidak muat digabung ke baris terakhir lalu dipotong dengan "...".
        kept[maxLines - 1] = ellipsize(lines.drop(maxLines - 1).joinToString(" "), width, measure)
        return kept
    }
}
