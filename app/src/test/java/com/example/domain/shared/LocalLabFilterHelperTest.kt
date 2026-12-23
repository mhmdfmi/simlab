package com.example.domain.shared

import com.example.data.model.shared.Lab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLabFilterHelperTest {

    private val labTik = Lab(
        id = "tik",
        code = "TIK",
        name = "Lab TIK",
        majorId = "major_tjkt",
        majorCode = "TJKT"
    )

    private val labRpl = Lab(
        id = "rpl",
        code = "RPL",
        name = "Lab RPL",
        majorId = "major_pplg",
        majorCode = "PPLG"
    )

    @Test
    fun shouldShowMultiLabFilter_respectsLabCountAndGlobalSelection() {
        assertFalse(LocalLabFilterHelper.shouldShowMultiLabFilter(emptyList(), "ALL"))
        assertFalse(LocalLabFilterHelper.shouldShowMultiLabFilter(listOf(labTik), "ALL"))
        assertFalse(LocalLabFilterHelper.shouldShowMultiLabFilter(listOf(labTik), ""))
        assertTrue(LocalLabFilterHelper.shouldShowMultiLabFilter(listOf(labTik, labRpl), "ALL"))
        assertTrue(LocalLabFilterHelper.shouldShowMultiLabFilter(listOf(labTik, labRpl), ""))
        assertTrue(LocalLabFilterHelper.shouldShowMultiLabFilter(listOf(labTik, labRpl), "all"))
        assertFalse(LocalLabFilterHelper.shouldShowMultiLabFilter(listOf(labTik, labRpl), "TIK"))
    }

    @Test
    fun normalizeSelection_clearsWhenHiddenOrInvalidAndPreservesValid() {
        assertNull(LocalLabFilterHelper.normalizeSelection("TIK", false, listOf(labTik, labRpl)))
        assertNull(LocalLabFilterHelper.normalizeSelection("", true, listOf(labTik, labRpl)))
        assertNull(LocalLabFilterHelper.normalizeSelection("   ", true, listOf(labTik, labRpl)))
        assertNull(LocalLabFilterHelper.normalizeSelection("OTKP", true, listOf(labTik, labRpl)))
        assertEquals("TIK", LocalLabFilterHelper.normalizeSelection("TIK", true, listOf(labTik, labRpl)))
        assertEquals("tik", LocalLabFilterHelper.normalizeSelection("tik", true, listOf(labTik, labRpl)))
    }

    @Test
    fun matchesLab_handlesNullBlankAndCaseInsensitive() {
        assertTrue(LocalLabFilterHelper.matchesLab("TIK", null))
        assertTrue(LocalLabFilterHelper.matchesLab("TIK", ""))
        assertTrue(LocalLabFilterHelper.matchesLab("TIK", "  "))
        assertTrue(LocalLabFilterHelper.matchesLab("TIK", "tik"))
        assertTrue(LocalLabFilterHelper.matchesLab(" tik ", "TIK"))
        assertFalse(LocalLabFilterHelper.matchesLab("RPL", "TIK"))
    }

    @Test
    fun matchesProcurementLabOrMajor_matchesDirectLabAndFallsBackToMajorWhenLabBlankOrAll() {
        val labs = listOf(labTik, labRpl)

        assertTrue(LocalLabFilterHelper.matchesProcurementLabOrMajor("RPL", "major_pplg", "PPLG", null, labs))
        assertTrue(LocalLabFilterHelper.matchesProcurementLabOrMajor("tik", "other", "OTHER", "TIK", labs))
        assertFalse(LocalLabFilterHelper.matchesProcurementLabOrMajor("RPL", "major_tjkt", "TJKT", "TIK", labs))

        assertTrue(LocalLabFilterHelper.matchesProcurementLabOrMajor("", "major_tjkt", "", "TIK", labs))
        assertTrue(LocalLabFilterHelper.matchesProcurementLabOrMajor("ALL", "", "tjkt", "TIK", labs))
        assertFalse(LocalLabFilterHelper.matchesProcurementLabOrMajor("", "major_pplg", "PPLG", "TIK", labs))
        assertFalse(LocalLabFilterHelper.matchesProcurementLabOrMajor("ALL", "major_pplg", "PPLG", "TIK", labs))
        assertFalse(LocalLabFilterHelper.matchesProcurementLabOrMajor("ALL", "major_tjkt", "TJKT", "UNKNOWN", labs))
    }

    @Test
    fun effectiveExportLabFilter_prefersLocalLabThenGlobalThenAll() {
        assertEquals("TIK", LocalLabFilterHelper.effectiveExportLabFilter("ALL", "TIK"))
        assertEquals("RPL", LocalLabFilterHelper.effectiveExportLabFilter("TIK", "RPL"))
        assertEquals("TIK", LocalLabFilterHelper.effectiveExportLabFilter("TIK", null))
        assertEquals("TIK", LocalLabFilterHelper.effectiveExportLabFilter("TIK", ""))
        assertEquals("ALL", LocalLabFilterHelper.effectiveExportLabFilter("", null))
    }
}
