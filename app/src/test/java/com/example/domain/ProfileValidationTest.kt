package com.example.domain

import com.example.data.model.access.AddressDetail
import com.example.domain.access.ProfileValidation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidationTest {

    private val validAddressDetail = AddressDetail(
        provinceId = "32",
        provinceName = "JAWA BARAT",
        regencyId = "32.01",
        regencyName = "KAB. BOGOR",
        districtId = "32.01.07",
        districtName = "CILEUNGSI",
        villageId = "32.01.07.2001",
        villageName = "CILEUNGSI KIDUL",
        postalCode = "16820",
        street = "Jl. Raya Cileungsi - Jonggol",
        houseNumber = "12A",
        rt = "4",
        rw = "12",
        notes = "Depan gerbang utama"
    )

    @Test
    fun `isValidAutoUsername enforces SLB prefix and safe alphabet`() {
        assertTrue(ProfileValidation.isValidAutoUsername("SLB-234ABC"))
        assertTrue(ProfileValidation.isValidAutoUsername("slb-9kmpqr"))
        assertFalse(ProfileValidation.isValidAutoUsername("SLB-01IOAB"))
        assertFalse(ProfileValidation.isValidAutoUsername("budi_tkj"))
        assertFalse(ProfileValidation.isValidAutoUsername("SLB-12345"))
    }

    @Test
    fun `validateProfile accepts 4-digit NIP and pads RT RW in canonical address`() {
        val result = ProfileValidation.validateProfile(
            name = "  Budi   Santoso, S.Pd.  ",
            phone = "0812-3456-7890",
            nipNim = "1234",
            position = "",
            addressDetail = validAddressDetail
        )
        assertTrue(result is ProfileValidation.ValidationResult.Valid)
        val clean = (result as ProfileValidation.ValidationResult.Valid).profile
        assertEquals("Budi Santoso, S.Pd.", clean.name)
        assertEquals("081234567890", clean.phone)
        assertEquals("1234", clean.nipNim)
        assertEquals("", clean.position)
        assertEquals("004", clean.addressDetail.rt)
        assertEquals("012", clean.addressDetail.rw)
        assertEquals(
            "Jl. Raya Cileungsi - Jonggol No. 12A, RT 004/RW 012, Kel. CILEUNGSI KIDUL, Kec. CILEUNGSI, KAB. BOGOR, JAWA BARAT 16820 (Patokan: Depan gerbang utama)",
            clean.address
        )
    }

    @Test
    fun `validateProfile normalizes 62 WhatsApp prefix and rejects invalid NIP and address fields`() {
        val ok = ProfileValidation.validateProfile(
            name = "Siti Aminah",
            phone = "6281234567890",
            nipNim = "4321",
            position = "Staff Lab",
            addressDetail = validAddressDetail.copy(houseNumber = "", notes = "")
        )
        assertTrue(ok is ProfileValidation.ValidationResult.Valid)
        val valid = (ok as ProfileValidation.ValidationResult.Valid).profile
        assertEquals("+6281234567890", valid.phone)
        assertFalse(valid.address.contains("No."))
        assertFalse(valid.address.contains("Patokan"))

        val bad = ProfileValidation.validateProfile(
            name = "Ab",
            phone = "0812",
            nipNim = "123",
            position = "<script>",
            addressDetail = AddressDetail(
                provinceId = "",
                postalCode = "1682",
                street = "Jl. Test; drop table",
                rt = "1234",
                rw = "xy"
            )
        )
        assertTrue(bad is ProfileValidation.ValidationResult.Invalid)
        val err = bad as ProfileValidation.ValidationResult.Invalid
        assertNotNull(err.nameError)
        assertNotNull(err.phoneError)
        assertNotNull(err.nipNimError)
        assertNotNull(err.positionError)
        assertNotNull(err.addressError)
        assertNotNull(err.addressFieldErrors.provinceError)
        assertNotNull(err.addressFieldErrors.postalCodeError)
        assertNotNull(err.addressFieldErrors.streetError)
        assertNotNull(err.addressFieldErrors.rtError)
        assertNotNull(err.addressFieldErrors.rwError)
    }
}
