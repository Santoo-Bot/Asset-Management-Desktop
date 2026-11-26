package id.perusahaan.asetga.ui.components

import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * Dialog Buka/Simpan file bawaan sistem operasi (di Windows memakai dialog Explorer asli).
 * Harus dipanggil dari thread UI (handler klik Compose sudah berjalan di sana).
 */
object FileDialogs {
    private val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")

    fun openFile(title: String, extensions: Set<String>, multiple: Boolean = false): List<File> {
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
            isMultipleMode = multiple
            setFilenameFilter { _, name -> extensions.isEmpty() || name.substringAfterLast('.', "").lowercase() in extensions }
            // Filter di Windows bekerja lewat pola nama file.
            if (isWindows && extensions.isNotEmpty()) file = extensions.joinToString(";") { "*.$it" }
            isVisible = true
        }
        return dialog.files.orEmpty().toList().filter { it.isFile }
    }

    fun saveFile(title: String, suggestedName: String, extension: String): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE).apply {
            file = suggestedName
            isVisible = true
        }
        val dir = dialog.directory ?: return null
        val name = dialog.file ?: return null
        val withExt = if (name.lowercase().endsWith(".$extension")) name else "$name.$extension"
        return File(dir, withExt)
    }

    /** Buka folder di Explorer/Finder. */
    fun reveal(dir: File) {
        runCatching {
            dir.mkdirs()
            if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(dir)
        }
    }
}
