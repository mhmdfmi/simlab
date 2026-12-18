package com.example.report

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemReportSignatory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.report.builders.InventoryReportBuilder
import com.example.report.builders.InventoryReportInput
import com.example.report.shared.Orientation
import com.example.report.shared.ReportBlock
import com.example.report.shared.RowStyle
import com.example.report.shared.SignerResolver
import com.example.report.shared.TableRow
import com.example.report.shared.defaultSignerOptions

class InventoryReportBuilderTest {

    private val generalInfo = SystemGeneralInfo(
        schoolName = "SMK Muhammadiyah 2 Cileungsi",
        npsn = "20231420",
        schoolAddress = "Jl. Anggrek",
        schoolPhone = "021-8230000",
        schoolEmail = "info@smk.sch.id",
        city = "Cileungsi, Kab. Bogor",
        academicYear = "2026/2027",
        semester = "Ganjil"
    )

    private val lab = Lab(
        id = "TKJ2",
        code = "TKJ2",
        name = "Lab TKJ 2",
        majorId = "tkj",
        majorCode = "TKJ",
        location = "Gedung A Lt. 2",
        picUserId = "uid1",
        picName = "Pengelola TKJ"
    )

    private fun asset(
        code: String,
        cat: String,
        name: String,
        brand: String = "",
        model: String = "",
        total: Int,
        good: Int = 0,
        minor: Int = 0,
        heavy: Int = 0,
        lost: Int = 0,
        condition: String = AssetCondition.GOOD.code,
        status: String = AssetStatus.AVAILABLE.code,
        notes: String = "",
        dummy: Boolean = false
    ) = Asset(
        id = code,
        labId = "TKJ2",
        categoryName = cat,
        code = code,
        name = name,
        brand = brand,
        model = model,
        condition = condition,
        status = status,
        totalStock = total,
        goodCount = good,
        minorDamageCount = minor,
        heavyDamageCount = heavy,
        lostCount = lost,
        notes = notes,
        isDummyData = dummy
    )

    private fun extractRowTexts(row: TableRow): List<String> =
        row.cells.map { cell -> cell.paragraphs.joinToString("\n") { p -> p.spans.joinToString("") { it.text } } }

