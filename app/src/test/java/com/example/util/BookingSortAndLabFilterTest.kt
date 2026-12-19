package com.example.util

import com.example.data.model.booking.LabBooking
import org.junit.Assert.assertEquals
import org.junit.Test

class BookingSortAndLabFilterTest {

    @Test
    fun `sortBookings LAB_ASC and LAB_DESC sort by display name and group ALL consistently`() {
        val bookings = listOf(
            LabBooking(id = "b-z", labId = "L2", labName = "Zebra Lab", subjectName = "Z"),
            LabBooking(id = "b-a", labId = "L1", labName = "Alpha Lab", subjectName = "A"),
            LabBooking(id = "b-all", labId = "ALL", applyToAllLabs = true, subjectName = "All Event"),
            LabBooking(id = "b-m", labId = "L3", labName = "Middle Lab", subjectName = "M")
        )
        val displayNames = mapOf(
            "L1" to "Alpha Lab",
            "L2" to "Zebra Lab",
            "L3" to "Middle Lab"
        )

        val asc = RecordSortUtils.sortBookings(bookings, BookingSortOption.LAB_ASC, displayNames)
        assertEquals(listOf("b-all", "b-a", "b-m", "b-z"), asc.map { it.id })

        val desc = RecordSortUtils.sortBookings(bookings, BookingSortOption.LAB_DESC, displayNames)
        assertEquals(listOf("b-z", "b-m", "b-a", "b-all"), desc.map { it.id })
    }

    @Test
    fun `sortBookings prefers labDisplayNames map override over stale booking labName`() {
        val bookings = listOf(
            LabBooking(id = "b-1", labId = "TKJ1", labName = "Zzz Old Name", subjectName = "Sub 1"),
            LabBooking(id = "b-2", labId = "TKJ2", labName = "Aaa Old Name", subjectName = "Sub 2")
        )
        val renamedMap = mapOf(
            "TKJ1" to "Lab A (Renamed)",
            "TKJ2" to "Lab Z (Renamed)"
        )

        val asc = RecordSortUtils.sortBookings(bookings, BookingSortOption.LAB_ASC, renamedMap)
        assertEquals(listOf("b-1", "b-2"), asc.map { it.id })
    }
}
