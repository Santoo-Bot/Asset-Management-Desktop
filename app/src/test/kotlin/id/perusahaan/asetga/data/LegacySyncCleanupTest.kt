package id.perusahaan.asetga.data

import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.di.AppContainer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Database dari versi uji yang sempat memasang fitur sinkron Wi-Fi dibersihkan saat dibuka. */
class LegacySyncCleanupTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun syncTableAndTriggersAreRemovedOnOpen() = runBlocking {
        val paths = AppPaths(tmp.newFolder("data"))
        AppContainer(paths).use { c ->
            c.db.useWriterConnection { t ->
                t.usePrepared("CREATE TABLE sync_tombstones (tableName TEXT NOT NULL, rowId TEXT NOT NULL, deletedAt INTEGER NOT NULL, PRIMARY KEY(tableName, rowId))") { it.step() }
                t.usePrepared("CREATE TRIGGER sync_del_assets AFTER DELETE ON assets BEGIN INSERT INTO sync_tombstones VALUES ('assets', OLD.id, 0); END") { it.step() }
            }
        }
        AppContainer(paths).use { c ->
            val left = c.db.useReaderConnection { t ->
                t.usePrepared("SELECT COUNT(*) FROM sqlite_master WHERE name LIKE 'sync_%'") { st -> st.step(); st.getLong(0) }
            }
            assertEquals(0L, left)
        }
    }
}
