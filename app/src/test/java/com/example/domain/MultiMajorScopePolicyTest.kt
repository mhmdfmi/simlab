package com.example.domain

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.DamageReport
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabDocument
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.domain.shared.MultiMajorScopePolicy

class MultiMajorScopePolicyTest {

    private val majorTkj = SchoolMajor(id = "major_tkj", code = "TKJ", name = "Teknik Komputer & Jaringan")
    private val majorTkr = SchoolMajor(id = "major_tkr", code = "TKR", name = "Teknik Kendaraan Ringan")

    private val labTkj1 = Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", majorId = "major_tkj", majorCode = "TKJ")
    private val labTkj2 = Lab(id = "TKJ2", code = "TKJ2", name = "Lab TKJ 2", majorId = "major_tkj", majorCode = "TKJ")
    private val labTkr1 = Lab(id = "TKR1", code = "TKR1", name = "Bengkel TKR 1", majorId = "major_tkr", majorCode = "TKR")
    private val labTikShared = Lab(
        id = "TIK",
        code = "TIK",
        name = "Lab TIK Bersama",
        majorId = Lab.SHARED_MAJOR_ID,
        majorCode = Lab.SHARED_MAJOR_CODE,
        isSharedRoom = true
    )
    private val allLabs = listOf(labTkj1, labTkj2, labTkr1, labTikShared)

    private val permCreator = UserProfile(
        id = "u-perm",
        email = "muhamadfahmi3240@gmail.com",
        name = "Creator Permanen",
        role = UserRole.CREATOR_WEB.code,
        isSystemOwner = true
    )

    private val kaprogTkj = UserProfile(
        id = "u-kaprog-tkj",
        email = "kaprog.tkj@school.sch.id",
        name = "Kaprog TKJ",
        role = UserRole.KAPROG.code,
        assignedMajorId = "major_tkj",
        assignedMajorCode = "TKJ",
        assignedLabIds = listOf("TKJ1", "TKJ2", "TIK")
    )

    private val stafTkr = UserProfile(
        id = "u-staf-tkr",
        email = "staf.tkr@school.sch.id",
        name = "Staf TKR",
        role = UserRole.STAF_LAB.code,
        assignedMajorId = "major_tkr",
        assignedMajorCode = "TKR",
        assignedLabIds = listOf("TKR1", "TIK")
    )

    private val nonPermCreatorTkj = UserProfile(
        id = "u-cweb-tkj",
        email = "admin.tkj@school.sch.id",
        name = "Admin Non-Permanen TKJ",
        role = UserRole.CREATOR_WEB.code,
        assignedMajorId = "major_tkj",
        assignedMajorCode = "TKJ",
        assignedLabIds = listOf("TKJ1")
    )

    @Test
    fun permanentCreator_hasGlobalScope_whileKaprogAndNonPermAreIsolatedToOwnMajorPlusShared() {
        assertNull(MultiMajorScopePolicy.scopedLabCodesForUser(permCreator, allLabs))
        assertEquals(4, MultiMajorScopePolicy.scopedLabsForUser(permCreator, allLabs).size)

        val kaprogLabs = MultiMajorScopePolicy.scopedLabsForUser(kaprogTkj, allLabs).map { it.code }
        assertEquals(listOf("TKJ1", "TKJ2", "TIK"), kaprogLabs)
        assertFalse("TKR1" in kaprogLabs)

        val stafTkrLabs = MultiMajorScopePolicy.scopedLabsForUser(stafTkr, allLabs).map { it.code }
        assertEquals(listOf("TKR1", "TIK"), stafTkrLabs)
        assertFalse("TKJ1" in stafTkrLabs)

        val nonPermLabs = MultiMajorScopePolicy.scopedLabsForUser(nonPermCreatorTkj, allLabs).map { it.code }
        assertEquals(listOf("TKJ1"), nonPermLabs)
        assertFalse(MultiMajorScopePolicy.canUserApproveInLab(kaprogTkj, labTkr1))
        assertTrue(MultiMajorScopePolicy.canUserApproveInLab(kaprogTkj, labTkj1))
        assertTrue(MultiMajorScopePolicy.canUserApproveInLab(kaprogTkj, labTikShared))
    }

