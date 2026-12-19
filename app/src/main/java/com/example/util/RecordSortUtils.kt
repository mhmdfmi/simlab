package com.example.util

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AuditLog
import com.example.data.model.booking.BookingStatus
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.DamageSeverity
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabDocument
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.OpnameItemCheckStatus
import com.example.data.model.inventory.OpnameSessionStatus
import com.example.data.model.inventory.StockOpnameItem
import com.example.data.model.inventory.StockOpnameSession
import com.example.domain.inventory.AssetStockPolicy
import com.google.firebase.Timestamp

enum class RecordSortOrder(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama");

    fun toggled(): RecordSortOrder = if (this == NEWEST) OLDEST else NEWEST
}

enum class AssetSortOption(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    NAME_ASC("Nama A–Z"),
    CODE_ASC("Kode Aset"),
    AVAILABLE_DESC("Tersedia Terbanyak"),
    AVAILABLE_ASC("Tersedia Tersedikit"),
    HEAVY_DAMAGE_DESC("Rusak Berat Terbanyak"),
    MINOR_DAMAGE_DESC("Rusak Ringan Terbanyak"),
    NONACTIVE_DESC("Nonaktif / Hilang Terbanyak")
}

enum class OperationalSortOption(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    URGENT_FIRST("Prioritas / Mendesak"),
    NAME_ASC("Nama / Subjek A–Z"),
    LAB_ASC("Ruang Lab A–Z")
}

enum class BookingSortOption(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    URGENT_FIRST("Prioritas / Mendesak"),
    NAME_ASC("Nama / Subjek A–Z"),
    LAB_ASC("Ruang Lab A–Z"),
    LAB_DESC("Ruang Lab Z–A");

    val isLabSort: Boolean
        get() = this == LAB_ASC || this == LAB_DESC
}

enum class DocumentSortOption(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    NAME_ASC("Nama A–Z"),
    SIZE_DESC("Ukuran Terbesar")
}

enum class DocumentFileTypeFilter(val label: String) {
    ALL("Semua Tipe"),
    PDF("PDF"),
    IMAGE("Gambar"),
    OFFICE("Dokumen Kantor"),
    OTHER("Lainnya")
}

object RecordSortUtils {
    private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp")
    private val OFFICE_EXTS = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv")

    fun matchesDocumentFileType(doc: LabDocument, filter: DocumentFileTypeFilter): Boolean {
        if (filter == DocumentFileTypeFilter.ALL) return true
        val ext = doc.fileExtension
        val mime = doc.mimeType.lowercase()
        val isPdf = ext == "pdf" || mime == "application/pdf"
        val isImage = ext in IMAGE_EXTS || mime.startsWith("image/")
        val isOffice = ext in OFFICE_EXTS ||
            mime.startsWith("text/") ||
            mime.contains("word") ||
            mime.contains("excel") ||
            mime.contains("spreadsheet") ||
            mime.contains("powerpoint") ||
            mime.contains("presentation")
        return when (filter) {
            DocumentFileTypeFilter.ALL -> true
            DocumentFileTypeFilter.PDF -> isPdf
            DocumentFileTypeFilter.IMAGE -> isImage
            DocumentFileTypeFilter.OFFICE -> isOffice
            DocumentFileTypeFilter.OTHER -> !isPdf && !isImage && !isOffice
        }
    }

    fun sortDocuments(docs: List<LabDocument>, option: DocumentSortOption): List<LabDocument> {
        val comparator = when (option) {
            DocumentSortOption.NEWEST -> Comparator<LabDocument> { a, b ->
                val timeCmp = b.createdAt.epochMillis().compareTo(a.createdAt.epochMillis())
                if (timeCmp != 0) timeCmp else a.title.compareTo(b.title, ignoreCase = true)
            }
            DocumentSortOption.OLDEST -> Comparator { a, b ->
                val timeCmp = a.createdAt.epochMillis().compareTo(b.createdAt.epochMillis())
                if (timeCmp != 0) timeCmp else a.title.compareTo(b.title, ignoreCase = true)
            }
            DocumentSortOption.NAME_ASC -> compareBy<LabDocument>(
                { it.title.lowercase() },
                { it.fileName.lowercase() }
            )
            DocumentSortOption.SIZE_DESC -> compareByDescending<LabDocument> { it.fileSizeBytes }
                .thenBy { it.title.lowercase() }
        }
        return docs.sortedWith(comparator)
    }

