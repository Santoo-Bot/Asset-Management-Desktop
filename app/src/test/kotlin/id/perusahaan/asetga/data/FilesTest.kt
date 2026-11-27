package id.perusahaan.asetga.data

import id.perusahaan.asetga.data.file.AppPaths
import id.perusahaan.asetga.data.file.ExportFormat
import id.perusahaan.asetga.data.file.ExportKind
import id.perusahaan.asetga.data.file.LabelData
import id.perusahaan.asetga.data.file.LabelRenderer
import id.perusahaan.asetga.di.AppContainer
import id.perusahaan.asetga.domain.excel.XlsxReader
import id.perusahaan.asetga.domain.model.AppResult
import id.perusahaan.asetga.domain.model.AssetInput
import id.perusahaan.asetga.domain.model.Location
import id.perusahaan.asetga.domain.model.Role
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.Loader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import kotlin.math.abs

class FilesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun <T> AppResult<T>.ok(): T = when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> throw AssertionError(message + " " + fieldErrors)
    }

    @Test
    fun labelPdf_hasOnePagePerLabel_sized50x20mm() {
        val out = File(tmp.root, "label.pdf")
        LabelRenderer.writePdf(listOf(LabelData("IT-2024-001", "Elektronik & IT"), LabelData("FUR-2020-010", "Furnitur", "QR-STIKER-7")), out)
        Loader.loadPDF(out).use { doc ->
            assertEquals(2, doc.numberOfPages)
            val box = doc.getPage(0).mediaBox
            assertTrue(abs(box.width - 50 * 72 / 25.4f) < 0.5f)
            assertTrue(abs(box.height - 20 * 72 / 25.4f) < 0.5f)
        }
        val png = LabelRenderer.renderSingle(LabelData("IT-2024-001", "Elektronik & IT"))
        assertTrue(png.width > png.height)
    }

    @Test
    fun exportAssets_thenTemplateImport_roundTrip() = runBlocking {
        AppContainer(AppPaths(tmp.newFolder("data"))).use { c ->
            c.session.login(c.users.createUser("admin", "Admin", Role.ADMIN, "Rahasia123!").ok())
            val loc = c.masterData.saveLocation(Location("", "Kantor Pusat", null)).ok()
            val cat = c.masterData.observeCategories().first().first()
            c.assets.save(
                AssetInput(code = "IT-2024-001", qrCode = "IT-2024-001", name = "Laptop Uji", categoryId = cat.id, locationId = loc.id, acquisitionDate = LocalDate.of(2024, 1, 5), acquisitionCost = 15_000_000),
            ).ok()

            val xlsx = c.exportImport.export(ExportKind.entries.first(), ExportFormat.XLSX)
            assertTrue(xlsx.length() > 0)
            val sheet = xlsx.inputStream().use { XlsxReader.readFirstSheet(it) }
            assertTrue(sheet.any { row -> row.any { it.contains("Laptop Uji") } })

            val template = c.exportImport.importTemplate()
            val preview = c.exportImport.preview(template)
            assertEquals(null, preview.headerError)
        }
    }
}
