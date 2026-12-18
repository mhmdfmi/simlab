package com.example.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test
import com.example.data.repository.inventory.InventoryCodeHelper

class InventoryCodeHelperTest {

    @Test
    fun computeNextAssetCode_reusesLowestEmptySlot_andIgnoresOtherFormats() {
        assertEquals("AST-TIK-001", InventoryCodeHelper.computeNextAssetCode("TIK", emptyList()))
        assertEquals(
            "AST-TIK-001",
            InventoryCodeHelper.computeNextAssetCode("TIK", listOf("AST-TIK-002", "AST-TIK-003"))
        )
        assertEquals(
            "AST-TIK-002",
            InventoryCodeHelper.computeNextAssetCode("tik", listOf("AST-TIK-001", "AST-TIK-003", "CUSTOM-01"))
        )
        assertEquals(
            "AST-TIK-004",
            InventoryCodeHelper.computeNextAssetCode("TIK", listOf("AST-TIK-001", "AST-TIK-002", "AST-TIK-003"))
        )
    }

    @Test
    fun parseLabAssetSequence_matchesOnlyTargetLabStandardCodes() {
        assertEquals(1, InventoryCodeHelper.parseLabAssetSequence("TIK", "AST-TIK-001"))
        assertEquals(12, InventoryCodeHelper.parseLabAssetSequence("tik", "ast-tik-012"))
        assertEquals(null, InventoryCodeHelper.parseLabAssetSequence("TIK", "AST-TKJ1-001"))
        assertEquals(null, InventoryCodeHelper.parseLabAssetSequence("TIK", "CUSTOM-RTR-1"))
    }
}
