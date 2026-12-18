package com.example.data.repository

import com.example.util.QrCodeUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.example.data.repository.reporting.ReportVerificationRepository

class ReportVerificationHelperTest {

    @Test
    fun `generateVerificationCode matches expected format and uniqueness`() {
        val codes = (1..25).map { ReportVerificationRepository.generateVerificationCode() }
        codes.forEach { code ->
            assertTrue("Unexpected code format: $code", ReportVerificationRepository.isValidVerificationCode(code))
            assertTrue(code.startsWith("SLV-"))
            assertEquals(12, code.length)
        }
        assertTrue(codes.toSet().size > 20)
        assertFalse(ReportVerificationRepository.isValidVerificationCode("BAD-123"))
        assertFalse(ReportVerificationRepository.isValidVerificationCode("SLV-12"))
    }

    @Test
    fun `doc verification QR encode, parse, and detection handle QR payloads, codes, docNos, and asset QRs`() {
        val payload = QrCodeUtils.encodeDocQrPayload("slv-ab12cd34", "INV/TKJ1/20261213-0830")
        assertEquals("SIMLAB:DOC:SLV-AB12CD34|INV/TKJ1/20261213-0830", payload)
        assertTrue(QrCodeUtils.isDocVerificationQr(payload))
        assertTrue(QrCodeUtils.isDocVerificationQr("slv-ab12cd34"))

        val parsedQr = QrCodeUtils.parseDocQrPayload(payload)
        assertEquals("SLV-AB12CD34", parsedQr.verificationCode)
        assertEquals("INV/TKJ1/20261213-0830", parsedQr.docNo)

        val parsedCodeOnly = QrCodeUtils.parseDocQrPayload(" slv-xy98zw76 ")
        assertEquals("SLV-XY98ZW76", parsedCodeOnly.verificationCode)
        assertNull(parsedCodeOnly.docNo)

        val parsedDocNoOnly = QrCodeUtils.parseDocQrPayload("PGJ-20261213-A1B2")
        assertNull(parsedDocNoOnly.verificationCode)
        assertEquals("PGJ-20261213-A1B2", parsedDocNoOnly.docNo)

        assertFalse(QrCodeUtils.isDocVerificationQr("SIMLAB:AST:id1|AST-TKJ1-001|TKJ1"))
        assertFalse(QrCodeUtils.isDocVerificationQr("SIMLAB:LAB:TKJ1|Lab TKJ 1|TKJ"))
        assertFalse(QrCodeUtils.isDocVerificationQr(""))
    }

    @Test
    fun `computeSha256Hex returns consistent 64-char hex digest for bytes and file`() = runBlocking {
        val sampleBytes = "SIMLAB-DOC-VERIFY-2026".toByteArray()
        val expectedHex = ReportVerificationRepository.computeSha256Hex(sampleBytes)
        assertEquals(64, expectedHex.length)
        assertTrue(expectedHex.all { it in '0'..'9' || it in 'a'..'f' })

        val tempFile = File.createTempFile("simlab_verify_test_", ".txt")
        try {
            tempFile.writeBytes(sampleBytes)
            val fileHex = ReportVerificationRepository.computeSha256Hex(tempFile)
            assertEquals(expectedHex, fileHex)
        } finally {
            tempFile.delete()
        }
    }
}