    private fun Timestamp?.epochMillis(): Long =
        if (this == null) 0L else (seconds * 1_000L + nanoseconds / 1_000_000L)

    fun assetSortMillis(asset: Asset): Long {
        val created = asset.createdAt.epochMillis()
        if (created > 0L) return created
        return asset.updatedAt.epochMillis()
    }

    fun bookingSortMillis(booking: LabBooking): Long {
        val created = booking.createdAt.epochMillis()
        if (created > 0L) return created
        val start = booking.startTime.epochMillis()
        if (start > 0L) return start
        return booking.updatedAt.epochMillis()
    }

    fun loanSortMillis(loan: EquipmentLoan): Long {
        val created = loan.createdAt.epochMillis()
        if (created > 0L) return created
        val loaned = loan.loanDate.epochMillis()
        if (loaned > 0L) return loaned
        return loan.updatedAt.epochMillis()
    }

    fun sortAssets(assets: List<Asset>, sortOrder: RecordSortOrder): List<Asset> {
        return sortAssets(
            assets = assets,
            option = if (sortOrder == RecordSortOrder.NEWEST) AssetSortOption.NEWEST else AssetSortOption.OLDEST
        )
    }

    fun sortAssets(
        assets: List<Asset>,
        option: AssetSortOption,
        activeLoans: List<EquipmentLoan>? = null
    ): List<Asset> {
        val comparator = when (option) {
            AssetSortOption.NEWEST -> Comparator<Asset> { a, b ->
                val timeCmp = assetSortMillis(b).compareTo(assetSortMillis(a))
                if (timeCmp != 0) timeCmp else b.code.compareTo(a.code, ignoreCase = true)
            }
            AssetSortOption.OLDEST -> Comparator { a, b ->
                val timeCmp = assetSortMillis(a).compareTo(assetSortMillis(b))
                if (timeCmp != 0) timeCmp else a.code.compareTo(b.code, ignoreCase = true)
            }
            AssetSortOption.NAME_ASC -> compareBy<Asset>(
                { it.name.lowercase() },
                { it.code.lowercase() }
            )
            AssetSortOption.CODE_ASC -> compareBy<Asset>(
                { it.code.lowercase() },
                { it.name.lowercase() }
            )
            AssetSortOption.AVAILABLE_DESC -> compareByDescending<Asset> {
                AssetStockPolicy.effectiveAvailableStock(it, activeLoans)
            }.thenBy { it.name.lowercase() }
            AssetSortOption.AVAILABLE_ASC -> compareBy<Asset> {
                AssetStockPolicy.effectiveAvailableStock(it, activeLoans)
            }.thenBy { it.name.lowercase() }
            AssetSortOption.HEAVY_DAMAGE_DESC -> compareByDescending<Asset> {
                AssetStockPolicy.heavyDamageUnits(it)
            }.thenByDescending {
                AssetStockPolicy.nonActiveOrLostUnits(it)
            }.thenBy { it.name.lowercase() }
            AssetSortOption.MINOR_DAMAGE_DESC -> compareByDescending<Asset> {
                AssetStockPolicy.minorDamageUnits(it)
            }.thenBy { it.name.lowercase() }
            AssetSortOption.NONACTIVE_DESC -> compareByDescending<Asset> {
                AssetStockPolicy.nonActiveOrLostUnits(it)
            }.thenBy { it.name.lowercase() }
        }
        return assets.sortedWith(comparator)
    }

