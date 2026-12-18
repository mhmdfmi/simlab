package com.example.domain.inventory

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AuditLog
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.model.access.UserRole
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizeConditionString
import com.example.ui.theme.scopeSummaryFor
import com.example.ui.theme.shortLabelFor

enum class TimelineEventCategory {
    ALL,
    LOAN,
    DAMAGE,
    MAINTENANCE,
    WORKSTATION,
    AUDIT;

    fun label(lang: AppLanguage): String = when (this) {
        ALL -> SimlabStrings.all(lang)
        LOAN -> SimlabStrings.equipmentLoans(lang)
        DAMAGE -> SimlabStrings.pick(lang, "Kerusakan", "Damage")
        MAINTENANCE -> SimlabStrings.maintenance(lang)
        WORKSTATION -> SimlabStrings.pick(lang, "Unit PC", "Workstations")
        AUDIT -> SimlabStrings.pick(lang, "Audit & Opname", "Audit & Opname")
    }
}

data class AssetTimelineEvent(
    val id: String,
    val category: TimelineEventCategory,
    val timestampMs: Long,
    val title: String,
    val subtitle: String,
    val badgeText: String,
    val actorName: String = ""
)

object AssetTimelineAggregator {

    fun aggregate(
        asset: Asset,
        loans: List<EquipmentLoan>,
        reports: List<DamageReport>,
        maintenanceTasks: List<MaintenanceTask>,
        workstations: List<WorkstationUnit>,
        auditLogs: List<AuditLog>,
        opnameSessions: List<StockOpnameSession> = emptyList(),
        lang: AppLanguage = AppLanguage.INDONESIAN
    ): List<AssetTimelineEvent> {
        val events = mutableListOf<AssetTimelineEvent>()

        // 1. Equipment Loans involving this asset
        loans.forEach { loan ->
            val matchedItems = loan.items.filter { item ->
                (item.assetId.isNotBlank() && item.assetId == asset.id) ||
                    (asset.name.isNotBlank() &&
                        loan.labId.equals(asset.labId, ignoreCase = true) &&
                        item.assetName.equals(asset.name, ignoreCase = true))
            }
            if (matchedItems.isNotEmpty()) {
                val qty = matchedItems.sumOf { it.quantity }
                val ts = (loan.returnedAt ?: loan.loanDate ?: loan.createdAt)?.toDate()?.time ?: 0L
                val statusLabel = loan.loanStatus.labelFor(lang)
                events.add(
                    AssetTimelineEvent(
                        id = "loan_${loan.id}",
                        category = TimelineEventCategory.LOAN,
                        timestampMs = ts,
                        title = SimlabStrings.pick(
                            lang,
                            "Peminjaman oleh ${loan.borrowerName} ($qty unit)",
                            "Loaned to ${loan.borrowerName} (${SimlabStrings.unitCount(qty, lang)})"
                        ),
                        subtitle = loan.notes.ifBlank {
                            val condOut = localizeConditionString(matchedItems.first().conditionOut, lang)
                            SimlabStrings.pick(
                                lang,
                                "Kelas/Unit: ${loan.borrowerClass.ifBlank { "-" }} • Kondisi keluar: $condOut",
                                "Class/Unit: ${loan.borrowerClass.ifBlank { "-" }} • Condition out: $condOut"
                            )
                        },
                        badgeText = statusLabel,
                        actorName = loan.approvedByName.ifBlank { loan.createdByName }
                    )
                )
            }
        }

        // 2. Damage Reports referencing this asset
        reports.forEach { rep ->
            val matches = (rep.assetId.isNotBlank() && rep.assetId == asset.id) ||
                (rep.labId.equals(asset.labId, ignoreCase = true) && rep.assetName.equals(asset.name, ignoreCase = true))
            if (matches) {
                val ts = (rep.updatedAt ?: rep.createdAt)?.toDate()?.time ?: 0L
                events.add(
                    AssetTimelineEvent(
                        id = "rep_${rep.id}",
                        category = TimelineEventCategory.DAMAGE,
                        timestampMs = ts,
                        title = SimlabStrings.pick(
                            lang,
                            "Laporan Kerusakan (${rep.damageSeverity.labelFor(lang)})",
                            "Damage Report (${rep.damageSeverity.labelFor(lang)})"
                        ),
                        subtitle = buildString {
                            append(rep.description)
                            if (rep.actionTaken.isNotBlank()) {
                                append(" • ")
                                append(SimlabStrings.pick(lang, "Tindakan: ", "Action: "))
                                append(rep.actionTaken)
                            }
                        },
                        badgeText = rep.reportStatus.labelFor(lang),
                        actorName = rep.reporterName
                    )
                )
            }
        }

        // 3. Maintenance Tasks targeting this asset or whole lab
        maintenanceTasks.forEach { task ->
            val matchesAsset = (task.assetId.isNotBlank() && task.assetId == asset.id) ||
                (task.labId.equals(asset.labId, ignoreCase = true) && task.scopeType == "LAB_WIDE")
            if (matchesAsset) {
                val ts = task.completedAtMs.takeIf { it > 0L }
                    ?: task.scheduledAtMs.takeIf { it > 0L }
                    ?: (task.updatedAt ?: task.createdAt)?.toDate()?.time
                    ?: 0L
                events.add(
                    AssetTimelineEvent(
                        id = "maint_${task.id}",
                        category = TimelineEventCategory.MAINTENANCE,
                        timestampMs = ts,
                        title = "${task.title} (${task.typeEnum.labelFor(lang)})",
                        subtitle = buildString {
                            append(task.scopeSummaryFor(lang))
                            if (task.technicianNotes.isNotBlank()) {
                                append(" • ")
                                append(task.technicianNotes)
                            }
                        },
                        badgeText = task.effectiveStatus().labelFor(lang),
                        actorName = task.completedByName.ifBlank { task.createdByName }
                    )
                )
            }
        }

        // 4. Workstation Unit updates
        workstations.filter { it.assetId == asset.id }.forEach { unit ->
            val ts = unit.lastMaintenanceAtMs.takeIf { it > 0L }
                ?: (unit.updatedAt ?: unit.createdAt)?.toDate()?.time
                ?: 0L
            events.add(
                AssetTimelineEvent(
                    id = "ws_${unit.id}",
                    category = TimelineEventCategory.WORKSTATION,
                    timestampMs = ts,
                    title = SimlabStrings.pick(
                        lang,
                        "Unit ${unit.unitLabel} — ${unit.unitCondition.labelFor(lang)}",
                        "Unit ${unit.unitLabel} — ${unit.unitCondition.labelFor(lang)}"
                    ),
                    subtitle = listOf(unit.specsSummary, unit.notes, unit.serialNumber.takeIf { it.isNotBlank() }?.let { "SN: $it" }.orEmpty())
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                        .ifBlank { SimlabStrings.pick(lang, "Unit terdaftar", "Registered unit") },
                    badgeText = unit.unitCondition.labelFor(lang),
                    actorName = ""
                )
            )
        }

        // 5. Audit Logs touching this asset
        auditLogs.filter { log ->
            log.entityId == asset.id ||
                (asset.code.isNotBlank() && log.details.contains(asset.code, ignoreCase = true)) ||
                (asset.name.isNotBlank() && log.labId.equals(asset.labId, ignoreCase = true) && log.details.contains(asset.name, ignoreCase = true))
        }.forEach { log ->
            val ts = log.createdAt?.toDate()?.time ?: 0L
            events.add(
                AssetTimelineEvent(
                    id = "audit_${log.id}",
                    category = TimelineEventCategory.AUDIT,
                    timestampMs = ts,
                    title = "${log.action} (${log.entityType})",
                    subtitle = log.details,
                    badgeText = if (log.actorRole.isBlank()) "LOG" else UserRole.fromCode(log.actorRole).shortLabelFor(lang),
                    actorName = log.actorName
                )
            )
        }

        // 6. Stock Opname sessions in same lab
        opnameSessions.filter { it.labId.equals(asset.labId, ignoreCase = true) }.forEach { session ->
            val ts = (session.finalizedAt ?: session.updatedAt ?: session.createdAt)?.toDate()?.time ?: 0L
            events.add(
                AssetTimelineEvent(
                    id = "opname_${session.id}",
                    category = TimelineEventCategory.AUDIT,
                    timestampMs = ts,
                    title = SimlabStrings.pick(
                        lang,
                        "Stock Opname: ${session.title}",
                        "Stock Opname: ${session.title}"
                    ),
                    subtitle = SimlabStrings.pick(
                        lang,
                        "Periode ${session.periodLabel.ifBlank { "-" }} • ${session.checkedItems}/${session.totalItems} item diperiksa",
                        "Period ${session.periodLabel.ifBlank { "-" }} • ${session.checkedItems}/${session.totalItems} items checked"
                    ),
                    badgeText = session.sessionStatus.labelFor(lang),
                    actorName = session.finalizedByName.ifBlank { session.createdByName }
                )
            )
        }

        return events.sortedWith(
            compareByDescending<AssetTimelineEvent> { it.timestampMs }
                .thenBy { it.id }
        )
    }
}
