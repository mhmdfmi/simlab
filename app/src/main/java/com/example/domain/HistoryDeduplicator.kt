package com.example.domain

import com.example.data.model.Asset
import com.example.data.model.AuditLog
import com.example.data.model.DamageReport
import com.example.data.model.EquipmentLoan
import com.example.data.model.LabBooking
import com.example.data.model.LabDocument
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
        val byId = logs.distinctBy { it.id }
        // Lindungi terhadap pencatatan ganda identik dalam rentang <= 3 detik (double-click safety)
        val seenTemporal = mutableSetOf<String>()
        return byId
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
            .filter { log ->
                val sec = (log.createdAt?.seconds ?: 0L) / 3L
                val key = "${log.actorId}|${log.action}|${log.entityType}|${log.entityId}|${log.labId}|$sec"
                seenTemporal.add(key)
            }
    }
}