    fun sortBookings(bookings: List<LabBooking>, sortOrder: RecordSortOrder): List<LabBooking> {
        return sortBookings(
            bookings = bookings,
            option = if (sortOrder == RecordSortOrder.NEWEST) OperationalSortOption.NEWEST else OperationalSortOption.OLDEST
        )
    }

    fun sortBookings(bookings: List<LabBooking>, option: OperationalSortOption): List<LabBooking> {
        val comparator = when (option) {
            OperationalSortOption.NEWEST -> Comparator<LabBooking> { a, b ->
                val timeCmp = bookingSortMillis(b).compareTo(bookingSortMillis(a))
                if (timeCmp != 0) timeCmp else b.dateString.compareTo(a.dateString)
            }
            OperationalSortOption.OLDEST -> Comparator { a, b ->
                val timeCmp = bookingSortMillis(a).compareTo(bookingSortMillis(b))
                if (timeCmp != 0) timeCmp else a.dateString.compareTo(b.dateString)
            }
            OperationalSortOption.URGENT_FIRST -> compareBy<LabBooking>(
                {
                    when (it.bookingStatus) {
                        BookingStatus.PENDING -> 0
                        BookingStatus.APPROVED -> 1
                        BookingStatus.COMPLETED -> 2
                        BookingStatus.REJECTED -> 3
                        BookingStatus.CANCELLED -> 4
                    }
                },
                { it.dateString.ifBlank { "9999-12-31" } },
                { -bookingSortMillis(it) }
            )
            OperationalSortOption.NAME_ASC -> compareBy<LabBooking>(
                { it.borrowerName.ifBlank { it.subjectName }.lowercase() },
                { -bookingSortMillis(it) }
            )
            OperationalSortOption.LAB_ASC -> compareBy<LabBooking>(
                { it.labId.lowercase() },
                { -bookingSortMillis(it) }
            )
        }
        return bookings.sortedWith(comparator)
    }

    fun sortBookings(
        bookings: List<LabBooking>,
        option: BookingSortOption,
        labDisplayNames: Map<String, String> = emptyMap()
    ): List<LabBooking> {
        fun isAllLabBooking(booking: LabBooking): Boolean =
            booking.applyToAllLabs || booking.labId.isBlank() || booking.labId.equals("ALL", ignoreCase = true)

        fun resolvedLabLabel(booking: LabBooking): String {
            if (isAllLabBooking(booking)) return ""
            val codeKey = booking.labId.trim().uppercase()
            return labDisplayNames[codeKey]
                ?.takeIf { it.isNotBlank() }
                ?: booking.labName.takeIf { it.isNotBlank() }
                ?: booking.labId
        }

        val comparator = when (option) {
            BookingSortOption.NEWEST -> Comparator<LabBooking> { a, b ->
                val timeCmp = bookingSortMillis(b).compareTo(bookingSortMillis(a))
                if (timeCmp != 0) timeCmp else b.dateString.compareTo(a.dateString)
            }
            BookingSortOption.OLDEST -> Comparator { a, b ->
                val timeCmp = bookingSortMillis(a).compareTo(bookingSortMillis(b))
                if (timeCmp != 0) timeCmp else a.dateString.compareTo(b.dateString)
            }
            BookingSortOption.URGENT_FIRST -> compareBy<LabBooking>(
                {
                    when (it.bookingStatus) {
                        BookingStatus.PENDING -> 0
                        BookingStatus.APPROVED -> 1
                        BookingStatus.COMPLETED -> 2
                        BookingStatus.REJECTED -> 3
                        BookingStatus.CANCELLED -> 4
                    }
                },
                { it.dateString.ifBlank { "9999-12-31" } },
                { -bookingSortMillis(it) }
            )
            BookingSortOption.NAME_ASC -> compareBy<LabBooking>(
                { it.borrowerName.ifBlank { it.subjectName }.lowercase() },
                { -bookingSortMillis(it) }
            )
            BookingSortOption.LAB_ASC -> compareBy<LabBooking>(
                { if (isAllLabBooking(it)) 0 else 1 },
                { resolvedLabLabel(it).lowercase() },
                { -bookingSortMillis(it) }
            )
            BookingSortOption.LAB_DESC -> Comparator { a, b ->
                val groupA = if (isAllLabBooking(a)) 1 else 0
                val groupB = if (isAllLabBooking(b)) 1 else 0
                if (groupA != groupB) return@Comparator groupA.compareTo(groupB)
                val labelCmp = resolvedLabLabel(b).lowercase().compareTo(resolvedLabLabel(a).lowercase())
                if (labelCmp != 0) labelCmp else bookingSortMillis(b).compareTo(bookingSortMillis(a))
            }
        }
        return bookings.sortedWith(comparator)
    }