    @Test
    fun filterOutOfMajorLabCodes_stripsUnauthorizedMajorLabsButKeepsSharedRooms() {
        val cleaned = MultiMajorScopePolicy.filterOutOfMajorLabCodes(
            selectedLabCodes = listOf("tkj1", "tkr1", "tik", "TKJ1"),
            allLabs = allLabs,
            targetMajorId = "major_tkj"
        )
        assertEquals(listOf("TKJ1", "TIK"), cleaned)
    }

    @Test
    fun resolveRecordScopeMetadata_distinguishesMajorAllVsSharedGlobal() {
        val kaprogAll = MultiMajorScopePolicy.resolveRecordScopeMetadata("ALL", allLabs, kaprogTkj)
        assertEquals(LabBooking.SCOPE_MAJOR_ALL, kaprogAll.scopeType)
        assertEquals("major_tkj", kaprogAll.majorId)
        assertEquals("TKJ", kaprogAll.majorCode)

        val permGlobal = MultiMajorScopePolicy.resolveRecordScopeMetadata(
            labId = "ALL",
            labs = allLabs,
            actor = permCreator,
            preferGlobalShared = true
        )
        assertEquals(LabBooking.SCOPE_SHARED_GLOBAL, permGlobal.scopeType)
        assertEquals(Lab.SHARED_MAJOR_ID, permGlobal.majorId)
    }

    @Test
    fun scopedRecordFilters_isolateMajorAllAndLabRecordsAcrossBookingsAssetsLoansReportsFoldersDocsAndClasses() {
        val bookings = listOf(
            LabBooking(id = "b-tkj", labId = "TKJ1", majorId = "major_tkj"),
            LabBooking(id = "b-tkr", labId = "TKR1", majorId = "major_tkr"),
            LabBooking(id = "b-shared", labId = "TIK", majorId = Lab.SHARED_MAJOR_ID),
            LabBooking(id = "b-tkj-all", labId = "ALL", majorId = "major_tkj", scopeType = LabBooking.SCOPE_MAJOR_ALL),
            LabBooking(id = "b-global", labId = "ALL", majorId = Lab.SHARED_MAJOR_ID, scopeType = LabBooking.SCOPE_SHARED_GLOBAL)
        )
        val tkjBookings = MultiMajorScopePolicy.filterScopedBookings(bookings, kaprogTkj, allLabs).map { it.id }
        assertEquals(listOf("b-tkj", "b-shared", "b-tkj-all", "b-global"), tkjBookings)

        val tkrBookings = MultiMajorScopePolicy.filterScopedBookings(bookings, stafTkr, allLabs).map { it.id }
        assertEquals(listOf("b-tkr", "b-shared", "b-global"), tkrBookings)

        val assets = listOf(
            Asset(id = "a1", labId = "TKJ1"),
            Asset(id = "a2", labId = "TKR1"),
            Asset(id = "a3", labId = "TIK")
        )
        assertEquals(listOf("a1", "a3"), MultiMajorScopePolicy.filterScopedAssets(assets, kaprogTkj, allLabs).map { it.id })

        val loans = listOf(
            EquipmentLoan(id = "l1", labId = "TKJ2"),
            EquipmentLoan(id = "l2", labId = "TKR1")
        )
        assertEquals(listOf("l1"), MultiMajorScopePolicy.filterScopedLoans(loans, kaprogTkj, allLabs).map { it.id })

        val reports = listOf(
            DamageReport(id = "r1", labId = "TKJ1"),
            DamageReport(id = "r2", labId = "TKR1")
        )
        assertEquals(listOf("r2"), MultiMajorScopePolicy.filterScopedReports(reports, stafTkr, allLabs).map { it.id })

        val folders = listOf(
            DocumentFolder(id = "f-tkj", labId = "ALL", majorId = "major_tkj", scopeType = LabBooking.SCOPE_MAJOR_ALL),
            DocumentFolder(id = "f-tkr", labId = "ALL", majorId = "major_tkr", scopeType = LabBooking.SCOPE_MAJOR_ALL),
            DocumentFolder(id = "f-global", labId = "ALL", majorId = Lab.SHARED_MAJOR_ID, scopeType = LabBooking.SCOPE_SHARED_GLOBAL)
        )
        assertEquals(listOf("f-tkj", "f-global"), MultiMajorScopePolicy.filterScopedFolders(folders, kaprogTkj, allLabs).map { it.id })

        val docs = listOf(
            LabDocument(id = "d-tkj", labId = "TKJ1", majorId = "major_tkj"),
            LabDocument(id = "d-tkr-all", labId = "ALL", majorId = "major_tkr", scopeType = LabBooking.SCOPE_MAJOR_ALL),
            LabDocument(id = "d-global", labId = "ALL", majorId = Lab.SHARED_MAJOR_ID, scopeType = LabBooking.SCOPE_SHARED_GLOBAL)
        )
        assertEquals(listOf("d-tkj", "d-global"), MultiMajorScopePolicy.filterScopedDocuments(docs, kaprogTkj, allLabs).map { it.id })

        val classes = listOf(
            SchoolClass(id = "c1", name = "X TKJ A", majorId = "major_tkj", majorCode = "TKJ"),
            SchoolClass(id = "c2", name = "X TKR A", majorId = "major_tkr", majorCode = "TKR")
        )
        assertEquals(listOf("c1"), MultiMajorScopePolicy.filterScopedClassesForUser(classes, kaprogTkj).map { it.id })

        assertEquals(listOf(majorTkj), MultiMajorScopePolicy.selectableMajorsForFilter(listOf(majorTkj, majorTkr), kaprogTkj))
        assertEquals(listOf(majorTkj, majorTkr), MultiMajorScopePolicy.selectableMajorsForFilter(listOf(majorTkj, majorTkr), permCreator))
    }

