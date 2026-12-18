package com.example.data.repository.procurement

import com.example.data.model.procurement.ProcurementApprovalMode
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementTimelineEntry
import com.example.domain.procurement.ProcurementWorkflow
import com.google.firebase.Timestamp

internal object ProcurementRecordMapper {

    fun buildInitialApprovalsWithTimestamp(
        creatorRole: String,
        uid: String,
        name: String,
        nip: String,
        position: String,
        nowTs: Timestamp,
        approvalMode: ProcurementApprovalMode = ProcurementApprovalMode.REQUIRED_BOTH
    ): Map<String, ProcurementStage> {
        val base = ProcurementWorkflow.initialApprovalsForMode(
            creatorRole = creatorRole,
            uid = uid,
            name = name,
            nip = nip,
            position = position,
            approvalMode = approvalMode
        )
        return base.mapValues { (_, stage) ->
            if (stage.state in setOf(
                    ProcurementStageState.APPROVED.code,
                    ProcurementStageState.SKIPPED.code,
                    ProcurementStageState.AUTO_PASSED_24H.code
                )
            ) {
                stage.copy(at = nowTs)
            } else {
                stage
            }
        }
    }

    fun sanitizeItems(items: List<ProcurementItem>): List<ProcurementItem> {
        return items.map { item ->
            item.copy(
                name = item.name.trim().take(120),
                itemType = item.itemType.trim().uppercase(),
                categoryId = item.categoryId.trim().take(128),
                category = item.category.trim().take(60),
                quantity = item.quantity.coerceIn(ProcurementWorkflow.MIN_QTY, ProcurementWorkflow.MAX_QTY),
                unit = item.unit.trim().take(30).ifBlank { "unit" },
                estUnitPrice = item.estUnitPrice.coerceAtLeast(0L),
                specification = item.specification.trim().take(300),
                storeLocation = item.storeLocation.trim().take(500),
                notes = item.notes.trim().take(300)
            )
        }
    }

    fun itemToMap(item: ProcurementItem): Map<String, Any> = mapOf(
        "name" to item.name,
        "itemType" to item.itemType,
        "categoryId" to item.categoryId,
        "category" to item.category,
        "quantity" to item.quantity,
        "unit" to item.unit,
        "estUnitPrice" to item.estUnitPrice,
        "specification" to item.specification,
        "storeLocation" to item.storeLocation,
        "notes" to item.notes
    )

    fun stageToMap(stage: ProcurementStage): Map<String, Any?> = mapOf(
        "state" to stage.state,
        "byUid" to stage.byUid,
        "byName" to stage.byName,
        "byRole" to stage.byRole,
        "at" to stage.at,
        "note" to stage.note,
        "byNip" to stage.byNip,
        "byPosition" to stage.byPosition
    )

    fun timelineToMap(entry: ProcurementTimelineEntry): Map<String, Any?> = mapOf(
        "action" to entry.action,
        "byUid" to entry.byUid,
        "byName" to entry.byName,
        "byRole" to entry.byRole,
        "at" to entry.at,
        "note" to entry.note
    )

    fun sortRequestsDesc(items: List<ProcurementRequest>): List<ProcurementRequest> {
        return items
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<ProcurementRequest> {
                    it.updatedAt?.seconds ?: it.createdAt?.seconds ?: it.submittedAt?.seconds ?: 0L
                }.thenByDescending { it.requestNo }
            )
    }

    fun localizedValidationMessage(code: String): String {
        val base = code.substringBefore(':')
        return when (base) {
            "LAB_REQUIRED" -> "Ruang Lab wajib dipilih."
            "TITLE_INVALID" -> "Judul pengajuan harus 3-120 karakter."
            "REASON_TOO_LONG" -> "Alasan pengajuan maksimal 1000 karakter."
            "ITEMS_COUNT_INVALID" -> "Pengajuan harus berisi 1-30 item."
            "ITEM_NAME_INVALID" -> "Nama item wajib diisi (maks 120 karakter)."
            "ITEM_TYPE_INVALID" -> "Jenis item harus Alat atau Bahan."
            "ITEM_QTY_INVALID" -> "Jumlah item harus antara 1 dan 100.000."
            "ITEM_UNIT_INVALID" -> "Satuan item wajib diisi."
            "ITEM_PRICE_INVALID" -> "Estimasi harga tidak boleh negatif."
            else -> "Data pengajuan belum valid."
        }
    }
}
