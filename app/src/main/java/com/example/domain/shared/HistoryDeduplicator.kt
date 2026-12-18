package com.example.domain.shared

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AuditLog
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabDocument
import com.example.util.RecordSortOrder
import com.example.util.RecordSortUtils

/**
 * Domain helper untuk menjamin tidak ada duplikasi entitas pada hasil penggabungan
 * stream Firestore (chunked whereIn) maupun pada daftar riwayat / arsip / audit.
 */
object HistoryDeduplicator {

    fun deduplicateAndSortBookings(
        bookings: List<LabBooking>,
        sortOrder: RecordSortOrder = RecordSortOrder.NEWEST
    ): List<LabBooking> {
        val distinct = bookings.distinctBy {
            it.id.ifBlank { "${it.labId}_${it.dateString}_${it.dayOfWeek}_${it.lessonHour}_${it.createdAt?.seconds}" }
        }
        return RecordSortUtils.sortByTimestamp(distinct, sortOrder) {
            it.archivedAt?.seconds ?: it.startTime?.seconds ?: it.createdAt?.seconds ?: 0L
        }
    }

    fun deduplicateAndSortLoans(
        loans: List<EquipmentLoan>,
        sortOrder: RecordSortOrder = RecordSortOrder.NEWEST
    ): List<EquipmentLoan> {
        val distinct = loans.distinctBy {
            it.id.ifBlank { "${it.labId}_${it.borrowerName}_${it.loanDate?.seconds}_${it.createdAt?.seconds}" }
        }
        return RecordSortUtils.sortByTimestamp(distinct, sortOrder) {
            it.returnedAt?.seconds ?: it.archivedAt?.seconds ?: it.loanDate?.seconds ?: it.createdAt?.seconds ?: 0L
        }
    }

    fun deduplicateAndSortAssets(
        assets: List<Asset>,
        sortOrder: RecordSortOrder = RecordSortOrder.NEWEST
    ): List<Asset> {
        val distinct = assets.distinctBy { it.id.ifBlank { "${it.labId}_${it.code}" } }
        return RecordSortUtils.sortAssets(distinct, sortOrder)
    }

    fun deduplicateReports(reports: List<DamageReport>): List<DamageReport> {
        return reports
            .distinctBy { it.id.ifBlank { "${it.labId}_${it.assetId}_${it.createdAt?.seconds}" } }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

    fun deduplicateDocuments(documents: List<LabDocument>): List<LabDocument> {
        return documents
            .distinctBy { it.id.ifBlank { "${it.labId}_${it.folderId}_${it.title}_${it.fileName}" } }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

    fun deduplicateAuditLogs(logs: List<AuditLog>): List<AuditLog> {
        val byId = logs.distinctBy {
            it.id.ifBlank { "${it.actorId}|${it.action}|${it.entityType}|${it.entityId}|${it.labId}|${it.details}|${it.createdAt?.seconds}" }
        }
        val seenTemporal = mutableSetOf<String>()
        return byId
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            .filter { log ->
                val sec = log.createdAt?.seconds ?: return@filter true
                val key = "${log.actorId}|${log.action}|${log.entityType}|${log.entityId}|${log.labId}|${log.details.take(80)}|${sec / 2L}"
                seenTemporal.add(key)
            }
    }
}