    @Test
    fun kaprogWithoutAssignedLabs_hasNoLabScope_andDefaultLabHelperIsExclusiveToKaprog() {
        val kaprogNoLabs = kaprogTkj.copy(assignedLabIds = emptyList())
        assertEquals(emptyList<String>(), MultiMajorScopePolicy.scopedLabCodesForUser(kaprogNoLabs, allLabs))
        assertTrue(MultiMajorScopePolicy.scopedLabsForUser(kaprogNoLabs, allLabs).isEmpty())
        assertFalse(MultiMajorScopePolicy.canUserApproveInLab(kaprogNoLabs, labTkj1))
        assertFalse(MultiMajorScopePolicy.canUserApproveInLab(kaprogNoLabs, labTikShared))
        assertTrue(
            MultiMajorScopePolicy.filterScopedBookings(
                listOf(LabBooking(id = "b1", labId = "TKJ1", majorId = "major_tkj")),
                kaprogNoLabs,
                allLabs
            ).isEmpty()
        )
        assertTrue(
            MultiMajorScopePolicy.filterScopedAssets(
                listOf(Asset(id = "a1", labId = "TKJ1", majorId = "major_tkj")),
                kaprogNoLabs,
                allLabs
            ).isEmpty()
        )
        assertTrue(
            MultiMajorScopePolicy.filterScopedLoans(
                listOf(EquipmentLoan(id = "l1", labId = "TKJ1", majorId = "major_tkj")),
                kaprogNoLabs,
                allLabs
            ).isEmpty()
        )

        val kaprogDefaults = MultiMajorScopePolicy.defaultLabCodesForRole(
            role = UserRole.KAPROG.code,
            majorId = "major_tkj",
            allLabs = allLabs
        )
        assertEquals(listOf("TKJ1", "TKJ2", "TIK"), kaprogDefaults)

        val staffDefaults = MultiMajorScopePolicy.defaultLabCodesForRole(
            role = UserRole.STAF_LAB.code,
            majorId = "major_tkj",
            allLabs = allLabs
        )
        assertEquals(emptyList<String>(), staffDefaults)
    }
}
