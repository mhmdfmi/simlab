package com.example.util

import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.governance.QrLabelPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrLabelUnitAndHeaderTest {

    @Test
    fun headerFitShrinksOrWrapsLongSchoolNameWithoutTruncation() {
        val longTitle = "INVENTORY • SMK MUHAMMADIYAH 2 CILEUNGSI"
        val fitsAtSingleLine = computeHeaderFitResult(
            text = longTitle,
            availableWidth = 200f,
            maxTextSize = 10f,
            minTextSize = 6f,
            measureWidth = { fontSize -> longTitle.length * fontSize * 0.55f }
        )
        assertEquals(1, fitsAtSingleLine.wrappedLines)
        assertTrue(fitsAtSingleLine.fontSize < 10f)
        assertTrue(fitsAtSingleLine.fontSize >= 6f)

        // When logo reduces available width below minimum single-line width, wrap to 2 lines cleanly.
        val needsWrap = computeHeaderFitResult(
            text = longTitle,
            availableWidth = 100f,
            maxTextSize = 10f,
            minTextSize = 6f,
            measureWidth = { fontSize -> longTitle.length * fontSize * 0.55f }
        )
        assertEquals(2, needsWrap.wrappedLines)
        assertEquals(6f, needsWrap.fontSize, 0.01f)
    }

    @Test
    fun expandAssetUnitsHandlesZeroStockAndGeneratesUniqueIds() {
        val zeroAsset = Asset(id = "a0", code = "AST-TIK-001", labId = "TIK", name = "AC", totalStock = 0)
        val zeroUnits = QrLabelIdentityBuilder.expandAssetUnits(zeroAsset)
        assertEquals(1, zeroUnits.size)
        assertEquals("Unit 1/1", zeroUnits.first().unitBadgeText)
        assertEquals("AST-TIK-001-U01", zeroUnits.first().uniqueUnitId)

        val multiAsset = Asset(id = "a5", code = "AST-TKJ1-012", labId = "TKJ1", name = "Switch", totalStock = 5)
        val multiUnits = QrLabelIdentityBuilder.expandAssetUnits(multiAsset)
        assertEquals(5, multiUnits.size)
        assertEquals(5, multiUnits.map { it.uniqueUnitId }.toSet().size)
        assertEquals("Unit 1/5", multiUnits.first().unitBadgeText)
        assertEquals("Unit 5/5", multiUnits.last().unitBadgeText)
    }

    @Test
    fun expandAssetUnitsNaturalSortsWorkstationsAndCoversPartialStock() {
        val pcAsset = Asset(id = "pc_asset", code = "AST-LAB1-001", labId = "LAB1", name = "PC", totalStock = 4)
        val units = listOf(
            WorkstationUnit(id = "w10", assetId = "pc_asset", unitLabel = "PC-10", serialNumber = "SN10"),
            WorkstationUnit(id = "w2", assetId = "pc_asset", unitLabel = "PC-2", serialNumber = "SN02"),
            WorkstationUnit(id = "w1", assetId = "pc_asset", unitLabel = "PC-1", serialNumber = "SN01")
        )
        val expanded = QrLabelIdentityBuilder.expandAssetUnits(pcAsset, units)
        assertEquals(4, expanded.size)
        assertEquals("PC-1", expanded[0].unitLabel)
        assertEquals("PC-2", expanded[1].unitLabel)
        assertEquals("PC-10", expanded[2].unitLabel)
        assertEquals("", expanded[3].unitLabel)
        assertEquals("Unit 4/4", expanded[3].unitBadgeText)
        assertEquals(4, expanded.map { it.uniqueUnitId }.toSet().size)
    }

    @Test
    fun loanAndBookingGenerateDeterministicUniqueQrIdsPerTransactionAndUnit() {
        val loanA = EquipmentLoan(
            id = "loanDocAlpha1",
            labId = "TKJ1",
            borrowerName = "Budi",
            items = listOf(
                LoanItem(assetId = "a1", assetName = "Mikrotik", quantity = 2),
                LoanItem(assetId = "a2", assetName = "Crimping", quantity = 1)
            )
        )
        val loanB = loanA.copy(id = "loanDocBeta2")
        val codeA = QrLabelIdentityBuilder.buildUniqueLoanCode(loanA, "PNJ")
        val codeB = QrLabelIdentityBuilder.buildUniqueLoanCode(loanB, "PNJ")
        assertNotEquals(codeA, codeB)
        assertEquals(codeA, QrLabelIdentityBuilder.buildUniqueLoanCode(loanA, "PNJ"))

        val loanUnits = QrLabelIdentityBuilder.buildLoanUnitTargets(loanA, "PNJ")
        assertEquals(3, loanUnits.size)
        assertEquals(3, loanUnits.map { it.uniqueUnitId }.toSet().size)
        assertEquals("Unit 1/2", loanUnits[0].unitBadgeText)
        assertEquals("Unit 2/2", loanUnits[1].unitBadgeText)
        assertEquals("Unit 1/1", loanUnits[2].unitBadgeText)

        val bookingA = LabBooking(id = "bkgAlpha01", labId = "TKJ1", dateString = "2026-12-25", borrowerName = "Ani")
        val bookingB = bookingA.copy(id = "bkgBeta02")
        val bCodeA = QrLabelIdentityBuilder.buildUniqueBookingCode(bookingA, "BKG")
        val bCodeB = QrLabelIdentityBuilder.buildUniqueBookingCode(bookingB, "BKG")
        assertNotEquals(bCodeA, bCodeB)
    }

    @Test
    fun qrPayloadsRoundTripAndPreserveLegacyThreePartAssetCompatibility() {
        val asset = Asset(id = "asset1", code = "AST-TIK-012", labId = "TIK", name = "AC", totalStock = 3)
        val unitTarget = QrLabelIdentityBuilder.expandAssetUnits(asset)[1]
        val encodedUnit = QrCodeUtils.encodeAssetUnitQrPayload(unitTarget)
        val parsedUnit = QrCodeUtils.parseQrPayload(encodedUnit)
        assertTrue(QrCodeUtils.isAssetQr(encodedUnit))
        assertEquals("asset1", parsedUnit.assetId)
        assertEquals(2, parsedUnit.unitIndex)
        assertEquals(3, parsedUnit.totalUnits)
        assertEquals(unitTarget.uniqueUnitId, parsedUnit.uniqueUnitId)

        // Legacy 3-part format must remain fully readable.
        val legacyRaw = "SIMLAB:AST:asset1|AST-TIK-012|TIK"
        val parsedLegacy = QrCodeUtils.parseQrPayload(legacyRaw)
        assertEquals("asset1", parsedLegacy.assetId)
        assertEquals("AST-TIK-012", parsedLegacy.assetCode)
        assertEquals("TIK", parsedLegacy.labId)
        assertNull(parsedLegacy.unitIndex)

        val loan = EquipmentLoan(
            id = "loan1234",
            labId = "TKJ1",
            items = listOf(LoanItem(assetId = "a1", assetName = "Router", quantity = 2))
        )
        val loanCode = QrLabelIdentityBuilder.buildUniqueLoanCode(loan, "PNJ")
        val loanQr = QrCodeUtils.encodeLoanQrPayload(loan, loanCode)
        assertTrue(QrCodeUtils.isLoanQr(loanQr))
        assertEquals(loanCode, QrCodeUtils.parseLoanQrPayload(loanQr).uniqueLoanCode)
        assertEquals(loan, QrCodeUtils.findMatchingLoan(loanQr, listOf(loan), "PNJ"))

        val loanUnit = QrLabelIdentityBuilder.buildLoanUnitTargets(loan, "PNJ")[1]
        val loanUnitQr = QrCodeUtils.encodeLoanUnitQrPayload(loanUnit)
        assertTrue(QrCodeUtils.isLoanUnitQr(loanUnitQr))
        val parsedLoanUnit = QrCodeUtils.parseLoanUnitQrPayload(loanUnitQr)
        assertEquals(2, parsedLoanUnit.unitIndex)
        assertEquals(2, parsedLoanUnit.totalUnits)
        assertEquals(loanUnit.uniqueUnitId, parsedLoanUnit.uniqueUnitId)
        assertEquals(loan, QrCodeUtils.findMatchingLoan(loanUnitQr, listOf(loan), "PNJ"))

        val booking = LabBooking(id = "bkg1234", labId = "TKJ2", dateString = "2026-12-26")
        val bookingCode = QrLabelIdentityBuilder.buildUniqueBookingCode(booking, "BKG")
        val bookingQr = QrCodeUtils.encodeBookingQrPayload(booking, bookingCode)
        assertTrue(QrCodeUtils.isBookingQr(bookingQr))
        assertEquals(bookingCode, QrCodeUtils.parseBookingQrPayload(bookingQr).uniqueBookingCode)
        assertEquals(booking, QrCodeUtils.findMatchingBooking(bookingQr, listOf(booking), "BKG"))
    }

    @Test
    fun labelPageCountMatchesPresetCapacity() {
        assertEquals(0, LabelPrintHelper.totalLabelPages(0, QrLabelPreset.A4_2X5.labelsPerPage))
        assertEquals(1, LabelPrintHelper.totalLabelPages(10, QrLabelPreset.A4_2X5.labelsPerPage))
        assertEquals(2, LabelPrintHelper.totalLabelPages(11, QrLabelPreset.A4_2X5.labelsPerPage))
        assertEquals(1, LabelPrintHelper.totalLabelPages(24, QrLabelPreset.A4_3X8.labelsPerPage))
        assertEquals(2, LabelPrintHelper.totalLabelPages(25, QrLabelPreset.A4_3X8.labelsPerPage))
        assertEquals(2, LabelPrintHelper.totalLabelPages(7, QrLabelPreset.A4_2X3.labelsPerPage))
    }

    @Test
    fun rawPrintedIdsAndCrossPrefixIsolationWorkAcrossAllScanners() {
        val asset = Asset(id = "asset1", code = "AST-TIK-012", labId = "TIK", name = "AC", totalStock = 3)
        val parsedRawUnit = QrCodeUtils.parseQrPayload("AST-TIK-012-U02-AC1")
        assertEquals("AST-TIK-012", parsedRawUnit.assetCode)
        assertEquals(2, parsedRawUnit.unitIndex)
        assertEquals("AC1", parsedRawUnit.unitLabel)
        assertEquals("AST-TIK-012-U02-AC1", parsedRawUnit.uniqueUnitId)
        assertEquals(asset, QrCodeUtils.findMatchingAsset("AST-TIK-012-U02-AC1", listOf(asset)))

        val parsedRawUnitNoLabel = QrCodeUtils.parseQrPayload("AST-TIK-012-U03")
        assertEquals("AST-TIK-012", parsedRawUnitNoLabel.assetCode)
        assertEquals(3, parsedRawUnitNoLabel.unitIndex)
        assertNull(parsedRawUnitNoLabel.unitLabel)
        assertEquals(asset, QrCodeUtils.findMatchingAsset("AST-TIK-012-U03", listOf(asset)))

        val loan = EquipmentLoan(
            id = "loan1234",
            labId = "TKJ1",
            items = listOf(LoanItem(assetId = "a1", assetName = "Router", quantity = 2))
        )
        val loanCode = QrLabelIdentityBuilder.buildUniqueLoanCode(loan, "PNJ")
        val loanQr = QrCodeUtils.encodeLoanQrPayload(loan, loanCode)
        val loanUnit = QrLabelIdentityBuilder.buildLoanUnitTargets(loan, "PNJ")[1]
        val loanUnitQr = QrCodeUtils.encodeLoanUnitQrPayload(loanUnit)

        val booking = LabBooking(id = "bkg1234", labId = "TKJ2", dateString = "2026-12-26")
        val bookingCode = QrLabelIdentityBuilder.buildUniqueBookingCode(booking, "BKG")
        val bookingQr = QrCodeUtils.encodeBookingQrPayload(booking, bookingCode)

        // Raw printed ticket & unit IDs must resolve correctly
        assertEquals(loan, QrCodeUtils.findMatchingLoan(loanCode, listOf(loan), "PNJ"))
        assertEquals(loan, QrCodeUtils.findMatchingLoan("$loanCode-I01-U02", listOf(loan), "PNJ"))
        assertEquals(booking, QrCodeUtils.findMatchingBooking(bookingCode, listOf(booking), "BKG"))

        // Cross-prefix isolation: non-matching SIMLAB prefixes must never match the wrong entity type
        assertNull(QrCodeUtils.findMatchingAsset(loanQr, listOf(asset)))
        assertNull(QrCodeUtils.findMatchingAsset(loanUnitQr, listOf(asset)))
        assertNull(QrCodeUtils.findMatchingAsset(bookingQr, listOf(asset)))
        assertNull(QrCodeUtils.findMatchingAsset("SIMLAB:LAB:TKJ1|Lab TKJ 1|TKJ", listOf(asset)))
        assertNull(QrCodeUtils.findMatchingAsset("SIMLAB:DOC:SLV-123456|DOC-01", listOf(asset)))
        assertNull(QrCodeUtils.findMatchingLoan(bookingQr, listOf(loan), "PNJ"))
        assertNull(QrCodeUtils.findMatchingBooking(loanQr, listOf(booking), "BKG"))
    }
}