    @Test
    fun `flattens active assets into one row per item with separated name brand model, excludes DISPOSED and dummy, and calculates recap`() {
        val assets = listOf(
            // PC: 7 + 26 + 9 + 1 = 43
            asset("AST-001", "Hardware", "PC", "DELL", total = 7, good = 2, heavy = 5, notes = "Untuk praktek siswa"),
            asset("AST-002", "Hardware", "PC", "E-Case", total = 26, good = 9, heavy = 17, notes = "Untuk praktek siswa"),
            asset("AST-003", "Hardware", "PC", "Alcatroz", total = 9, good = 7, heavy = 2, notes = "Untuk praktek siswa"),
            asset("AST-004", "Hardware", "PC", "Imperion", "Acropolis", total = 1, good = 1, notes = "Untuk praktek siswa"),
            // Monitor: 25 + 11 + 3 + 12 + 13 + 4 + 3 + 1 = 72
            asset("AST-005", "Hardware", "Monitor", "Viewsonic", total = 25, good = 14, heavy = 11),
            asset("AST-006", "Hardware", "Monitor", "LG", total = 11, good = 11),
            asset("AST-007", "Hardware", "Monitor", "Acer", total = 3, good = 3),
            asset("AST-008", "Hardware", "Monitor", "Samsung", total = 12, heavy = 12),
            asset("AST-009", "Hardware", "Monitor", "Nathan", total = 13, heavy = 13),
            asset("AST-010", "Hardware", "Monitor", "DELL", total = 4, heavy = 4),
            asset("AST-011", "Hardware", "Monitor", "GTC", total = 3, heavy = 3),
            asset("AST-012", "Hardware", "Monitor", "Lenovo", total = 1, heavy = 1),
            // Legacy asset without detailed breakdown or brand/model (uses "-" fallback and effectiveGoodCount=5)
            asset("AST-020", "Peralatan", "Obeng", brand = "", model = "", total = 5, good = 0, minor = 0, heavy = 0, lost = 0, condition = AssetCondition.GOOD.code),
            // Should be excluded: DISPOSED & dummy
            asset("AST-098", "Hardware", "Printer", "Epson", total = 2, good = 2, status = AssetStatus.DISPOSED.code),
            asset("AST-099", "Hardware", "Scanner", "Canon", total = 3, good = 3, dummy = true)
        )

        val resolved = SignerResolver.resolveForInventory(lab, SystemReportSignatory(), defaultSignerOptions(), emptyMap())
        val doc = InventoryReportBuilder.build(
            InventoryReportInput(
                generalInfo = generalInfo,
                lab = lab,
                majorName = "Teknik Komputer dan Jaringan",
                assets = assets,
                resolvedSigners = resolved,
                printedAtMs = 1797044700000L,
                printedByName = "Admin"
            )
        )

        assertEquals(Orientation.LANDSCAPE, doc.orientation)
        val tables = doc.blocks.filterIsInstance<ReportBlock.TableBlock>()
        val assetTable = tables[0]
        val recapTable = tables[1]

        // 11 flat columns: No, Kode Aset, Nama Barang, Merek, Model, Jumlah, Baik, Rusak Ringan, Rusak Berat, Hilang, Keterangan
        assertEquals(11, assetTable.colWidthsCm.size)
        assertEquals(
            listOf("No", "Kode Aset", "Nama Barang", "Merek", "Model", "Jumlah", "Kondisi", "Keterangan"),
            extractRowTexts(assetTable.headerRows[0])
        )
        assertEquals(
            listOf("Baik", "Rusak\nRingan", "Rusak\nBerat", "Hilang"),
            extractRowTexts(assetTable.headerRows[1])
        )

        // Disposed / dummy must not appear
        val allAssetStrings = assetTable.dataRows.flatMap { extractRowTexts(it) }
        assertFalse(allAssetStrings.any { it.contains("AST-098") || it.contains("AST-099") || it.contains("Printer") || it.contains("Scanner") })

        // Category order A-Z: Hardware before Peralatan
        val banners = assetTable.dataRows.filter { it.style == RowStyle.BANNER }.map { extractRowTexts(it).first() }
        assertEquals(listOf("HARDWARE", "PERALATAN"), banners)

        // No grouped parent rows in flattened table
        assertTrue(assetTable.dataRows.none { it.style == RowStyle.PARENT })
        val normalRows = assetTable.dataRows.filter { it.style == RowStyle.NORMAL }.map(::extractRowTexts)
        // 8 Monitor + 4 PC + 1 Obeng = 13 active asset rows
        assertEquals(13, normalRows.size)

        // Hardware rows: 8 Monitors sorted by brand (Acer..Viewsonic), then 4 PCs sorted by brand (Alcatroz..Imperion)
        val monitorRows = normalRows.subList(0, 8)
        assertTrue(monitorRows.all { it[2] == "Monitor" })
        assertEquals(listOf("Acer", "DELL", "GTC", "Lenovo", "LG", "Nathan", "Samsung", "Viewsonic"), monitorRows.map { it[3] })
        assertEquals("AST-007", monitorRows[0][1])
        assertEquals("3", monitorRows[0][5]) // Jumlah
        assertEquals("3", monitorRows[0][6]) // Baik

        val pcRows = normalRows.subList(8, 12)
        assertTrue(pcRows.all { it[2] == "PC" })
        assertEquals(listOf("Alcatroz", "DELL", "E-Case", "Imperion"), pcRows.map { it[3] })
        assertEquals("Acropolis", pcRows[3][4]) // Separated Model column
        assertEquals("Untuk praktek siswa", pcRows[3][10]) // Keterangan

        // Single asset without brand & model & breakdown -> Obeng row, Merek="-", Model="-", Jumlah=5, Baik=5
        val obengRow = normalRows[12]
        assertEquals("1.", obengRow[0])
        assertEquals("AST-020", obengRow[1])
        assertEquals("Obeng", obengRow[2])
        assertEquals("-", obengRow[3])
        assertEquals("-", obengRow[4])
        assertEquals("5", obengRow[5])
        assertEquals("5", obengRow[6])
        assertEquals("-", obengRow[7])

        // Recap table: Hardware (2 kinds, 115 units, 47 usable) + Peralatan (1 kind, 5 units, 5 usable) + TOTAL (3 kinds, 120 units, 52 usable -> 43,3%)
        val totalRecap = extractRowTexts(recapTable.dataRows.last())
        assertEquals("TOTAL", totalRecap[0])
        assertEquals("3", totalRecap[1])
        assertEquals("120", totalRecap[2])
        assertEquals("52 (43,3%)", totalRecap[7])
    }

    @Test
    fun `BHP status colors and workstation natural order are accurate`() {
        val consumables = listOf(
            ConsumableItem(code = "BHP-1", name = "Konektor", category = "Jaringan", unit = "pack", currentStock = 5, minStock = 5), // Menipis
            ConsumableItem(code = "BHP-2", name = "Pasta", category = "PC", unit = "tube", currentStock = 0, minStock = 3), // Habis
            ConsumableItem(code = "BHP-3", name = "Baterai", category = "Uji", unit = "pcs", currentStock = 6, minStock = 4) // Aman
        )
        val units = listOf(
            WorkstationUnit(assetName = "PC", assetCode = "AST-001", unitLabel = "PC-10", serialNumber = "SN10"),
            WorkstationUnit(assetName = "PC", assetCode = "AST-001", unitLabel = "PC-2", serialNumber = "SN2")
        )

        val doc = InventoryReportBuilder.build(
            InventoryReportInput(
                generalInfo = generalInfo,
                lab = lab,
                majorName = "TKJ",
                assets = emptyList(),
                consumables = consumables,
                workstations = units,
                includeConsumables = true,
                includeWorkstations = true,
                printedAtMs = 1797044700000L,
                printedByName = "Admin"
            )
        )

        val tables = doc.blocks.filterIsInstance<ReportBlock.TableBlock>()
        // tables[0]=assets, tables[1]=recap, tables[2]=BHP, tables[3]=workstations
        assertEquals(4, tables.size)

        val bhpRows = tables[2].dataRows.map(::extractRowTexts)
        // Sorted A-Z: Baterai (Aman), Konektor (Menipis), Pasta (Habis)
        assertEquals(listOf("Baterai", "Konektor", "Pasta"), bhpRows.map { it[2] })
        assertEquals(listOf("Aman", "Menipis", "Habis"), bhpRows.map { it[7] })

        val wsRows = tables[3].dataRows.map(::extractRowTexts)
        assertEquals(listOf("PC-2", "PC-10"), wsRows.map { it[1] })
    }
}