    fun sortLoans(loans: List<EquipmentLoan>, sortOrder: RecordSortOrder): List<EquipmentLoan> {
        return sortLoans(
            loans = loans,
            option = if (sortOrder == RecordSortOrder.NEWEST) OperationalSortOption.NEWEST else OperationalSortOption.OLDEST
        )
    }

    fun sortLoans(loans: List<EquipmentLoan>, option: OperationalSortOption): List<EquipmentLoan> {
        val comparator = when (option) {
            OperationalSortOption.NEWEST -> Comparator<EquipmentLoan> { a, b ->
                val timeCmp = loanSortMillis(b).compareTo(loanSortMillis(a))
                if (timeCmp != 0) timeCmp else b.id.compareTo(a.id)
            }
            OperationalSortOption.OLDEST -> Comparator { a, b ->
                val timeCmp = loanSortMillis(a).compareTo(loanSortMillis(b))
                if (timeCmp != 0) timeCmp else a.id.compareTo(b.id)
            }
            OperationalSortOption.URGENT_FIRST -> compareBy<EquipmentLoan>(
                {
                    when (it.loanStatus) {
                        LoanStatus.OVERDUE -> 0
                        LoanStatus.BORROWED, LoanStatus.PARTIALLY_RETURNED -> 1
                        LoanStatus.RETURNED -> 2
                    }
                },
                { it.dueDate.epochMillis().takeIf { ms -> ms > 0L } ?: Long.MAX_VALUE }
            )
            OperationalSortOption.NAME_ASC -> compareBy<EquipmentLoan>(
                { it.borrowerName.lowercase() },
                { -loanSortMillis(it) }
            )
            OperationalSortOption.LAB_ASC -> compareBy<EquipmentLoan>(
                { it.labId.lowercase() },
                { -loanSortMillis(it) }
            )
        }
        return loans.sortedWith(comparator)
    }

    fun sortReports(reports: List<DamageReport>, option: OperationalSortOption): List<DamageReport> {
        val comparator = when (option) {
            OperationalSortOption.NEWEST -> compareByDescending<DamageReport> { it.createdAt.epochMillis() }
                .thenBy { it.id }
            OperationalSortOption.OLDEST -> compareBy<DamageReport> { it.createdAt.epochMillis() }
                .thenBy { it.id }
            OperationalSortOption.URGENT_FIRST -> compareBy<DamageReport>(
                {
                    when (it.reportStatus) {
                        DamageReportStatus.PENDING -> 0
                        DamageReportStatus.VERIFIED -> 1
                        DamageReportStatus.IN_REPAIR -> 2
                        DamageReportStatus.RESOLVED -> 3
                        DamageReportStatus.REJECTED -> 4
                    }
                },
                {
                    when (it.damageSeverity) {
                        DamageSeverity.CRITICAL -> 0
                        DamageSeverity.HIGH -> 1
                        DamageSeverity.MEDIUM -> 2
                        DamageSeverity.LOW -> 3
                    }
                },
                { -it.createdAt.epochMillis() }
            )
            OperationalSortOption.NAME_ASC -> compareBy<DamageReport>(
                { it.assetName.lowercase() },
                { -it.createdAt.epochMillis() }
            )
            OperationalSortOption.LAB_ASC -> compareBy<DamageReport>(
                { it.labId.lowercase() },
                { -it.createdAt.epochMillis() }
            )
        }
        return reports.sortedWith(comparator)
    }

