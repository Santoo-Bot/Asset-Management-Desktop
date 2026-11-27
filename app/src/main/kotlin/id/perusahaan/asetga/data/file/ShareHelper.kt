package id.perusahaan.asetga.data.file

import org.apache.pdfbox.Loader
import org.apache.pdfbox.printing.PDFPageable
import java.awt.print.PrinterJob
import java.io.File
import javax.swing.JFileChooser

/**
 * Padanan desktop untuk ShareHelper Android.
 * - "Bagikan" → dialog Simpan sebagai (satu file) atau pilih folder (banyak file).
 * - "Cetak" → dialog printer Windows.
 */
object ShareHelper {
    /** Pesan hasil (mis. "Disimpan ke …") ditampilkan lewat snackbar oleh layar utama. */
    @Volatile var onMessage: (String) -> Unit = {}

    /** Folder sementara untuk file hasil export sebelum disimpan pengguna. */
    fun sharedDir(paths: AppPaths): File = File(paths.tempDir, "shared").apply { mkdirs() }

    fun share(files: List<File>, @Suppress("UNUSED_PARAMETER") mimeType: String = "", title: String = "Simpan file") {
        if (files.isEmpty()) return
        runCatching {
            if (files.size == 1) {
                val f = files.first()
                val target = id.perusahaan.asetga.ui.components.FileDialogs.saveFile(title, f.name, f.extension) ?: return
                f.copyTo(target, overwrite = true)
                onMessage("Disimpan: ${target.absolutePath}")
            } else {
                val chooser = JFileChooser().apply {
                    dialogTitle = "$title: pilih folder tujuan (${files.size} file)"
                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                }
                if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return
                val dir = chooser.selectedFile
                files.forEach { it.copyTo(File(dir, it.name), overwrite = true) }
                onMessage("${files.size} file disimpan ke ${dir.absolutePath}")
            }
        }.onFailure { onMessage("Gagal menyimpan: ${it.message}") }
    }

    /** Cetak PDF lewat dialog printer sistem; ukuran halaman mengikuti PDF (mis. label 50 × 20 mm). */
    fun printPdf(pdf: File, jobName: String) {
        val job = PrinterJob.getPrinterJob()
        job.jobName = jobName
        val doc = Loader.loadPDF(pdf)
        try {
            job.setPageable(PDFPageable(doc))
            if (job.printDialog()) {
                job.print()
                onMessage("Dikirim ke printer")
            }
        } catch (e: Exception) {
            onMessage("Gagal mencetak: ${e.message}")
        } finally {
            doc.close()
        }
    }
}
