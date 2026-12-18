package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.booking.BookingStatus
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.DamageSeverity
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.booking.LabBooking
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.util.ExcelExportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `read string from context verifies app identity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("SIMLAB", appName)
    }

    @Test
    fun `creator web role permissions validation`() {
        val creator1 = UserProfile(
            id = "uid-1",
            email = "muhamadfahmi3240@gmail.com",
            name = "Fahmi",
            role = UserRole.CREATOR_WEB.code,
            isSystemOwner = true
        )
        val creator2 = UserProfile(
            id = "uid-2",
            email = "who.am.i1636@gmail.com",
            name = "WhoAmI",
            role = UserRole.CREATOR_WEB.code,
            isSystemOwner = true
        )
        val staff = UserProfile(
            id = "uid-3",
            email = "staf@smkm2.sch.id",
            name = "Staf Lab",
            role = UserRole.STAF_LAB.code,
            isSystemOwner = false
        )

        assertTrue("Superadmin 1 must have room management privileges", creator1.canManageRooms)
        assertTrue("Superadmin 1 must have user management privileges", creator1.canManageUsers)
        assertTrue("Superadmin 1 is recognized as system owner", creator1.isSystemOwner)

        assertTrue("Superadmin 2 must have room management privileges", creator2.canManageRooms)
        assertTrue("Superadmin 2 must have user management privileges", creator2.canManageUsers)
        assertTrue("Superadmin 2 is recognized as system owner", creator2.isSystemOwner)

        assertFalse("Staff cannot manage master rooms", staff.canManageRooms)
        assertFalse("Staff cannot manage users", staff.canManageUsers)
        assertFalse("Staff is not system owner", staff.isSystemOwner)
    }

    @Test
    fun `asset condition and status mapping validation`() {
        val asset = Asset(
            code = "PC-TKJ1-01",
            name = "PC Client Core i5",
            condition = AssetCondition.GOOD.code,
            status = AssetStatus.AVAILABLE.code,
            totalStock = 10,
            availableStock = 8
        )
        assertEquals(AssetCondition.GOOD, asset.assetCondition)
        assertEquals(AssetStatus.AVAILABLE, asset.assetStatus)
        assertEquals("Baik", asset.assetCondition.displayName)
        assertEquals("Tersedia", asset.assetStatus.displayName)
    }

    @Test
    fun `booking status mapping validation`() {
        val bookingPending = LabBooking(status = BookingStatus.PENDING.code)
        val bookingApproved = LabBooking(status = BookingStatus.APPROVED.code)
        val bookingCompleted = LabBooking(status = BookingStatus.COMPLETED.code)
        val bookingRejected = LabBooking(status = BookingStatus.REJECTED.code)

        assertEquals(BookingStatus.PENDING, bookingPending.bookingStatus)
        assertEquals(BookingStatus.APPROVED, bookingApproved.bookingStatus)
        assertEquals(BookingStatus.COMPLETED, bookingCompleted.bookingStatus)
        assertEquals(BookingStatus.REJECTED, bookingRejected.bookingStatus)
    }

    @Test
    fun `excel export helper generates UTF-8 BOM and school header`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleAssets = listOf(
            Asset(
                code = "RTR-01",
                name = "MikroTik RB750r2",
                brand = "MikroTik",
                model = "hEX lite",
                labId = "TKJ1",
                condition = AssetCondition.GOOD.code,
                status = AssetStatus.AVAILABLE.code,
                totalStock = 12,
                availableStock = 10
            )
        )

        val result = ExcelExportHelper.exportInventory(
            context = context,
            assets = sampleAssets,
            labFilter = "TKJ1",
            actorName = "Tester Unit"
        )

        assertTrue("Export must succeed", result.isSuccess)
        val file = result.getOrNull()
        assertNotNull(file)
        assertTrue("File must exist", file!!.exists())

        // Validate genuine OOXML .xlsx ZIP archive ("PK" signature) and XML sheet contents
        FileInputStream(file).use { stream ->
            val header = ByteArray(2)
            val bytesRead = stream.read(header)
            assertEquals(2, bytesRead)
            assertEquals('P'.code.toByte(), header[0])
            assertEquals('K'.code.toByte(), header[1])
        }

        val sheetXml = java.util.zip.ZipFile(file).use { zip ->
            val entry = zip.getEntry("xl/worksheets/sheet1.xml")
            assertNotNull("xl/worksheets/sheet1.xml must exist inside xlsx", entry)
            zip.getInputStream(entry).bufferedReader().use { it.readText() }
        }
        assertTrue(sheetXml.contains("SMK MUHAMMADIYAH 2 CILEUNGSI"))
        assertTrue(sheetXml.contains("SISTEM INFORMASI MANAJEMEN LABORATORIUM TERPADU (SIMLAB)"))
        assertTrue(sheetXml.contains("MikroTik RB750r2"))
        assertTrue(sheetXml.contains("RTR-01"))
    }

    @Test
    fun `v29 non permanent creator web scoping and category export metadata`() {
        val nonPermCreator = UserProfile(
            id = "uid-np",
            email = "admin.lain@smkm2.sch.id",
            name = "Admin Non Permanen",
            role = UserRole.CREATOR_WEB.code,
            assignedLabIds = listOf("TKJ1")
        )
        assertFalse(nonPermCreator.isPermanentCreatorWeb)
        assertFalse(nonPermCreator.canManageUsers)
        assertFalse(nonPermCreator.hasGlobalLabAccess)
        assertTrue(nonPermCreator.hasLabScope("TKJ1"))
        assertFalse(nonPermCreator.hasLabScope("TKJ2"))

        val folderSop = com.example.data.model.documents.DocumentFolder(
            id = "f1",
            name = "SOP Lab",
            labId = "TKJ1",
            category = com.example.data.model.documents.DocumentCategory.SOP.code
        )
        assertTrue(folderSop.matchesCategory("SOP"))
        assertFalse(folderSop.matchesCategory("PANDUAN"))
        assertEquals("Standar Operasional Prosedur", folderSop.categoryDisplayLabel())

        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = ExcelExportHelper.exportInventory(
            context = context,
            assets = emptyList(),
            labFilter = "TKJ1",
            actorName = "Tester",
            categoryLabel = "Kategori: Router"
        )
        assertTrue(result.isSuccess)
        val file = result.getOrThrow()
        assertTrue(file.name.contains("Kategori_Router"))
        val sheetXml = java.util.zip.ZipFile(file).use { zip ->
            zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).bufferedReader().use { it.readText() }
        }
        assertTrue(sheetXml.contains("Kategori Ekspor: Kategori: Router"))
    }

    @Test
    fun `asset with 1 damaged unit and zero loans reports zero borrowed`() {
        val damagedPc = Asset(
            id = "pc-rusak-1",
            labId = "TKJ1",
            code = "AST-TKJ1-009",
            name = "Komputer Praktik",
            condition = AssetCondition.HEAVY_DAMAGE.code,
            status = AssetStatus.AVAILABLE.code,
            totalStock = 1,
            availableStock = 0,
            goodCount = 0,
            minorDamageCount = 0,
            heavyDamageCount = 1,
            lostCount = 0
        )
        assertEquals(1, damagedPc.damagedOrLostCount())
        assertEquals(0, damagedPc.borrowedCount(emptyList()))
        assertEquals(0, damagedPc.borrowedCount())

        val partialAsset = Asset(
            id = "pc-mix-1",
            labId = "TKJ1",
            code = "AST-TKJ1-010",
            name = "PC Client Mix",
            totalStock = 10,
            availableStock = 7,
            goodCount = 9,
            heavyDamageCount = 1
        )
        val activeLoan = EquipmentLoan(
            id = "loan-1",
            labId = "TKJ1",
            status = LoanStatus.BORROWED.code,
            items = listOf(com.example.data.model.inventory.LoanItem(assetId = "pc-mix-1", assetName = "PC Client Mix", quantity = 2))
        )
        assertEquals(2, partialAsset.borrowedCount(listOf(activeLoan)))
    }

    @Test
    fun `recordSortUtils sorts inventory, bookings, and loans by Terbaru and Terlama`() {
        val tOlder = com.google.firebase.Timestamp(1_700_000_100L, 0)
        val tNewer = com.google.firebase.Timestamp(1_700_000_900L, 0)

        val oldAsset = Asset(id = "a1", code = "AST-001", createdAt = tOlder)
        val newAsset = Asset(id = "a2", code = "AST-002", createdAt = tNewer)
        assertEquals(listOf("a2", "a1"), com.example.util.RecordSortUtils.sortAssets(listOf(oldAsset, newAsset), com.example.util.RecordSortOrder.NEWEST).map { it.id })
        assertEquals(listOf("a1", "a2"), com.example.util.RecordSortUtils.sortAssets(listOf(oldAsset, newAsset), com.example.util.RecordSortOrder.OLDEST).map { it.id })

        val oldBooking = LabBooking(id = "b1", createdAt = tOlder)
        val newBooking = LabBooking(id = "b2", createdAt = tNewer)
        assertEquals(listOf("b2", "b1"), com.example.util.RecordSortUtils.sortBookings(listOf(oldBooking, newBooking), com.example.util.RecordSortOrder.NEWEST).map { it.id })
        assertEquals(listOf("b1", "b2"), com.example.util.RecordSortUtils.sortBookings(listOf(oldBooking, newBooking), com.example.util.RecordSortOrder.OLDEST).map { it.id })

        val oldLoan = EquipmentLoan(id = "l1", loanDate = tOlder)
        val newLoan = EquipmentLoan(id = "l2", loanDate = tNewer)
        assertEquals(listOf("l2", "l1"), com.example.util.RecordSortUtils.sortLoans(listOf(oldLoan, newLoan), com.example.util.RecordSortOrder.NEWEST).map { it.id })
        assertEquals(listOf("l1", "l2"), com.example.util.RecordSortUtils.sortLoans(listOf(oldLoan, newLoan), com.example.util.RecordSortOrder.OLDEST).map { it.id })
    }

    @Test
    fun `excel exports enforce real OOXML formulas across inventory opname loans and procurement`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        fun readZipText(file: java.io.File, entryName: String): String =
            java.util.zip.ZipFile(file).use { zip ->
                val entry = zip.getEntry(entryName)
                assertNotNull("$entryName must exist in ${file.name}", entry)
                zip.getInputStream(entry).bufferedReader().use { it.readText() }
            }

        // 1. Inventory Excel
        val invFile = ExcelExportHelper.exportInventory(
            context = context,
            assets = listOf(
                Asset(
                    id = "a1",
                    labId = "TKJ1",
                    code = "AST-01",
                    name = "Switch",
                    brand = "MikroTik",
                    model = "CSS326",
                    totalStock = 10,
                    availableStock = 9,
                    goodCount = 9,
                    minorDamageCount = 1
                )
            ),
            labFilter = "TKJ1",
            actorName = "Tester",
            shareAfterExport = false
        ).getOrThrow()
        val invSheet = readZipText(invFile, "xl/worksheets/sheet1.xml")
        assertTrue(invSheet.contains("<f>SUM(J"))
        assertTrue(invSheet.contains("<f>COUNTA(C"))

        // 2. Stock Opname Excel
        val opnameFile = ExcelExportHelper.exportStockOpnameReport(
            context = context,
            session = com.example.data.model.inventory.StockOpnameSession(
                id = "op1",
                labId = "TKJ1",
                title = "Opname Akhir Semester",
                periodLabel = "2026-Ganjil"
            ),
            items = listOf(
                com.example.data.model.inventory.StockOpnameItem(
                    id = "oi1",
                    assetCode = "AST-01",
                    assetName = "Switch",
                    categoryName = "Jaringan",
                    systemTotalStock = 10,
                    systemGoodCount = 9,
                    systemMinorCount = 1,
                    physicalGoodCount = 8,
                    physicalMinorCount = 1,
                    checkStatus = "ADJUSTED"
                )
            ),
            actorName = "Tester",
            shareAfterExport = false
        ).getOrThrow()
        val opnameSheet = readZipText(opnameFile, "xl/worksheets/sheet1.xml")
        assertTrue(opnameSheet.contains("<f>SUM(F"))
        assertTrue(opnameSheet.contains("<f>SUM(K"))
        assertTrue(opnameSheet.contains("<f>J"))

        // 3. Equipment Loans Excel
        val loanFile = ExcelExportHelper.exportEquipmentLoans(
            context = context,
            loans = listOf(
                EquipmentLoan(
                    id = "l1",
                    labId = "TKJ1",
                    borrowerName = "Budi",
                    status = LoanStatus.BORROWED.code,
                    items = listOf(com.example.data.model.inventory.LoanItem(assetId = "a1", assetName = "Switch", quantity = 3))
                )
            ),
            labFilter = "TKJ1",
            actorName = "Tester",
            shareAfterExport = false
        ).getOrThrow()
        val loanSheet = readZipText(loanFile, "xl/worksheets/sheet1.xml")
        assertTrue(loanSheet.contains("<f>COUNTA(B"))
        assertTrue(loanSheet.contains("<f>SUM(L"))

        // 4. Procurement Single Request Excel (with spec, storeLocation, notes, NONE approval mode)
        val req = com.example.data.model.procurement.ProcurementRequest(
            id = "pr1",
            requestNo = "PGJ-20261218-XLSX",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            majorCode = "TKJ",
            title = "Pengadaan Router Lab",
            status = com.example.data.model.procurement.ProcurementStatus.SCREENED.code,
            approvalMode = com.example.data.model.procurement.ProcurementApprovalMode.NONE.code,
            items = listOf(
                com.example.data.model.procurement.ProcurementItem(
                    name = "RouterBoard",
                    itemType = com.example.data.model.procurement.ProcurementItemType.EQUIPMENT.code,
                    category = "Jaringan",
                    quantity = 2,
                    unit = "unit",
                    estUnitPrice = 950_000L,
                    specification = "5x Gigabit",
                    storeLocation = "https://toko.example/rb",
                    notes = "Urgent UKK"
                )
            ),
            itemDecisions = mapOf(
                "0" to com.example.data.model.procurement.ProcurementItemDecision(
                    decision = com.example.data.model.procurement.ProcurementDecision.ACCEPTED.code,
                    note = "OK"
                )
            )
        )
        val singleReqFile = ExcelExportHelper.exportProcurementRequest(
            context = context,
            request = req,
            actorName = "Tester",
            shareAfterExport = false
        ).getOrThrow()
        val singleReqSheet = readZipText(singleReqFile, "xl/worksheets/sheet1.xml")
        assertTrue(singleReqSheet.contains("5x Gigabit"))
        assertTrue(singleReqSheet.contains("https://toko.example/rb"))
        assertTrue(singleReqSheet.contains("Urgent UKK"))
        assertTrue(singleReqSheet.contains("*G"))
        assertTrue(singleReqSheet.contains("<f>SUM(H"))
        assertTrue(singleReqSheet.contains("<f>SUMIF("))
        assertTrue(singleReqSheet.contains("<f>COUNTIF("))
        assertFalse(singleReqSheet.contains("Tahap Persetujuan"))

        // 5. Procurement Requests Multi-Sheet Excel
        val multiReqFile = ExcelExportHelper.exportProcurementRequests(
            context = context,
            requests = listOf(req),
            labFilter = "TKJ1",
            actorName = "Tester",
            shareAfterExport = false
        ).getOrThrow()
        val multiSummarySheet = readZipText(multiReqFile, "xl/worksheets/sheet1.xml")
        val multiDetailSheet = readZipText(multiReqFile, "xl/worksheets/sheet2.xml")
        assertTrue(multiSummarySheet.contains("COUNTIF("))
        assertTrue(multiSummarySheet.contains("SUMIF("))
        assertTrue(multiDetailSheet.contains("*K"))
        assertTrue(multiDetailSheet.contains("https://toko.example/rb"))
        assertTrue(multiDetailSheet.contains("Urgent UKK"))
    }
}
