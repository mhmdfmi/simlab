package com.example.report

import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.reporting.ReportSignature
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.ReportSignatoryPerson
import com.example.data.repository.governance.SystemReportSignatory
import com.example.domain.procurement.ProcurementWorkflow
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import com.example.report.shared.LoadedSignatureAsset
import com.example.report.shared.ReportPalette
import com.example.report.shared.SignerKey
import com.example.report.shared.SignerMode
import com.example.report.shared.SignerOption
import com.example.report.shared.SignerResolver
import com.example.report.shared.defaultSignerOptions

class SignerResolverTest {

    private val dummyPng = byteArrayOf(137.toByte(), 80, 78, 71, 1, 2, 3, 4)

    private fun baseLab() = Lab(
        id = "TKJ2",
        code = "TKJ2",
        name = "Lab TKJ 2",
        majorId = "tkj",
        majorCode = "TKJ",
        picUserId = "uid-staf",
        picName = "Ahmad Staf",
        picNip = "19800101",
        picPosition = "Pengelola Laboratorium"
    )

    private fun baseSignatory() = SystemReportSignatory(
        headOfLabUid = "uid-kepala",
        headOfLabName = "Budi Kepala",
        headOfLabNip = "19750202",
        headOfLabTitle = "Kepala Laboratorium",
        signLocationCity = "Cileungsi, Kab. Bogor",
        kaprogSignatories = mapOf(
            "tkj" to ReportSignatoryPerson(
                uid = "uid-kaprog",
                name = "Citra Kaprog",
                nip = "19790303",
                position = "Kepala Program Jurusan TKJ"
            )
        )
    )

    @Test
    fun `order is always Pengelola then Kepala Lab then Kaprog`() {
        val resolved = SignerResolver.resolveForInventory(
            lab = baseLab(),
            signatory = baseSignatory(),
            options = defaultSignerOptions(),
            signaturesByUid = emptyMap()
        )
        assertEquals(
            listOf(SignerKey.PENGELOLA, SignerKey.KEPALA_LAB, SignerKey.KAPROG),
            resolved.map { it.key }
        )
        val block = SignerResolver.buildSignatureBlock(resolved, "Cileungsi, Kab. Bogor", "12 Desember 2026", false)
        assertNotNull(block)
        assertEquals(listOf(SignerKey.PENGELOLA, SignerKey.KEPALA_LAB, SignerKey.KAPROG), block!!.columns.map { it.key })
        assertEquals("", block.columns[0].dateLine)
        assertEquals("", block.columns[1].dateLine)
        assertEquals("Cileungsi, 12 Desember 2026", block.columns[2].dateLine)
    }

    @Test
    fun `all switches off omits signature block`() {
        val options = mapOf(
            SignerKey.PENGELOLA to SignerOption(enabled = false, mode = SignerMode.MANUAL),
            SignerKey.KEPALA_LAB to SignerOption(enabled = false, mode = SignerMode.DIGITAL),
            SignerKey.KAPROG to SignerOption(enabled = false, mode = SignerMode.MANUAL)
        )
        val resolved = SignerResolver.resolveForInventory(baseLab(), baseSignatory(), options, emptyMap())
        assertNull(SignerResolver.buildSignatureBlock(resolved, "Cileungsi", "12 Desember 2026", false))
    }

    @Test
    fun `single active signer sits on right third and carries date line`() {
        val options = mapOf(
            SignerKey.PENGELOLA to SignerOption(enabled = false),
            SignerKey.KEPALA_LAB to SignerOption(enabled = true, mode = SignerMode.MANUAL),
            SignerKey.KAPROG to SignerOption(enabled = false)
        )
        val resolved = SignerResolver.resolveForInventory(baseLab(), baseSignatory(), options, emptyMap())
        val block = SignerResolver.buildSignatureBlock(resolved, "Cileungsi, Kab. Bogor", "12 Desember 2026", false)
        assertNotNull(block)
        assertEquals(1, block!!.columns.size)
        assertTrue(block.singleColumnRightThird)
        assertEquals(SignerKey.KEPALA_LAB, block.columns[0].key)
        assertEquals("Cileungsi, 12 Desember 2026", block.columns[0].dateLine)
    }

