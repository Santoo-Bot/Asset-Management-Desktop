package id.perusahaan.asetga.data.file

import java.io.File
import java.io.PrintWriter
import java.time.LocalDateTime

/** Mencatat galat tak tertangani ke `<data>/logs/crash.log` agar mudah dilaporkan. */
object CrashLog {
    private var file: File? = null

    fun install(paths: AppPaths) {
        file = File(paths.logDir, "crash.log")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            write(e, "thread ${t.name}")
            previous?.uncaughtException(t, e)
        }
    }

    fun write(e: Throwable, context: String = "") {
        val f = file ?: return
        runCatching {
            f.parentFile?.mkdirs()
            // Batasi ukuran log (maks ~1 MB).
            if (f.length() > 1_000_000) f.delete()
            PrintWriter(java.io.FileWriter(f, true)).use { w ->
                w.println("=== ${LocalDateTime.now()} $context")
                e.printStackTrace(w)
            }
        }
    }
}
