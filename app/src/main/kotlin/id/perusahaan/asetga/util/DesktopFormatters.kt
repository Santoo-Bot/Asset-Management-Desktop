package id.perusahaan.asetga.util

/** Ukuran file ramah dibaca: 950 KB, 12,4 MB, 1,2 GB. */
fun Fmt.fileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024L * 1024 -> "${qty(bytes / 1024.0).substringBefore(',')} KB"
    bytes < 1024L * 1024 * 1024 -> "${qty(Math.round(bytes / 1024.0 / 1024.0 * 10) / 10.0)} MB"
    else -> "${qty(Math.round(bytes / 1024.0 / 1024.0 / 1024.0 * 100) / 100.0)} GB"
}
