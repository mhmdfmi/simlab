package com.example.util

import com.example.data.model.Asset
import com.example.data.model.EquipmentLoan
import com.example.data.model.LabBooking
import com.google.firebase.Timestamp

enum class RecordSortOrder(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama");

    fun toggled(): RecordSortOrder = if (this == NEWEST) OLDEST else NEWEST
}

object RecordSortUtils {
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
        val comparator = Comparator<Asset> { a, b ->
            val timeCmp = assetSortMillis(a).compareTo(assetSortMillis(b))
            if (timeCmp != 0) {
                if (sortOrder == RecordSortOrder.NEWEST) -timeCmp else timeCmp
            } else {
                val codeCmp = a.code.compareTo(b.code, ignoreCase = true)
                if (sortOrder == RecordSortOrder.NEWEST) -codeCmp else codeCmp
            }
        }
        return assets.sortedWith(comparator)
    }

    fun sortBookings(bookings: List<LabBooking>, sortOrder: RecordSortOrder): List<LabBooking> {
        val comparator = Comparator<LabBooking> { a, b ->
            val timeCmp = bookingSortMillis(a).compareTo(bookingSortMillis(b))
            if (timeCmp != 0) {
                if (sortOrder == RecordSortOrder.NEWEST) -timeCmp else timeCmp
            } else {
                val dateCmp = a.dateString.compareTo(b.dateString)
                if (dateCmp != 0) {
                    if (sortOrder == RecordSortOrder.NEWEST) -dateCmp else dateCmp
                } else {
                    val idCmp = a.id.compareTo(b.id)
                    if (sortOrder == RecordSortOrder.NEWEST) -idCmp else idCmp
                }
            }
        }
        return bookings.sortedWith(comparator)
    }

    fun sortLoans(loans: List<EquipmentLoan>, sortOrder: RecordSortOrder): List<EquipmentLoan> {
        val comparator = Comparator<EquipmentLoan> { a, b ->
            val timeCmp = loanSortMillis(a).compareTo(loanSortMillis(b))
            if (timeCmp != 0) {
                if (sortOrder == RecordSortOrder.NEWEST) -timeCmp else timeCmp
            } else {
                val idCmp = a.id.compareTo(b.id)
                if (sortOrder == RecordSortOrder.NEWEST) -idCmp else idCmp
            }
        }
        return loans.sortedWith(comparator)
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
