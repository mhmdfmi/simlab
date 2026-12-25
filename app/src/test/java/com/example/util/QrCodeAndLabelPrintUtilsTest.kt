package com.example.util

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.shared.Lab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QrCodeAndLabelPrintUtilsTest {

    private val labs = listOf(
        Lab(
            id = "TKJ1",
            code = "TKJ1",
            name = "Lab TKJ 1",
            majorId = "maj-tkj",
            majorCode = "TKJ",
            capacity = 36,
            location = "Gd. A Lt. 2",
            isActive = true,
            picName = "Pak Budi"
        ),
        Lab(
            id = "TKJ2",
            code = "TKJ2",
            name = "Lab TKJ 2",
            majorId = "maj-tkj",
            majorCode = "TKJ",
            capacity = 32,
            location = "Gd. B Lt. 1",
            isActive = true,
            picName = "Bu Sari"
        )
    )

    private val assets = listOf(
        Asset(
            id = "ast-1",
            labId = "TKJ1",
            categoryName = "KOMPUTER",
            code = "AST-TKJ1-001",
            name = "PC Praktikum i5",
            brand = "Lenovo",
            model = "M70q",
            condition = AssetCondition.GOOD.code,
            status = AssetStatus.AVAILABLE.code,
            totalStock = 10,
            availableStock = 10,
            goodCount = 10
        ),
        Asset(
            id = "ast-2",
            labId = "TKJ2",
            categoryName = "JARINGAN",
            code = "AST-TKJ2-001",
            name = "Router MikroTik RB4011",
            brand = "MikroTik",
            model = "RB4011",
            condition = AssetCondition.GOOD.code,
            status = AssetStatus.AVAILABLE.code,
            totalStock = 4,
            availableStock = 4,
            goodCount = 4
        )
    )

    @Test
    fun encodeAndParseLabQrPayload_roundTripsAndMatchesLab() {
        val payload = QrCodeUtils.encodeLabQrPayload(labs[1])
        assertEquals("SIMLAB:LAB:TKJ2|Lab TKJ 2|TKJ", payload)

        val parsed = QrCodeUtils.parseLabQrPayload(payload)
        assertEquals("TKJ2", parsed.labCode)
        assertEquals("Lab TKJ 2", parsed.labName)
        assertEquals("TKJ", parsed.majorCode)

        val matched = QrCodeUtils.findMatchingLab(payload, labs, assets)
        assertNotNull(matched)
        assertEquals("TKJ2", matched?.code)
    }

    @Test
    fun findMatchingLab_resolvesRawCodeAndAssetQrFallback() {
        val byRawCode = QrCodeUtils.findMatchingLab("tkj1", labs, assets)
        assertEquals("TKJ1", byRawCode?.code)

        val assetQr = QrCodeUtils.encodeAssetQrPayload(assets[1])
        val byAssetQr = QrCodeUtils.findMatchingLab(assetQr, labs, assets)
        assertEquals("TKJ2", byAssetQr?.code)

        assertNull(QrCodeUtils.findMatchingLab("UNKNOWN-LAB-999", labs, assets))
    }

    @Test
    fun labelPrintHelper_paginationComputesA4PagesCorrectly() {
        assertEquals(0, LabelPrintHelper.totalLabelPages(0))
        assertEquals(1, LabelPrintHelper.totalLabelPages(1))
        assertEquals(1, LabelPrintHelper.totalLabelPages(10))
        assertEquals(2, LabelPrintHelper.totalLabelPages(11))
        assertEquals(3, LabelPrintHelper.totalLabelPages(25))

        val sampleList = (1..23).toList()
        val pages = LabelPrintHelper.paginateLabels(sampleList)
        assertEquals(3, pages.size)
        assertEquals(10, pages[0].size)
        assertEquals(10, pages[1].size)
        assertEquals(3, pages[2].size)
    }

    @Test
    fun printableLabelBitmaps_renderNonEmptyForAssetsAndLabs() {
        val assetBmp = QrCodeUtils.generatePrintableAssetLabelBitmap(assets[0], "SMK Negeri 1")
        assertTrue(
            assetBmp.width == UnifiedLabelRenderer.PREVIEW_WIDTH_PX &&
                assetBmp.height == UnifiedLabelRenderer.PREVIEW_HEIGHT_PX
        )

        val labBmp = QrCodeUtils.generatePrintableLabLabelBitmap(labs[0], "SMK Negeri 1")
        assertTrue(
            labBmp.width == UnifiedLabelRenderer.PREVIEW_WIDTH_PX &&
                labBmp.height == UnifiedLabelRenderer.PREVIEW_HEIGHT_PX
        )
    }
}
