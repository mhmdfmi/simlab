package com.example.util

import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.WorkstationUnit
import java.util.Locale

data class AssetUnitQrTarget(
    val asset: Asset,
    val unitIndex: Int,
    val totalUnits: Int,
    val unitLabel: String = "",
    val serialNumber: String = "",
    val conditionCode: String = "",
    val uniqueUnitId: String
) {
    val safeUnitIndex: Int get() = unitIndex.coerceAtLeast(1)
    val safeTotalUnits: Int get() = maxOf(totalUnits, safeUnitIndex)
    val unitBadgeText: String get() = "Unit $safeUnitIndex/$safeTotalUnits"

    val displayUnitMeta: String
        get() = listOf(unitLabel.trim(), serialNumber.trim())
            .filter { it.isNotBlank() }
            .joinToString(" • ")

    val selectionKey: String
        get() = "${asset.id.ifBlank { asset.code }}::${safeUnitIndex}::${uniqueUnitId}"
}

data class LoanUnitQrTarget(
    val loan: EquipmentLoan,
    val uniqueLoanCode: String,
    val itemIndex: Int,
    val item: LoanItem,
    val unitIndex: Int,
    val totalUnits: Int,
    val uniqueUnitId: String
) {
    val safeUnitIndex: Int get() = unitIndex.coerceAtLeast(1)
    val safeTotalUnits: Int get() = maxOf(totalUnits, safeUnitIndex)
    val unitBadgeText: String get() = "Unit $safeUnitIndex/$safeTotalUnits"
    val selectionKey: String get() = "${loan.id}::I${itemIndex}::U${safeUnitIndex}::${uniqueUnitId}"
}

data class BookingQrTarget(
    val booking: LabBooking,
    val uniqueBookingCode: String
)

object QrLabelIdentityBuilder {

    private val NON_ALNUM_DASH = Regex("[^A-Z0-9-]+")
    private val DIGIT_SUFFIX = Regex("(\\d+)$")

    fun sanitizeToken(raw: String, fallback: String): String {
        val cleaned = raw.trim()
            .uppercase(Locale.ROOT)
            .replace(" ", "-")
            .replace(NON_ALNUM_DASH, "-")
            .trim('-')
        return cleaned.ifBlank { fallback }
    }

    fun shortDeterministicId(rawId: String, fallbackParts: String): String {
        val source = rawId.trim().ifBlank { fallbackParts.trim() }
        val clean = sanitizeToken(source, "")
        if (clean.length in 6..12) return clean
        val hashHex = (source.hashCode().toLong() and 0xFFFFFFFFL)
            .toString(36)
            .uppercase(Locale.ROOT)
            .padStart(6, '0')
            .takeLast(6)
        return if (clean.length > 12) {
            "${clean.take(4)}${hashHex.takeLast(4)}"
        } else {
            "ID$hashHex"
        }
    }

    private fun naturalUnitComparator(): Comparator<WorkstationUnit> = Comparator { a, b ->
        val labelA = a.unitLabel.trim().uppercase(Locale.ROOT)
        val labelB = b.unitLabel.trim().uppercase(Locale.ROOT)
        val prefixA = labelA.replace(DIGIT_SUFFIX, "")
        val prefixB = labelB.replace(DIGIT_SUFFIX, "")
        if (prefixA == prefixB) {
            val numA = DIGIT_SUFFIX.find(labelA)?.value?.toLongOrNull()
            val numB = DIGIT_SUFFIX.find(labelB)?.value?.toLongOrNull()
            if (numA != null && numB != null && numA != numB) {
                return@Comparator numA.compareTo(numB)
            }
        }
        labelA.compareTo(labelB)
    }

    fun buildAssetUniqueUnitId(
        asset: Asset,
        unitIndex: Int,
        totalUnits: Int,
        unitLabel: String = ""
    ): String {
        val codeToken = sanitizeToken(
            asset.code.ifBlank { asset.id.take(8) },
            "AST"
        ).take(18)
        val padWidth = maxOf(2, totalUnits.coerceAtLeast(1).toString().length)
        val unitNum = unitIndex.coerceAtLeast(1).toString().padStart(padWidth, '0')
        val cleanLabel = sanitizeToken(unitLabel, "").take(10)
        return if (cleanLabel.isNotBlank()) {
            "$codeToken-U$unitNum-$cleanLabel"
        } else {
            "$codeToken-U$unitNum"
        }
    }

