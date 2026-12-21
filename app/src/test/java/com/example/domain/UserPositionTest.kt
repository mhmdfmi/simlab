package com.example.domain

import com.example.domain.access.UserPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserPositionTest {

    @Test
    fun allOptionsContainsExactlyThreeCanonicalPositions() {
        assertEquals(
            listOf("Staff Lab", "Kepala Laboratorium", "Kepala Program"),
            UserPosition.ALL_OPTIONS
        )
    }

    @Test
    fun normalizeAndFormatForReport_handlesCanonicalAndLegacyValues() {
        assertEquals("Staff Lab", UserPosition.formatForReport("", "TKJ"))
        assertEquals("Staff Lab", UserPosition.formatForReport("Staf Lab TKJ 1", "TKJ"))
        assertEquals("Staff Lab", UserPosition.formatForReport("Pengelola Laboratorium", "TKJ"))
        assertEquals("Kepala Laboratorium", UserPosition.formatForReport("Kepala Lab TIK", "TKJ"))
        assertEquals("Kepala Program TKJ", UserPosition.formatForReport("Kepala Program", "tkj"))
        assertEquals("Kepala Program RPL", UserPosition.formatForReport("Kaprog Jurusan RPL", "rpl"))
        assertEquals("Kepala Program", UserPosition.formatForReport("Kepala Program", "ALL"))
        assertEquals("Kepala Program", UserPosition.formatForReport("Kepala Program", ""))
    }

    @Test
    fun positionPredicatesMatchByPositionOnly() {
        assertTrue(UserPosition.isKepalaLaboratorium("Kepala Laboratorium"))
        assertTrue(UserPosition.isKepalaLaboratorium("Kepala Lab TKJ"))
        assertFalse(UserPosition.isKepalaLaboratorium("Kepala Program"))
        assertTrue(UserPosition.isKepalaProgram("Kepala Program"))
        assertTrue(UserPosition.isKepalaProgram("Kaprog TKJ"))
        assertFalse(UserPosition.isKepalaProgram("Staff Lab"))
    }
}
