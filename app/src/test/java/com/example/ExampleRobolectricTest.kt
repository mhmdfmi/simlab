package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Asset
import com.example.data.model.AssetCondition
import com.example.data.model.AssetStatus
import com.example.data.model.BookingStatus
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.DamageSeverity
import com.example.data.model.EquipmentLoan
import com.example.data.model.LoanStatus
import com.example.data.model.LabBooking
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.util.ExcelExportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `read string from context verifies app identity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("SIMLAB TKJ", appName)
    }

    @Test
    fun `creator web role permissions validation`() {
        val creator1 = UserProfile(
            id = "uid-1",
            email = "muhamadfahmi3240@gmail.com",
            name = "Fahmi",
            role = UserRole.CREATOR_WEB.code,
            isSystemOwner = true
        )
        val creator2 = UserProfile(
            id = "uid-2",
            email = "who.am.i1636@gmail.com",
            name = "WhoAmI",
            role = UserRole.CREATOR_WEB.code,
            isSystemOwner = true
        )
        val staff = UserProfile(
            id = "uid-3",
            email = "staf@smkm2.sch.id",
            name = "Staf Lab",
            role = UserRole.STAF_LAB.code,
            isSystemOwner = false
        )

        assertTrue("Superadmin 1 must have room management privileges", creator1.canManageRooms)
        assertTrue("Superadmin 1 must have user management privileges", creator1.canManageUsers)
        assertTrue("Superadmin 1 is recognized as system owner", creator1.isSystemOwner)

        assertTrue("Superadmin 2 must have room management privileges", creator2.canManageRooms)
        assertTrue("Superadmin 2 must have user management privileges", creator2.canManageUsers)
        assertTrue("Superadmin 2 is recognized as system owner", creator2.isSystemOwner)

        assertFalse("Staff cannot manage master rooms", staff.canManageRooms)
        assertFalse("Staff cannot manage users", staff.canManageUsers)
        assertFalse("Staff is not system owner", staff.isSystemOwner)
    }

    @Test
    fun `asset condition and status mapping validation`() {
        val asset = Asset(
            code = "PC-TKJ1-01",
            name = "PC Client Core i5",
            condition = AssetCondition.GOOD.code,
            status = AssetStatus.AVAILABLE.code,
            totalStock = 10,
            availableStock = 8
        )
        assertEquals(AssetCondition.GOOD, asset.assetCondition)
        assertEquals(AssetStatus.AVAILABLE, asset.assetStatus)
        assertEquals("Baik", asset.assetCondition.displayName)
        assertEquals("Tersedia", asset.assetStatus.displayName)
    }

    @Test
    fun `booking status mapping validation`() {
        val bookingPending = LabBooking(status = BookingStatus.PENDING.code)
        val bookingApproved = LabBooking(status = BookingStatus.APPROVED.code)
        val bookingCompleted = LabBooking(status = BookingStatus.COMPLETED.code)
        val bookingRejected = LabBooking(status = BookingStatus.REJECTED.code)

        assertEquals(BookingStatus.PENDING, bookingPending.bookingStatus)
        assertEquals(BookingStatus.APPROVED, bookingApproved.bookingStatus)
        assertEquals(BookingStatus.COMPLETED, bookingCompleted.bookingStatus)
        assertEquals(BookingStatus.REJECTED, bookingRejected.bookingStatus)
    }

    @Test
    fun `excel export helper generates UTF-8 BOM and school header`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleAssets = listOf(
            Asset(
                code = "RTR-01",
                name = "MikroTik RB750r2",
                brand = "MikroTik",
                model = "hEX lite",
                labId = "TKJ1",
                condition = AssetCondition.GOOD.code,
                status = AssetStatus.AVAILABLE.code,
                totalStock = 12,
                availableStock = 10
            )
        )

        val result = ExcelExportHelper.exportInventory(
            context = context,
            assets = sampleAssets,
            labFilter = "TKJ1",
            actorName = "Tester Unit"
        )

        assertTrue("Export must succeed", result.isSuccess)
        val file = result.getOrNull()
        assertNotNull(file)
        assertTrue("File must exist", file!!.exists())

        // Validate UTF-8 BOM bytes (EF BB BF)
        FileInputStream(file).use { stream ->
            val bom = ByteArray(3)
            val bytesRead = stream.read(bom)
            assertEquals(3, bytesRead)
            assertEquals(0xEF.toByte(), bom[0])
            assertEquals(0xBB.toByte(), bom[1])
            assertEquals(0xBF.toByte(), bom[2])
        }

        val text = file.readText()
        assertTrue(text.contains("SMK MUHAMMADIYAH 2 CILEUNGSI"))
        assertTrue(text.contains("SIMLAB TKJ"))
        assertTrue(text.contains("MikroTik RB750r2"))
        assertTrue(text.contains("RTR-01"))
    }
}