    fun expandAssetUnits(
        asset: Asset,
        workstations: List<WorkstationUnit> = emptyList()
    ): List<AssetUnitQrTarget> {
        val matchedWs = workstations.filter { ws ->
            when {
                asset.id.isNotBlank() && ws.assetId.isNotBlank() -> ws.assetId == asset.id
                asset.code.isNotBlank() ->
                    ws.assetCode.equals(asset.code, ignoreCase = true) &&
                        (asset.labId.isBlank() || ws.labId.equals(asset.labId, ignoreCase = true))
                else -> false
            }
        }.sortedWith(naturalUnitComparator())

        val totalUnits = maxOf(asset.totalStock, matchedWs.size, 1)
        return (1..totalUnits).map { idx ->
            val ws = matchedWs.getOrNull(idx - 1)
            val label = ws?.unitLabel?.trim().orEmpty()
            val serial = ws?.serialNumber?.trim().orEmpty()
            val cond = ws?.condition?.ifBlank { asset.condition } ?: asset.condition
            AssetUnitQrTarget(
                asset = asset,
                unitIndex = idx,
                totalUnits = totalUnits,
                unitLabel = label,
                serialNumber = serial,
                conditionCode = cond,
                uniqueUnitId = buildAssetUniqueUnitId(asset, idx, totalUnits, label)
            )
        }
    }

    fun expandAssetsToUnits(
        assets: List<Asset>,
        workstations: List<WorkstationUnit> = emptyList()
    ): List<AssetUnitQrTarget> {
        val wsByAssetId = workstations
            .filter { it.assetId.isNotBlank() }
            .groupBy { it.assetId }
        val wsByAssetCode = workstations
            .filter { it.assetId.isBlank() && it.assetCode.isNotBlank() }
            .groupBy { "${it.labId.trim().uppercase(Locale.ROOT)}::${it.assetCode.trim().uppercase(Locale.ROOT)}" }

        return assets.flatMap { asset ->
            val matched = when {
                asset.id.isNotBlank() && wsByAssetId.containsKey(asset.id) -> wsByAssetId[asset.id].orEmpty()
                asset.code.isNotBlank() -> {
                    val key = "${asset.labId.trim().uppercase(Locale.ROOT)}::${asset.code.trim().uppercase(Locale.ROOT)}"
                    wsByAssetCode[key].orEmpty()
                }
                else -> emptyList()
            }
            expandAssetUnits(asset, matched)
        }
    }

    fun buildUniqueLoanCode(loan: EquipmentLoan, prefix: String = "PNJ"): String {
        val cleanPrefix = sanitizeToken(prefix, "PNJ").take(6)
        val cleanLab = sanitizeToken(loan.labId, "LAB").take(8)
        val shortId = shortDeterministicId(
            loan.id,
            "${loan.labId}|${loan.borrowerName}|${loan.loanDate?.seconds ?: 0L}|${loan.items.size}"
        )
        return "$cleanPrefix-$cleanLab-$shortId"
    }

    fun buildLoanUnitTargets(
        loan: EquipmentLoan,
        prefix: String = "PNJ"
    ): List<LoanUnitQrTarget> {
        val loanCode = buildUniqueLoanCode(loan, prefix)
        if (loan.items.isEmpty()) return emptyList()
        return loan.items.flatMapIndexed { itemIdx, item ->
            val totalQty = item.quantity.coerceAtLeast(1)
            val padItem = (itemIdx + 1).toString().padStart(2, '0')
            val padWidth = maxOf(2, totalQty.toString().length)
            (1..totalQty).map { unitIdx ->
                val padUnit = unitIdx.toString().padStart(padWidth, '0')
                LoanUnitQrTarget(
                    loan = loan,
                    uniqueLoanCode = loanCode,
                    itemIndex = itemIdx + 1,
                    item = item,
                    unitIndex = unitIdx,
                    totalUnits = totalQty,
                    uniqueUnitId = "$loanCode-I$padItem-U$padUnit"
                )
            }
        }
    }

    fun buildUniqueBookingCode(booking: LabBooking, prefix: String = "BKG"): String {
        val cleanPrefix = sanitizeToken(prefix, "BKG").take(6)
        val cleanLab = sanitizeToken(booking.labId, "LAB").take(8)
        val shortId = shortDeterministicId(
            booking.id,
            "${booking.labId}|${booking.borrowerName}|${booking.dateString}|${booking.lessonHour}|${booking.startTime?.seconds ?: 0L}"
        )
        return "$cleanPrefix-$cleanLab-$shortId"
    }

    fun buildBookingQrTarget(booking: LabBooking, prefix: String = "BKG"): BookingQrTarget =
        BookingQrTarget(
            booking = booking,
            uniqueBookingCode = buildUniqueBookingCode(booking, prefix)
        )
}
