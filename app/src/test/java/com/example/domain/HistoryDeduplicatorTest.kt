package com.example.domain

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AuditLog
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabDocument
import com.example.util.RecordSortOrder
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Test
import com.example.domain.shared.HistoryDeduplicator

class HistoryDeduplicatorTest {

    @Test
    fun deduplicateAndSortBookings_removesDuplicateIdsAndCompositeKeys_andRespectsSortOrder() {
        val older = LabBooking(
            id = "b1",
            labId = "TKJ1",
            createdAt = Timestamp(1000L, 0),
            startTime = Timestamp(1000L, 0)
        )
        val duplicateId = older.copy(purpose = "Duplicate Copy")
        val newer = LabBooking(
            id = "b2",
            labId = "TKJ1",
            createdAt = Timestamp(2000L, 0),
            startTime = Timestamp(2000L, 0)
        )
        val blankIdA = LabBooking(
            id = "",
            labId = "TKJ2",
            dateString = "2026-11-18",
            dayOfWeek = "Rabu",
            lessonHour = "08:00 - 10:00",
            createdAt = Timestamp(1500L, 0)
        )
        val blankIdDup = blankIdA.copy()

        val newestFirst = HistoryDeduplicator.deduplicateAndSortBookings(
            listOf(older, duplicateId, newer, blankIdA, blankIdDup),
            RecordSortOrder.NEWEST
        )
        assertEquals(listOf("b2", "", "b1"), newestFirst.map { it.id })

        val oldestFirst = HistoryDeduplicator.deduplicateAndSortBookings(
            listOf(older, newer),
            RecordSortOrder.OLDEST
        )
        assertEquals(listOf("b1", "b2"), oldestFirst.map { it.id })
    }

    @Test
    fun deduplicateAndSortLoansAndAssets_collapseDuplicatesCorrectly() {
        val loans = listOf(
            EquipmentLoan(id = "l1", labId = "TKJ1", loanDate = Timestamp(100L, 0)),
            EquipmentLoan(id = "l1", labId = "TKJ1", loanDate = Timestamp(100L, 0)),
            EquipmentLoan(id = "l2", labId = "TKJ1", returnedAt = Timestamp(500L, 0))
        )
        assertEquals(
            listOf("l2", "l1"),
            HistoryDeduplicator.deduplicateAndSortLoans(loans, RecordSortOrder.NEWEST).map { it.id }
        )

        val assets = listOf(
            Asset(id = "a1", labId = "TKJ1", code = "AST-TKJ1-001", createdAt = Timestamp(100L, 0)),
            Asset(id = "a1", labId = "TKJ1", code = "AST-TKJ1-001", createdAt = Timestamp(100L, 0)),
            Asset(id = "a2", labId = "TKJ1", code = "AST-TKJ1-002", createdAt = Timestamp(200L, 0))
        )
        assertEquals(
            listOf("a2", "a1"),
            HistoryDeduplicator.deduplicateAndSortAssets(assets, RecordSortOrder.NEWEST).map { it.id }
        )
    }

    @Test
    fun deduplicateAuditLogs_suppressesDoubleClicksWithinThreeSecondWindow_andKeepsDistinctEvents() {
        val logs = listOf(
            AuditLog(
                id = "log-1",
                actorId = "u1",
                action = "CREATE",
                entityType = "LAB_BOOKING",
                entityId = "b1",
                labId = "TKJ1",
                createdAt = Timestamp(300L, 0)
            ),
            AuditLog(
                id = "log-2",
                actorId = "u1",
                action = "CREATE",
                entityType = "LAB_BOOKING",
                entityId = "b1",
                labId = "TKJ1",
                createdAt = Timestamp(301L, 0)
            ),
            AuditLog(
                id = "log-3",
                actorId = "u1",
                action = "CREATE",
                entityType = "LAB_BOOKING",
                entityId = "b1",
                labId = "TKJ1",
                createdAt = Timestamp(306L, 0)
            ),
            AuditLog(
                id = "log-1",
                actorId = "u1",
                action = "CREATE",
                entityType = "LAB_BOOKING",
                entityId = "b1",
                labId = "TKJ1",
                createdAt = Timestamp(300L, 0)
            )
        )

        val deduped = HistoryDeduplicator.deduplicateAuditLogs(logs)
        assertEquals(listOf("log-3", "log-2"), deduped.map { it.id })
    }

    @Test
    fun deduplicateReportsAndDocuments_removeDuplicates() {
        val reports = listOf(
            DamageReport(id = "r1", labId = "TKJ1", createdAt = Timestamp(10L, 0)),
            DamageReport(id = "r1", labId = "TKJ1", createdAt = Timestamp(10L, 0)),
            DamageReport(id = "r2", labId = "TKJ2", createdAt = Timestamp(20L, 0))
        )
        assertEquals(listOf("r2", "r1"), HistoryDeduplicator.deduplicateReports(reports).map { it.id })

        val docs = listOf(
            LabDocument(id = "d1", labId = "TKJ1", title = "SOP 1", createdAt = Timestamp(10L, 0)),
            LabDocument(id = "d1", labId = "TKJ1", title = "SOP 1", createdAt = Timestamp(10L, 0)),
            LabDocument(id = "d2", labId = "TKJ1", title = "SOP 2", createdAt = Timestamp(30L, 0))
        )
        assertEquals(listOf("d2", "d1"), HistoryDeduplicator.deduplicateDocuments(docs).map { it.id })
    }
}