    fun sortAuditLogs(logs: List<AuditLog>, option: OperationalSortOption): List<AuditLog> {
        val comparator = when (option) {
            OperationalSortOption.NEWEST -> compareByDescending<AuditLog> { it.createdAt.epochMillis() }.thenBy { it.id }
            OperationalSortOption.OLDEST -> compareBy<AuditLog> { it.createdAt.epochMillis() }.thenBy { it.id }
            OperationalSortOption.URGENT_FIRST -> compareBy<AuditLog>(
                {
                    when {
                        it.action.contains("DELETE", true) -> 0
                        it.action.contains("FINALIZE", true) || it.action.contains("MAINTENANCE", true) -> 1
                        it.action.contains("CREATE", true) -> 2
                        else -> 3
                    }
                },
                { -it.createdAt.epochMillis() }
            )
            OperationalSortOption.NAME_ASC -> compareBy<AuditLog>(
                { it.actorName.lowercase() },
                { -it.createdAt.epochMillis() }
            )
            OperationalSortOption.LAB_ASC -> compareBy<AuditLog>(
                { it.labId.lowercase() },
                { -it.createdAt.epochMillis() }
            )
        }
        return logs.sortedWith(comparator)
    }

    fun sortConsumables(items: List<ConsumableItem>, option: OperationalSortOption): List<ConsumableItem> {
        val comparator = when (option) {
            OperationalSortOption.NEWEST -> compareByDescending<ConsumableItem> {
                it.updatedAt.epochMillis().takeIf { ms -> ms > 0L } ?: it.createdAt.epochMillis()
            }.thenBy { it.name.lowercase() }
            OperationalSortOption.OLDEST -> compareBy<ConsumableItem> {
                it.createdAt.epochMillis().takeIf { ms -> ms > 0L } ?: it.updatedAt.epochMillis()
            }.thenBy { it.name.lowercase() }
            OperationalSortOption.URGENT_FIRST -> compareBy<ConsumableItem>(
                {
                    when {
                        it.isOutOfStock -> 0
                        it.isLowStock -> 1
                        else -> 2
                    }
                },
                { it.currentStock },
                { it.name.lowercase() }
            )
            OperationalSortOption.NAME_ASC -> compareBy<ConsumableItem>(
                { it.name.lowercase() },
                { it.code.lowercase() }
            )
            OperationalSortOption.LAB_ASC -> compareBy<ConsumableItem>(
                { it.labId.lowercase() },
                { it.name.lowercase() }
            )
        }
        return items.sortedWith(comparator)
    }

    fun sortConsumableLogs(logs: List<ConsumableTransaction>, sortOrder: RecordSortOrder): List<ConsumableTransaction> {
        return when (sortOrder) {
            RecordSortOrder.NEWEST -> logs.sortedByDescending { it.createdAt.epochMillis() }
            RecordSortOrder.OLDEST -> logs.sortedBy { it.createdAt.epochMillis() }
        }
    }

    fun sortMaintenanceTasks(
        tasks: List<MaintenanceTask>,
        option: OperationalSortOption,
        nowMs: Long = System.currentTimeMillis()
    ): List<MaintenanceTask> {
        return when (option) {
            OperationalSortOption.NEWEST -> tasks.sortedByDescending { it.scheduledAtMs }
            OperationalSortOption.OLDEST -> tasks.sortedBy { it.scheduledAtMs }
            OperationalSortOption.URGENT_FIRST -> tasks.sortedWith(
                compareBy<MaintenanceTask>(
                    {
                        when (it.effectiveStatus(nowMs)) {
                            MaintenanceStatus.OVERDUE -> 0
                            MaintenanceStatus.SCHEDULED -> 1
                            MaintenanceStatus.COMPLETED -> 2
                            MaintenanceStatus.CANCELLED -> 3
                        }
                    },
                    { it.scheduledAtMs }
                )
            )
            OperationalSortOption.NAME_ASC -> tasks.sortedBy { it.title.lowercase() }
            OperationalSortOption.LAB_ASC -> tasks.sortedBy { it.labId.lowercase() }
        }
    }

