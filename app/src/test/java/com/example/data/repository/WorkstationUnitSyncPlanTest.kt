package com.example.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.data.repository.inventory.WorkstationRepository

class WorkstationUnitSyncPlanTest {

    @Test
    fun suggestUnitPrefix_detectsCommonEquipmentCategories() {
        assertEquals("PC", WorkstationRepository.suggestUnitPrefix("PC Client Siswa", "Komputer"))
        assertEquals("PC", WorkstationRepository.suggestUnitPrefix("Workstation Lab 1", ""))
        assertEquals("LAP", WorkstationRepository.suggestUnitPrefix("Laptop Guru", "Notebook"))
        assertEquals("RTR", WorkstationRepository.suggestUnitPrefix("Router Mikrotik RB4011", "Jaringan"))
        assertEquals("SWT", WorkstationRepository.suggestUnitPrefix("Switch Cisco 24 Port", ""))
        assertEquals("UNIT", WorkstationRepository.suggestUnitPrefix("Meja Praktikum", "Furnitur"))
    }

    @Test
    fun planUnitDelta_generates30PcUnitsOnFreshAsset() {
        val plan = WorkstationRepository.planUnitDelta(
            existingLabels = emptyList(),
            targetCount = 30,
            prefix = "PC"
        )

        assertEquals(30, plan.labelsToCreate.size)
        assertEquals(0, plan.excessCountToRemove)
        assertEquals("PC-01", plan.labelsToCreate.first())
        assertEquals("PC-30", plan.labelsToCreate.last())
    }

    @Test
    fun planUnitDelta_padsToThreeDigitsForLargeBatchesAndAppendsSequentially() {
        val existing = (1..30).map { WorkstationRepository.formatUnitLabel("PC", it) }
        val expanded = WorkstationRepository.planUnitDelta(
            existingLabels = existing,
            targetCount = 120,
            prefix = "PC"
        )

        assertEquals(90, expanded.labelsToCreate.size)
        assertEquals("PC-031", expanded.labelsToCreate.first())
        assertEquals("PC-120", expanded.labelsToCreate.last())
    }

    @Test
    fun planUnitDelta_detectsExcessUnitsWhenStockDecreases() {
        val existing = (1..30).map { WorkstationRepository.formatUnitLabel("PC", it) }
        val shrunk = WorkstationRepository.planUnitDelta(
            existingLabels = existing,
            targetCount = 24,
            prefix = "PC"
        )

        assertTrue(shrunk.labelsToCreate.isEmpty())
        assertEquals(6, shrunk.excessCountToRemove)
    }

    @Test
    fun naturalUnitComparator_sortsNumericSuffixesInHumanOrder() {
        val unsorted = listOf("PC-10", "PC-02", "PC-01", "PC-20", "PC-03")
        val sorted = unsorted.sortedWith(WorkstationRepository.naturalUnitComparator())
        assertEquals(listOf("PC-01", "PC-02", "PC-03", "PC-10", "PC-20"), sorted)
    }
}
