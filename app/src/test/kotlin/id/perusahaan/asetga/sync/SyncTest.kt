package id.perusahaan.asetga.sync

import app.cash.turbine.test
import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.data.file.BackupManager
import id.perusahaan.asetga.data.sync.DesktopSyncServer
import id.perusahaan.asetga.data.sync.RoomSyncDatabase
import id.perusahaan.asetga.di.AppContainer
import id.perusahaan.asetga.domain.model.AppResult
import id.perusahaan.asetga.domain.model.AssetFilter
import id.perusahaan.asetga.domain.model.AssetInput
import id.perusahaan.asetga.domain.model.Location
import id.perusahaan.asetga.domain.model.Role
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

/**
 * Sinkron dua arah lewat HTTP sungguhan: "pc" menjalankan server, "hp" sebagai klien (di Android
 * klien memakai kode yang sama: SyncEngine + SyncClient).
 */
class SyncTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var pc: AppContainer
    private lateinit var hp: AppContainer
    private lateinit var server: DesktopSyncServer
    private val reports = mutableListOf<SyncReport>()

    private fun <T> AppResult<T>.ok(): T = when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> throw AssertionError(message + " " + fieldErrors)
    }

    @Before
    fun setUp() = runBlocking {
        // Langkah pertama yang dianjurkan: kedua perangkat berangkat dari data yang sama (restore backup).
        val pcPaths = AppPaths(tmp.newFolder("pc"))
        pc = AppContainer(pcPaths)
        val admin = pc.users.createUser("admin", "Admin", Role.ADMIN, "Rahasia123!").ok()
        pc.session.login(admin)
        pc.masterData.saveLocation(Location("", "Kantor Pusat", null)).ok()
        val backup = File(tmp.root, "awal.gabak")
        pc.backup.backup(backup, "passphrase-uji").ok()

        val hpPaths = AppPaths(tmp.newFolder("hp"))
        AppContainer(hpPaths).use { c ->
            val prepared = c.backup.prepareRestore(backup, "passphrase-uji", firstRun = true).ok()
            c.close()
            BackupManager.applyRestore(hpPaths, prepared)
        }
        hp = AppContainer(hpPaths)
        hp.session.login(admin)
        server = DesktopSyncServer(pcPaths, pc.db, PairingInfo.newCode()) { reports += it }
    }

    @After
    fun tearDown() {
        server.close()
        pc.close()
        hp.close()
    }

    private fun client(code: String = server.code) = SyncClient(
        SyncEngine(RoomSyncDatabase(hp.db)), PhotoFiles(hp.paths.photoDir),
        DeviceInfo("hp-1", "HP Uji", "android"), PairingInfo("127.0.0.1", server.port, code, "PC"),
    )

    private suspend fun AppContainer.newAsset(code: String, name: String): String {
        val loc = masterData.observeLocations().first().first()
        val cat = masterData.observeCategories().first().first()
        return assets.save(
            AssetInput(code = code, qrCode = code, name = name, categoryId = cat.id, locationId = loc.id, acquisitionDate = LocalDate.of(2024, 3, 1), acquisitionCost = 1_000_000),
        ).ok().id
    }

    @Test
    fun twoWaySync_newRows_updates_deletes_photos() = runBlocking {
        val fromPc = pc.newAsset("PC-001", "Printer dari PC")
        val fromHp = hp.newAsset("HP-001", "Laptop dari HP")
        File(hp.paths.photoDir, "foto-hp.jpg").writeBytes(ByteArray(3000) { 7 })
        File(pc.paths.photoDir, "foto-pc.jpg").writeBytes(ByteArray(2000) { 9 })

        val r1 = client().sync()
        assertTrue(r1.conflicts.toString(), r1.conflicts.isEmpty())
        assertTrue(r1.received >= 1 && r1.sent >= 1)
        assertEquals(1, r1.photosReceived)
        assertEquals(1, r1.photosSent)
        assertEquals("Laptop dari HP", pc.assets.get(fromHp)?.name)
        assertEquals("Printer dari PC", hp.assets.get(fromPc)?.name)
        assertTrue(File(pc.paths.photoDir, "foto-hp.jpg").exists())
        assertTrue(File(hp.paths.photoDir, "foto-pc.jpg").exists())
        assertEquals(1, reports.size)

        // Ubah di kedua sisi: yang terakhir diubah menang.
        val a = pc.assets.get(fromPc)!!
        pc.assets.save(input(a).copy(name = "Printer (diubah di PC)")).ok()
        Thread.sleep(5)
        hp.assets.save(input(hp.assets.get(fromPc)!!).copy(name = "Printer (diubah di HP, lebih baru)")).ok()
        client().sync()
        assertEquals("Printer (diubah di HP, lebih baru)", pc.assets.get(fromPc)?.name)
        assertEquals("Printer (diubah di HP, lebih baru)", hp.assets.get(fromPc)?.name)

        // Hapus di PC → ikut terhapus di HP.
        pc.assets.delete(listOf(fromHp), "uji sinkron").ok()
        val r3 = client().sync()
        assertEquals(1, r3.deletedHere)
        assertNull(hp.assets.get(fromHp))

        // Sinkron lagi tanpa perubahan: tidak ada yang dikirim (kecuali audit log baru).
        val r4 = client().sync()
        assertEquals(0, r4.deletedHere + r4.deletedThere + r4.photosReceived + r4.photosSent)
        assertEquals(pc.assets.count(AssetFilter()).first(), hp.assets.count(AssetFilter()).first())
    }

    @Test
    fun uiFlows_refreshAfterSync() = runBlocking {
        hp.newAsset("HP-777", "Dari HP")
        pc.assets.count(AssetFilter()).test {
            assertEquals(0, awaitItem())
            client().sync()
            assertEquals(1, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun wrongCode_isRejected_andNothingChanges() = runBlocking {
        hp.newAsset("HP-002", "Rahasia")
        val err = runCatching { client(code = "SALAHSALAHSALAHSALAH").sync() }.exceptionOrNull()
        assertTrue(err is SecurityException)
        assertEquals(0, pc.assets.count(AssetFilter()).first())
    }

    @Test
    fun duplicateCode_isReportedAsConflict_notCrash() = runBlocking {
        pc.newAsset("SAMA-001", "Versi PC")
        hp.newAsset("SAMA-001", "Versi HP")
        val r = client().sync()
        assertFalse(r.conflicts.isEmpty())
        assertTrue(r.conflicts.first(), r.conflicts.any { "SAMA-001" in it })
    }

    @Test
    fun resetOnPc_doesNotWipePhone() = runBlocking {
        hp.newAsset("HP-003", "Tetap ada")
        client().sync()
        pc.reset.reset(id.perusahaan.asetga.data.file.ResetScope.OPERATIONAL).ok()
        client().sync()
        assertEquals(1, hp.assets.count(AssetFilter()).first())
        assertEquals(1, pc.assets.count(AssetFilter()).first()) // data diambil kembali dari HP
    }

    @Test
    fun pairingUri_roundTrip() {
        val p = PairingInfo("192.168.1.20", 8765, PairingInfo.newCode(), "PC Kantor GA")
        assertEquals(p, PairingInfo.parse(p.toUri()))
        assertNull(PairingInfo.parse("https://contoh.com"))
    }

    private fun input(a: id.perusahaan.asetga.domain.model.Asset) = AssetInput(
        id = a.id, code = a.code, qrCode = a.qrContent, name = a.name, categoryId = a.categoryId, locationId = a.locationId,
        acquisitionDate = a.acquisitionDate, acquisitionCost = a.acquisitionCost, condition = a.condition, status = a.status,
    )
}
