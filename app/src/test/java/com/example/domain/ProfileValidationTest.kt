package com.example.domain

import com.example.domain.access.ProfileValidation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidationTest {

    @Test
    fun `isValidAutoUsername enforces SLB prefix and safe alphabet`() {
        assertTrue(ProfileValidation.isValidAutoUsername("SLB-234ABC"))
        assertTrue(ProfileValidation.isValidAutoUsername("slb-9kmpqr"))
        assertFalse(ProfileValidation.isValidAutoUsername("SLB-01IOAB"))
        assertFalse(ProfileValidation.isValidAutoUsername("budi_tkj"))
        assertFalse(ProfileValidation.isValidAutoUsername("SLB-12345"))
    }

    @Test
    fun `validateProfile accepts valid required fields with empty optional fields`() {
        val result = ProfileValidation.validateProfile(
            name = "  Budi   Santoso, S.Pd.  ",
            phone = "0812-3456-7890",
            nipNim = "19850110 201101 1 002",
            position = "",
            address = "   "
        )
        assertTrue(result is ProfileValidation.ValidationResult.Valid)
        val clean = (result as ProfileValidation.ValidationResult.Valid).profile
        assertEquals("Budi Santoso, S.Pd.", clean.name)
        assertEquals("081234567890", clean.phone)
        assertEquals("19850110 201101 1 002", clean.nipNim)
        assertEquals("", clean.position)
        assertEquals("", clean.address)
    }

    @Test
    fun `validateProfile normalizes 62 WhatsApp prefix and rejects invalid inputs`() {
        val ok = ProfileValidation.validateProfile(
            name = "Siti Aminah",
            phone = "6281234567890",
            nipNim = "12345",
            position = "Teknisi",
            address = "Cileungsi"
        )
        assertTrue(ok is ProfileValidation.ValidationResult.Valid)
        assertEquals("+6281234567890", (ok as ProfileValidation.ValidationResult.Valid).profile.phone)

        val bad = ProfileValidation.validateProfile(
            name = "Ab",
            phone = "0812",
            nipNim = "123",
            position = "<script>",
            address = "Jl. Test; drop table"
        )
        assertTrue(bad is ProfileValidation.ValidationResult.Invalid)
        val err = bad as ProfileValidation.ValidationResult.Invalid
        assertNotNull(err.nameError)
        assertNotNull(err.phoneError)
        assertNotNull(err.nipNimError)
        assertNotNull(err.positionError)
        assertNotNull(err.addressError)
    }
}
