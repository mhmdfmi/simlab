package com.example.data.repository.access

import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.shared.AppLanguage
import com.example.domain.legal.LegalDocumentTab
import com.example.domain.legal.LegalInstitutionInfo
import com.example.domain.legal.SimlabLegalPolicies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UserProfileCacheAndLegalTest {

    @Test
    fun hasAcceptedCurrentLegal_requiresMatchingVersionAndNonBlankVersions() {
        val unaccepted = UserProfile(id = "u1", email = "a@b.com", status = UserProfile.STATUS_ACTIVE)
        assertFalse(unaccepted.hasAcceptedCurrentLegal(requiredVersion = 1))

        val missingVersionStrings = unaccepted.copy(
            legalAcceptedVersion = 1,
            acceptedTermsVersion = "",
            acceptedPrivacyVersion = "1.0"
        )
        assertFalse(missingVersionStrings.hasAcceptedCurrentLegal(requiredVersion = 1))

        val accepted = unaccepted.copy(
            legalAcceptedVersion = SimlabLegalPolicies.CURRENT_LEGAL_VERSION,
            acceptedTermsVersion = SimlabLegalPolicies.TERMS_VERSION,
            acceptedPrivacyVersion = SimlabLegalPolicies.PRIVACY_VERSION,
            legalAcceptedAtMs = 1_766_685_000_000L
        )
        assertTrue(accepted.hasAcceptedCurrentLegal())
        assertFalse(accepted.hasAcceptedCurrentLegal(requiredVersion = SimlabLegalPolicies.CURRENT_LEGAL_VERSION + 1))
    }

    @Test
    fun profileLocalCacheJson_roundTripsPermissionsAndLegal_whileStrippingTokenClaims() {
        val source = UserProfile(
            id = "uid_123",
            email = "staff@example.com",
            name = "Staf Lab",
            role = UserRole.STAF_LAB.code,
            status = UserProfile.STATUS_ACTIVE,
            assignedMajorId = "major_tkj",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("LAB-TKJ-1", "LAB-TKJ-2"),
            banned = false,
            isSystemOwner = false,
            legalAcceptedVersion = 1,
            acceptedTermsVersion = "1.0",
            acceptedPrivacyVersion = "1.0",
            legalAcceptedAtMs = 1_766_685_123_000L,
            hasSysadminClaim = true,
            isAuthTokenVerified = true,
            authTokenEmail = "staff@example.com",
            isAuthEmailVerified = true
        )

        val encoded = UserProfileLocalCache.encodeProfileJson(source, cachedAtMs = 1_766_685_123_000L)
        val decoded = UserProfileLocalCache.decodeProfileJson(encoded)

        assertNotNull(decoded)
        decoded!!
        assertEquals("uid_123", decoded.id)
        assertEquals("staff@example.com", decoded.email)
        assertEquals(UserRole.STAF_LAB.code, decoded.role)
        assertEquals(UserProfile.STATUS_ACTIVE, decoded.status)
        assertEquals(listOf("LAB-TKJ-1", "LAB-TKJ-2"), decoded.assignedLabIds)
        assertEquals(1, decoded.legalAcceptedVersion)
        assertEquals("1.0", decoded.acceptedTermsVersion)
        assertEquals("1.0", decoded.acceptedPrivacyVersion)
        assertEquals(1_766_685_123_000L, decoded.legalAcceptedAtMs)

        // Security invariant: persisted cache must NEVER retain auth token verification claims
        assertFalse(decoded.hasSysadminClaim)
        assertFalse(decoded.isAuthTokenVerified)
        assertEquals("", decoded.authTokenEmail)
        assertFalse(decoded.isAuthEmailVerified)
    }

    @Test
    fun legalPolicies_generalModeHasNoHardcodedSchoolAndKeepsDeveloperAttribution() {
        assertEquals("Muhamad Fahmi", SimlabLegalPolicies.DEVELOPER_NAME)
        assertEquals("https://github.com/mhmdfmi", SimlabLegalPolicies.DEVELOPER_GITHUB_URL)

        val generalInstitution = LegalInstitutionInfo()
        val allTextId = StringBuilder()
        val allTextEn = StringBuilder()

        for (tab in LegalDocumentTab.entries) {
            val sections = SimlabLegalPolicies.sectionsFor(tab, generalInstitution)
            assertTrue("Expected sections for $tab", sections.isNotEmpty())
            sections.forEach { sec ->
                assertTrue(sec.title(AppLanguage.INDONESIAN).isNotBlank())
                assertTrue(sec.body(AppLanguage.INDONESIAN).isNotBlank())
                assertTrue(sec.title(AppLanguage.ENGLISH).isNotBlank())
                assertTrue(sec.body(AppLanguage.ENGLISH).isNotBlank())
                allTextId.append(sec.title(AppLanguage.INDONESIAN)).append(' ').append(sec.body(AppLanguage.INDONESIAN)).append('\n')
                allTextEn.append(sec.title(AppLanguage.ENGLISH)).append(' ').append(sec.body(AppLanguage.ENGLISH)).append('\n')
            }
        }

        // Must stay general and not tied to any specific school
        assertFalse(allTextId.toString().contains("SMK Muhammadiyah 2 Cileungsi", ignoreCase = true))
        assertFalse(allTextEn.toString().contains("SMK Muhammadiyah 2 Cileungsi", ignoreCase = true))
        assertFalse(allTextId.toString().contains("20231416"))
        assertFalse(allTextId.toString().contains("Dayeuh"))

        val copyrightText = SimlabLegalPolicies
            .sectionsFor(LegalDocumentTab.COPYRIGHT, generalInstitution)
            .joinToString("\n") { "${it.title(AppLanguage.INDONESIAN)} ${it.body(AppLanguage.INDONESIAN)}" }
        assertTrue(copyrightText.contains("Muhamad Fahmi"))
        assertTrue(copyrightText.contains("https://github.com/mhmdfmi"))
    }

    @Test
    fun legalPolicies_dynamicallyReflectsGeneralInformation() {
        val sampleGeneralInfo = SystemGeneralInfo(
            schoolName = "SMK Nusantara Maju",
            appTitle = "LABKU",
            npsn = "99887766",
            schoolAddress = "Jl. Merdeka No. 1",
            city = "Bandung",
            schoolEmail = "lab@nusantara.sch.id",
            schoolPhone = "022-5551234"
        )
        val institution = LegalInstitutionInfo.fromGeneralInfo(sampleGeneralInfo)

        val termsTextId = SimlabLegalPolicies
            .sectionsFor(LegalDocumentTab.TERMS, institution)
            .joinToString("\n") { it.body(AppLanguage.INDONESIAN) }
        val privacyTextId = SimlabLegalPolicies
            .sectionsFor(LegalDocumentTab.PRIVACY, institution)
            .joinToString("\n") { it.body(AppLanguage.INDONESIAN) }
        val copyrightTextEn = SimlabLegalPolicies
            .sectionsFor(LegalDocumentTab.COPYRIGHT, institution)
            .joinToString("\n") { it.body(AppLanguage.ENGLISH) }

        assertTrue(termsTextId.contains("LABKU"))
        assertTrue(termsTextId.contains("SMK Nusantara Maju"))
        assertTrue(termsTextId.contains("99887766"))
        assertTrue(termsTextId.contains("Jl. Merdeka No. 1, Bandung"))
        assertTrue(privacyTextId.contains("lab@nusantara.sch.id"))
        assertTrue(privacyTextId.contains("022-5551234"))
        assertTrue(copyrightTextEn.contains("SMK Nusantara Maju"))
        assertTrue(copyrightTextEn.contains("Muhamad Fahmi"))
        assertTrue(copyrightTextEn.contains("https://github.com/mhmdfmi"))
    }
}