    @Test
    fun `digital falls back to manual when allowReportUse is false, image missing, uid blank, or stage not approved`() {
        val sigDisabled = ReportSignature(uid = "uid-staf", allowReportUse = false)
        val sigAllowed = ReportSignature(uid = "uid-kaprog", allowReportUse = true)

        val optionsAllDigital = mapOf(
            SignerKey.PENGELOLA to SignerOption(enabled = true, mode = SignerMode.DIGITAL),
            SignerKey.KEPALA_LAB to SignerOption(enabled = true, mode = SignerMode.DIGITAL),
            SignerKey.KAPROG to SignerOption(enabled = true, mode = SignerMode.DIGITAL)
        )

        // 1. allowReportUse = false, 2. uid blank on lab/signatory, 3. missing image
        val labBlankKepala = baseLab()
        val sigNoKepalaUid = baseSignatory().copy(headOfLabUid = "")
        val assets = mapOf(
            "uid-staf" to LoadedSignatureAsset(signature = sigDisabled, pngBytes = dummyPng),
            "uid-kaprog" to LoadedSignatureAsset(signature = sigAllowed, pngBytes = null) // missing image bytes
        )
        val invResolved = SignerResolver.resolveForInventory(labBlankKepala, sigNoKepalaUid, optionsAllDigital, assets)
        invResolved.forEach {
            assertEquals(SignerMode.MANUAL, it.effectiveMode)
            assertNotNull("Expected warning for ${it.key}", it.warning)
        }

        // 4. Procurement stage not APPROVED -> fallback to MANUAL even if user has valid signature
        val reqPending = ProcurementRequest(
            id = "req1",
            majorId = "tkj",
            majorCode = "TKJ",
            status = ProcurementStatus.SUBMITTED.code,
            createdBy = "uid-staf",
            createdByName = "Ahmad Staf",
            createdByRole = UserRole.STAF_LAB.code,
            submittedAt = Timestamp(Date(1797044700000L)),
            approvals = mapOf(
                ProcurementWorkflow.STAGE_KEPALA_LAB to ProcurementStage(state = ProcurementStageState.PENDING.code),
                ProcurementWorkflow.STAGE_KAPROG to ProcurementStage(
                    state = ProcurementStageState.APPROVED.code,
                    byUid = "uid-kaprog",
                    byName = "Citra Kaprog",
                    at = Timestamp(Date(1797048000000L))
                )
            )
        )
        val procAssets = mapOf(
            "uid-staf" to LoadedSignatureAsset(signature = ReportSignature(uid = "uid-staf", allowReportUse = true), pngBytes = dummyPng),
            "uid-kepala" to LoadedSignatureAsset(signature = ReportSignature(uid = "uid-kepala", allowReportUse = true), pngBytes = dummyPng),
            "uid-kaprog" to LoadedSignatureAsset(signature = ReportSignature(uid = "uid-kaprog", allowReportUse = true), pngBytes = dummyPng)
        )
        val procResolved = SignerResolver.resolveForProcurement(reqPending, baseSignatory(), optionsAllDigital, procAssets)
        assertEquals(SignerMode.DIGITAL, procResolved[0].effectiveMode)
        assertEquals(SignerMode.MANUAL, procResolved[1].effectiveMode)
        assertNotNull(procResolved[1].warning)
        assertEquals(SignerMode.DIGITAL, procResolved[2].effectiveMode)
        assertNull(procResolved[2].warning)
    }

    @Test
    fun `requester who is Kepala Laboratorium by position is deduplicated and titles stay canonical`() {
        val reqByKepala = ProcurementRequest(
            id = "req2",
            majorId = "tkj",
            majorCode = "TKJ",
            status = ProcurementStatus.APPROVED.code,
            createdBy = "uid-kepala",
            createdByName = "Budi Kepala",
            createdByRole = UserRole.STAF_LAB.code, // Intentionally different role to prove position governs dedup
            createdByPosition = "Kepala Laboratorium",
            approvals = mapOf(
                ProcurementWorkflow.STAGE_KEPALA_LAB to ProcurementStage(
                    state = ProcurementStageState.APPROVED.code,
                    byUid = "uid-kepala",
                    byName = "",
                    byNip = ""
                ),
                ProcurementWorkflow.STAGE_KAPROG to ProcurementStage(
                    state = ProcurementStageState.APPROVED.code,
                    byUid = "uid-kaprog",
                    byName = "",
                    byNip = ""
                )
            )
        )
        val emptySigConfig = SystemReportSignatory(
            headOfLabName = "",
            headOfLabNip = "",
            kaprogSignatories = emptyMap()
        )
        val resolved = SignerResolver.resolveForProcurement(
            request = reqByKepala,
            signatory = emptySigConfig,
            options = defaultSignerOptions(),
            signaturesByUid = emptyMap()
        )
        assertFalse(resolved[0].enabled)
        assertNotNull(resolved[0].autoDisabledReason)

        val block = SignerResolver.buildSignatureBlock(resolved, "", "12 Desember 2026", true)
        assertNotNull(block)
        assertEquals(2, block!!.columns.size)
        assertEquals(listOf(SignerKey.KEPALA_LAB, SignerKey.KAPROG), block.columns.map { it.key })
        assertEquals("Kepala Laboratorium,", block.columns[0].roleTitle)
        assertEquals("Kepala Program TKJ,", block.columns[1].roleTitle)
        assertEquals(ReportPalette.EMPTY_NAME_PLACEHOLDER, block.columns[0].nameText)
        assertEquals("NIP/NBM. ${ReportPalette.EMPTY_NIP_PLACEHOLDER}", block.columns[0].nipText)
    }
}
