package id.perusahaan.asetga.data.local

import androidx.room.RoomDatabase
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Padanan `androidx.room.withTransaction` (khusus Android) untuk Room di desktop.
 * Semua panggilan DAO di dalam [block] memakai koneksi & transaksi yang sama.
 */
suspend fun <R> RoomDatabase.withTransaction(block: suspend () -> R): R =
    useWriterConnection { transactor -> transactor.immediateTransaction { block() } }

/** Jalankan SQL dengan argumen terikat (pengganti SupportSQLiteDatabase.execSQL(sql, args)). */
fun SQLiteConnection.exec(sql: String, args: Array<out Any?> = emptyArray()) {
    if (args.isEmpty()) {
        execSQL(sql)
        return
    }
    prepare(sql).use { st ->
        args.forEachIndexed { i, a ->
            val idx = i + 1
            when (a) {
                null -> st.bindNull(idx)
                is String -> st.bindText(idx, a)
                is Int -> st.bindLong(idx, a.toLong())
                is Long -> st.bindLong(idx, a)
                is Boolean -> st.bindBoolean(idx, a)
                is Double -> st.bindDouble(idx, a)
                is Float -> st.bindDouble(idx, a.toDouble())
                is ByteArray -> st.bindBlob(idx, a)
                else -> st.bindText(idx, a.toString())
            }
        }
        st.step()
    }
}

/** True bila [table] punya kolom [column]. */
fun SQLiteConnection.hasColumn(table: String, column: String): Boolean =
    prepare("PRAGMA table_info(`$table`)").use { st ->
        val nameIdx = st.getColumnNames().indexOf("name")
        var found = false
        while (st.step()) if (st.getText(nameIdx) == column) found = true
        found
    }