    fun sortOpnameSessions(sessions: List<StockOpnameSession>, option: OperationalSortOption): List<StockOpnameSession> {
        return when (option) {
            OperationalSortOption.NEWEST -> sessions.sortedByDescending { it.createdAt.epochMillis() }
            OperationalSortOption.OLDEST -> sessions.sortedBy { it.createdAt.epochMillis() }
            OperationalSortOption.URGENT_FIRST -> sessions.sortedWith(
                compareBy<StockOpnameSession> { it.sessionStatus != OpnameSessionStatus.DRAFT }
                    .thenByDescending { it.discrepancyItems }
            )
            OperationalSortOption.NAME_ASC -> sessions.sortedBy { it.title.lowercase() }
            OperationalSortOption.LAB_ASC -> sessions.sortedBy { it.labId.lowercase() }
        }
    }

    fun sortOpnameItems(items: List<StockOpnameItem>, option: OperationalSortOption): List<StockOpnameItem> {
        return when (option) {
            OperationalSortOption.NEWEST -> items.sortedByDescending { it.updatedAt.epochMillis() }
            OperationalSortOption.OLDEST -> items.sortedBy { it.updatedAt.epochMillis() }
            OperationalSortOption.URGENT_FIRST -> items.sortedWith(
                compareBy<StockOpnameItem> {
                    when (it.itemStatus) {
                        OpnameItemCheckStatus.PENDING -> 0
                        OpnameItemCheckStatus.ADJUSTED -> 1
                        OpnameItemCheckStatus.MATCH -> 2
                    }
                }.thenBy { it.assetCode.lowercase() }
            )
            OperationalSortOption.NAME_ASC -> items.sortedBy { it.assetName.lowercase() }
            OperationalSortOption.LAB_ASC -> items.sortedBy { it.assetCode.lowercase() }
        }
    }

    fun sortShiftLogs(logs: List<LabShiftLog>, option: OperationalSortOption): List<LabShiftLog> {
        return when (option) {
            OperationalSortOption.NEWEST -> compareByDescending<LabShiftLog> { it.dateString }
                .thenByDescending { it.createdAt.epochMillis() }
                .let { logs.sortedWith(it) }
            OperationalSortOption.OLDEST -> compareBy<LabShiftLog> { it.dateString }
                .thenBy { it.createdAt.epochMillis() }
                .let { logs.sortedWith(it) }
            OperationalSortOption.URGENT_FIRST -> compareBy<LabShiftLog> { it.passedChecklistCount }
                .thenByDescending { it.dateString }
                .thenByDescending { it.createdAt.epochMillis() }
                .let { logs.sortedWith(it) }
            OperationalSortOption.NAME_ASC -> compareBy<LabShiftLog> { it.createdByName.lowercase() }
                .thenByDescending { it.dateString }
                .let { logs.sortedWith(it) }
            OperationalSortOption.LAB_ASC -> compareBy<LabShiftLog> { it.labId.lowercase() }
                .thenByDescending { it.dateString }
                .let { logs.sortedWith(it) }
        }
    }

    inline fun <T> sortByTimestamp(
        items: List<T>,
        sortOrder: RecordSortOrder,
        crossinline epochSecondsProvider: (T) -> Long
    ): List<T> {
        return when (sortOrder) {
            RecordSortOrder.NEWEST -> items.sortedByDescending { epochSecondsProvider(it) }
            RecordSortOrder.OLDEST -> items.sortedBy { epochSecondsProvider(it) }
        }
    }
}
