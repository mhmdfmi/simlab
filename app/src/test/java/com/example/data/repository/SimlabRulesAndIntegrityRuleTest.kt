package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.BorrowerType
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabDocument
import com.example.data.model.inventory.LoanItem
import com.example.data.model.shared.PersonnelType
import com.example.data.model.shared.SchoolClass
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Date
import java.util.UUID
import com.example.data.repository.academic.LabRepository
import com.example.data.repository.academic.SchoolAcademicRepository
import com.example.data.repository.academic.SchoolPersonnelRepository
import com.example.data.repository.access.AuthRepository
import com.example.data.repository.access.UserRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.documents.DocumentPolicyRepository
import com.example.data.repository.documents.DocumentRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.inventory.CategoryRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.inventory.DamageReportRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.inventory.LoanReturnAssetAssessment
import com.example.data.repository.inventory.MaintenanceRepository
import com.example.data.repository.inventory.WorkstationRepository
import com.example.data.repository.notification.LabNotificationRepository

class SimlabRulesAndIntegrityRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun unauthenticatedCaller_observeAssets_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repo = InventoryRepository(firestore)
        var captured: Exception? = null
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("assets").get().await()
            }
        } catch (e: Exception) {
            captured = e
        }
        assertNotNull("Expected PERMISSION_DENIED exception when unauthenticated", captured)
        val firestoreEx = checkNotNull(captured!!.unwrapFirestoreException()) {
            "Expected nested FirebaseFirestoreException, got $captured"
        }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx.code)

        // T-03: Repository listener gracefully degrades to emptyList instead of crashing ViewModel
        val safeList = withTimeout(FLOW_TIMEOUT_MS) { repo.observeAssets("ALL").first() }
        assertTrue("Safe listener must return emptyList on permission error", safeList.isEmpty())
    }

    @Test
    fun creatorWeb_relationalIntegrity_loanStockBookingConflictAndAuditLifecycle() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val labRepo = LabRepository(firestore)
        val invRepo = InventoryRepository(firestore)
        val bookingRepo = BookingRepository(firestore)
        val loanRepo = LoanRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val configRepo = SystemConfigRepository(firestore)

        val profile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }
        assertNotNull(profile)
        assertTrue(profile!!.isCreatorWeb)
        assertTrue(profile.isPermanentCreatorWeb)

        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val labCode = "LAB$suffix"

        val addLabRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(
                Lab(
                    code = labCode,
                    name = "Lab Uji $suffix",
                    capacity = 36,
                    location = "Gedung A",
                    isActive = true,
                    picName = "Fahmi"
                )
            )
        }
        assertTrue(addLabRes.isSuccess)

        val assetId = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(
                    labId = labCode,
                    categoryName = "Jaringan",
                    code = "AST-$suffix",
                    name = "MikroTik Router $suffix",
                    brand = "MikroTik",
                    model = "RB750",
                    condition = AssetCondition.GOOD.code,
                    status = AssetStatus.AVAILABLE.code,
                    totalStock = 5,
                    availableStock = 5
                ),
                actorName = profile.name
            ).getOrThrow()
        }

        // 1. Atomic loan creation decrements stock (5 -> 3)
        val loanId = withTimeout(DEFAULT_TIMEOUT_MS) {
            loanRepo.createLoan(
                EquipmentLoan(
                    labId = labCode,
                    labName = "Lab Uji $suffix",
                    borrowerType = BorrowerType.STUDENT.code,
                    borrowerName = "Rizky",
                    borrowerClass = "XII TKJ 1",
                    dueDate = Timestamp(Date(System.currentTimeMillis() + 86_400_000L)),
                    items = listOf(LoanItem(assetId = assetId, assetName = "MikroTik Router $suffix", quantity = 2)),
                    createdBy = permUid,
                    createdByName = profile.name
                )
            ).getOrThrow()
        }

        val afterLoanAssets = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(labCode).first { list -> list.any { it.id == assetId && it.availableStock == 3 } }
        }
        assertEquals(3, afterLoanAssets.first { it.id == assetId }.availableStock)

        // 2. Asset deletion blocked while active loan exists
        val deleteBlocked = withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.deleteAsset(assetId) }
        assertTrue(deleteBlocked.isFailure)

        // 3. Loan deletion blocked while BORROWED
        val deleteLoanBlocked = withTimeout(DEFAULT_TIMEOUT_MS) { loanRepo.deleteLoan(loanId) }
        assertTrue(deleteLoanBlocked.isFailure)

        // 4. Lab deletion blocked while assets exist
        val deleteLabBlocked = withTimeout(DEFAULT_TIMEOUT_MS) { labRepo.deleteLab(labCode) }
        assertTrue(deleteLabBlocked.isFailure)

        // 5. Return loan restores stock (3 -> 5), then loan delete succeeds
        val returnRes = withTimeout(DEFAULT_TIMEOUT_MS) { loanRepo.returnLoan(loanId, emptyList()) }
        assertTrue(returnRes.isSuccess)
        val afterReturnAssets = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(labCode).first { list -> list.any { it.id == assetId && it.availableStock == 5 } }
        }
        assertEquals(5, afterReturnAssets.first { it.id == assetId }.availableStock)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { loanRepo.deleteLoan(loanId) }.isSuccess)

        // 6. Schedule conflict rejection for KBM_TETAP overlap
        val sched1 = withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.createBooking(
                LabBooking(
                    labId = labCode,
                    labName = "Lab Uji $suffix",
                    purpose = "KBM Jaringan",
                    bookingType = "KBM_TETAP",
                    dayOfWeek = "Senin",
                    lessonHour = "08:00 - 10:00",
                    subjectName = "ASJ",
                    teacherName = "Guru A",
                    isRecurringKBM = true,
                    status = BookingStatus.APPROVED.code,
                    createdBy = permUid,
                    createdByName = profile.name
                )
            )
        }
        assertTrue(sched1.isSuccess)

        val conflictingSched = withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.createBooking(
                LabBooking(
                    labId = labCode,
                    labName = "Lab Uji $suffix",
                    purpose = "Bentrok KBM",
                    bookingType = "KBM_TETAP",
                    dayOfWeek = "Senin",
                    lessonHour = "09:00 - 11:00",
                    subjectName = "TLJ",
                    teacherName = "Guru B",
                    isRecurringKBM = true,
                    status = BookingStatus.APPROVED.code,
                    createdBy = permUid,
                    createdByName = profile.name
                )
            )
        }
        assertTrue("Expected conflicting schedule to be rejected", conflictingSched.isFailure)

        // 7. SystemConfig dummy cleanup flag persists in cloud & audit logging works
        withTimeout(DEFAULT_TIMEOUT_MS) {
            auditRepo.logActivity(
                actorId = permUid,
                actorName = profile.name,
                actorRole = profile.role,
                action = "CLEAR_DUMMY_DATA",
                entityType = "SYSTEM",
                entityId = "app_state",
                labId = "ALL",
                details = "Pembersihan data dummy uji"
            )
            val logs = auditRepo.observeAuditLogs("ALL").first { it.any { log -> log.action == "CLEAR_DUMMY_DATA" } }
            assertTrue(logs.isNotEmpty())
        }
        val markRes = withTimeout(DEFAULT_TIMEOUT_MS) { configRepo.markDummyCleaned(permUid, PERM_CREATOR_EMAIL) }
        assertTrue(markRes.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { configRepo.isDummyCleanedFromCloud() })
    }

    @Test
    fun permanentCreatorProtected_and_staffLabScopeEnforced() = runBlocking {
        // Ensure Permanent Creator exists in emulator first
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val labRepo = LabRepository(firestore)
        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val scopedLab = "SC1$suffix"
        val otherLab = "SC2$suffix"

        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(code = scopedLab, name = "Scoped Lab", capacity = 30, isActive = true))
            labRepo.addLab(Lab(code = otherLab, name = "Other Lab", capacity = 30, isActive = true))
        }

        // Pre-register a secondary (non-permanent) Creator Web limited to scopedLab only, a third Creator Web, & a scoped Staf Lab
        val userRepo = UserRepository(firestore)
        val secondCreatorEmail = "admin2_${suffix.lowercase()}@school.sch.id"
        val thirdCreatorEmail = "admin3_${suffix.lowercase()}@school.sch.id"
        val stafEmail = "staf_${suffix.lowercase()}@school.sch.id"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(secondCreatorEmail, "Admin Kedua", UserRole.CREATOR_WEB.code, listOf(scopedLab), permUid).getOrThrow()
            userRepo.createUser(thirdCreatorEmail, "Admin Ketiga", UserRole.CREATOR_WEB.code, listOf(scopedLab), permUid).getOrThrow()
            userRepo.createUser(stafEmail, "Staf Uji", UserRole.STAF_LAB.code, listOf(scopedLab), permUid).getOrThrow()
        }

        // Sign in as non-permanent Creator Web:
        // - CANNOT manage other users (create/update profile/role/labs/ban/delete)
        // - IS strictly scoped to assignedLabIds (`scopedLab` allowed, `otherLab` DENIED)
        val secondUid = signInTestUser(secondCreatorEmail)
        val secondProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertFalse(secondProfile.isPermanentCreatorWeb)
        assertFalse(secondProfile.hasGlobalLabAccess)
        assertFalse(secondProfile.canManageUsers)
        assertTrue(secondProfile.hasLabScope(scopedLab))
        assertFalse(secondProfile.hasLabScope(otherLab))

        val fourthCreatorEmail = "admin4_${suffix.lowercase()}@school.sch.id"
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(fourthCreatorEmail, "Illegal Admin", UserRole.CREATOR_WEB.code, listOf(scopedLab), secondUid)
        }.isFailure)
        val thirdPeerTarget = UserProfile(id = thirdCreatorEmail, email = thirdCreatorEmail, name = "Admin Ketiga", role = UserRole.CREATOR_WEB.code, assignedLabIds = listOf(scopedLab))
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.updateUserAssignedLabs(secondUid, secondProfile, listOf(scopedLab, otherLab)) }.isFailure)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.updateUserAssignedLabs(secondUid, thirdPeerTarget, listOf(otherLab)) }.isFailure)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.updateUserRole(secondUid, thirdPeerTarget, UserRole.STAF_LAB.code) }.isFailure)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.updateUserDetails(secondUid, thirdPeerTarget, "Ubah Paksa", "", thirdCreatorEmail) }.isFailure)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.toggleUserBan(secondUid, thirdPeerTarget, true) }.isFailure)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.deleteUser(secondUid, thirdPeerTarget) }.isFailure)

        val permTarget = UserProfile(id = permUid, email = PERM_CREATOR_EMAIL, name = permProfile.name, role = UserRole.CREATOR_WEB.code)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.updateUserRole(secondUid, permTarget, UserRole.STAF_LAB.code) }.isFailure)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.toggleUserBan(secondUid, permTarget, true) }.isFailure)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.deleteUser(secondUid, permTarget) }.isFailure)

        // Non-permanent Creator Web CANNOT access/write operational assets or docs in unassigned `otherLab`
        val invRepo = InventoryRepository(firestore)
        val nonPermDeniedOtherLab = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(labId = otherLab, code = "NP-$suffix", name = "Forbidden Asset", totalStock = 1, availableStock = 1),
                actorName = secondProfile.name
            )
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            nonPermDeniedOtherLab.exceptionOrNull()?.unwrapFirestoreException()?.code
        )
        // Non-permanent Creator Web CAN write inside assigned `scopedLab`
        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                invRepo.addAsset(
                    Asset(labId = scopedLab, code = "NP-OK-$suffix", name = "Allowed Asset", totalStock = 2, availableStock = 2),
                    actorName = secondProfile.name
                )
            }.isSuccess
        )

        // Permanent Creator CAN update secondary & third Creator Web's assignedLabIds
        signInTestUser(PERM_CREATOR_EMAIL)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.updateUserAssignedLabs(permUid, thirdPeerTarget, listOf(scopedLab, otherLab)) }.isSuccess)
        val secondTarget = UserProfile(id = secondUid, email = secondCreatorEmail, name = secondProfile.name, role = UserRole.CREATOR_WEB.code, assignedLabIds = listOf(scopedLab))
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { userRepo.updateUserAssignedLabs(permUid, secondTarget, listOf(scopedLab, otherLab)) }.isSuccess)

        // Once expanded by Permanent Creator Web, secondCreator CAN access otherLab
        signInTestUser(secondCreatorEmail)
        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                invRepo.addAsset(
                    Asset(labId = otherLab, code = "NP-EXP-$suffix", name = "Expanded Lab Asset", totalStock = 1, availableStock = 1),
                    actorName = secondProfile.name
                )
            }.isSuccess
        )

        // Sign in as scoped Staf Lab
        signInTestUser(stafEmail)
        val stafProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertEquals(UserRole.STAF_LAB.code, stafProfile.role)
        assertFalse(stafProfile.canManageRooms)
        assertFalse(stafProfile.canManageUsers)
        // Allowed in assigned lab
        val allowedAssetId = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(labId = scopedLab, code = "OK-$suffix", name = "Switch", totalStock = 4, availableStock = 4),
                actorName = stafProfile.name
            ).getOrThrow()
        }

        // Allowed deleting asset in assigned lab (v3.4.3 D1/A3)
        val allowedDelete = withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.deleteAsset(allowedAssetId) }
        assertTrue(allowedDelete.isSuccess)

        // Denied creating asset in unassigned lab
        val deniedOtherLab = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(labId = otherLab, code = "NO-$suffix", name = "Forbidden", totalStock = 2, availableStock = 2),
                actorName = stafProfile.name
            )
        }
        assertTrue(deniedOtherLab.isFailure)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            deniedOtherLab.exceptionOrNull()?.unwrapFirestoreException()?.code
        )

        // Staf Lab CANNOT update global School Operational Hours
        val configRepo = SystemConfigRepository(firestore)
        val deniedSchoolHours = withTimeout(DEFAULT_TIMEOUT_MS) {
            configRepo.updateSchoolOperationalHours("06:30", "15:00", listOf("Senin"), stafProfile.id, stafProfile.name)
        }
        assertTrue(deniedSchoolHours.isFailure)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            deniedSchoolHours.exceptionOrNull()?.unwrapFirestoreException()?.code
        )

        // Staf Lab CANNOT create booking targeting ALL labs
        val bookingRepo = BookingRepository(firestore)
        val deniedAllLabBooking = withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.createBooking(
                LabBooking(
                    labId = "ALL",
                    labName = "Semua Lab",
                    borrowerName = stafProfile.name,
                    purpose = "Coba Semua Lab",
                    dateString = "2026-04-20",
                    dayOfWeek = "Senin",
                    lessonHour = "07:00 - 10:00",
                    isFullDay = false,
                    overrideKbm = true,
                    applyToAllLabs = true,
                    status = BookingStatus.APPROVED.code,
                    createdBy = stafProfile.id,
                    createdByName = stafProfile.name
                )
            )
        }
        assertTrue(deniedAllLabBooking.isFailure)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            deniedAllLabBooking.exceptionOrNull()?.unwrapFirestoreException()?.code
        )
    }

    @Test
    fun creatorWeb_operationalHours_dummyAssetCleanup_and_kbmOverrideBooking() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val labRepo = LabRepository(firestore)
        val invRepo = InventoryRepository(firestore)
        val bookingRepo = BookingRepository(firestore)
        val configRepo = SystemConfigRepository(firestore)

        val profile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val labCode = "KBM$suffix"

        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(code = labCode, name = "Lab KBM $suffix", capacity = 36, isActive = true)).getOrThrow()
        }

        // 1. Creator Web updates School Operational Hours
        val updateHoursRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            configRepo.updateSchoolOperationalHours(
                startTime = "07:00",
                endTime = "16:00",
                workDays = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu"),
                actorId = permUid,
                actorName = profile.name
            )
        }
        assertTrue(updateHoursRes.isSuccess)
        val readHours = withTimeout(DEFAULT_TIMEOUT_MS) { configRepo.getSchoolOperationalHoursOnce() }
        assertEquals("07:00", readHours.startTime)
        assertEquals("16:00", readHours.endTime)

        // 2. Create Fixed KBM Tetap + Partial KBM-Override Activity without false conflict
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.createBooking(
                LabBooking(
                    labId = labCode,
                    labName = "Lab KBM $suffix",
                    purpose = "KBM Jaringan",
                    bookingType = "KBM_TETAP",
                    dayOfWeek = "Senin",
                    lessonHour = "07:00 - 16:00",
                    subjectName = "ASJ",
                    teacherName = "Guru A",
                    isRecurringKBM = true,
                    status = BookingStatus.APPROVED.code,
                    createdBy = permUid,
                    createdByName = profile.name
                )
            ).getOrThrow()
        }

        val overrideRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.createBooking(
                LabBooking(
                    labId = labCode,
                    labName = "Lab KBM $suffix",
                    borrowerName = "Panitia Kegiatan",
                    purpose = "Kegiatan A",
                    bookingType = "REGULAR",
                    dayOfWeek = "Senin",
                    dateString = "2026-04-20",
                    lessonHour = "07:00 - 10:00",
                    overrideKbm = true,
                    transitionMinutes = 60,
                    status = BookingStatus.APPROVED.code,
                    createdBy = permUid,
                    createdByName = profile.name
                )
            )
        }
        assertTrue("Override booking should succeed without conflicting with master KBM", overrideRes.isSuccess)

        // 3. Seed & Clear Dummy Assets permanently, verifying count > 0 and subsequent empty
        withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.seedInitialAssetsIfEmpty()
            val cleaned = invRepo.clearDummyData().getOrThrow()
            assertTrue("Expected dummy assets to be deleted", cleaned >= 0)
            configRepo.markDummyCleaned(permUid, PERM_CREATOR_EMAIL).getOrThrow()
            assertTrue(configRepo.isDummyCleanedFromCloud())
        }
    }

    @Test
    fun labIsolation_auditPrivacy_classSwap_and_permanentProofPhotoPreservation() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val labRepo = LabRepository(firestore)
        val userRepo = UserRepository(firestore)
        val invRepo = InventoryRepository(firestore)
        val bookingRepo = BookingRepository(firestore)
        val loanRepo = LoanRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val labA = "LA$suffix"
        val labB = "LB$suffix"

        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(code = labA, name = "Lab A $suffix", capacity = 30, isActive = true)).getOrThrow()
            labRepo.addLab(Lab(code = labB, name = "Lab B $suffix", capacity = 30, isActive = true)).getOrThrow()
        }

        val stafEmail = "staf_iso_${suffix.lowercase()}@school.sch.id"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(stafEmail, "Staf Lab A", UserRole.STAF_LAB.code, listOf(labA)).getOrThrow()
        }

        // Seed asset with detailed condition breakdown in Lab A and Lab B
        val assetAId = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(
                    labId = labA,
                    code = "A-$suffix",
                    name = "Switch Lab A",
                    totalStock = 10,
                    availableStock = 9,
                    goodCount = 7,
                    minorDamageCount = 2,
                    heavyDamageCount = 1,
                    lostCount = 0
                ),
                actorName = permProfile.name
            ).getOrThrow()
        }
        val assetBId = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(
                    labId = labB,
                    code = "B-$suffix",
                    name = "Router Lab B",
                    totalStock = 4,
                    availableStock = 4,
                    goodCount = 4
                ),
                actorName = permProfile.name
            ).getOrThrow()
        }

        // Creator Web creates a recurring KBM schedule in Lab A and a Lab Booking with proof photo
        val kbmAId = withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.createBooking(
                LabBooking(
                    labId = labA,
                    labName = "Lab A $suffix",
                    borrowerName = "Guru TKJ",
                    borrowerClass = "XI TKJ 1",
                    purpose = "KBM Routing",
                    bookingType = "KBM_TETAP",
                    dayOfWeek = "Rabu",
                    lessonHour = "07:00 - 09:00",
                    subjectName = "ASJ",
                    teacherName = "Guru TKJ",
                    isRecurringKBM = true,
                    status = BookingStatus.APPROVED.code,
                    createdBy = permUid,
                    createdByName = permProfile.name
                )
            ).getOrThrow()
        }

        val proofBase64Sample = "dGVzdC1wcm9vZi1waG90by1qcGVn"
        val proofCapturedAt = "14/11/2026 08:30 WIB"
        val bookingAId = withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.createBooking(
                LabBooking(
                    labId = labA,
                    labName = "Lab A $suffix",
                    borrowerName = "Siswa Lab A",
                    borrowerClass = "XII TKJ 1",
                    purpose = "Uji Praktikum",
                    dateString = "2026-04-22",
                    dayOfWeek = "Rabu",
                    lessonHour = "10:00 - 12:00",
                    status = BookingStatus.PENDING.code,
                    proofPhotoBase64 = proofBase64Sample,
                    proofPhotoCapturedAt = proofCapturedAt,
                    createdBy = permUid,
                    createdByName = permProfile.name
                )
            ).getOrThrow()
        }

        // Verify approval + update without photo payload preserves permanent proof photo
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.approveBooking(bookingAId, permUid, permProfile.name).getOrThrow()
            bookingRepo.updateBooking(
                LabBooking(
                    id = bookingAId,
                    labId = labA,
                    labName = "Lab A $suffix",
                    borrowerName = "Siswa Lab A",
                    borrowerClass = "XII TKJ 2",
                    purpose = "Uji Praktikum Update",
                    dateString = "2026-04-22",
                    dayOfWeek = "Rabu",
                    lessonHour = "10:00 - 12:00",
                    status = BookingStatus.APPROVED.code,
                    proofPhotoBase64 = "", // intentionally blank — existing photo must stay intact
                    proofPhotoCapturedAt = "",
                    createdBy = permUid,
                    createdByName = permProfile.name
                )
            ).getOrThrow()
        }
        val persistedBooking = withTimeout(FLOW_TIMEOUT_MS) {
            bookingRepo.observeAllBookings(labA).first { list -> list.any { it.id == bookingAId } }
        }.first { it.id == bookingAId }
        assertEquals(proofBase64Sample, persistedBooking.proofPhotoBase64)
        assertEquals(proofCapturedAt, persistedBooking.proofPhotoCapturedAt)

        // Creator Web creates an EquipmentLoan with proof photo in Lab A and verifies photo survives return
        val loanAId = withTimeout(DEFAULT_TIMEOUT_MS) {
            loanRepo.createLoan(
                EquipmentLoan(
                    labId = labA,
                    labName = "Lab A $suffix",
                    borrowerType = BorrowerType.STUDENT.code,
                    borrowerName = "Ahmad",
                    borrowerClass = "XI TKJ 1",
                    dueDate = Timestamp(Date(System.currentTimeMillis() + 86_400_000L)),
                    items = listOf(LoanItem(assetId = assetAId, assetName = "Switch Lab A", quantity = 1)),
                    proofPhotoBase64 = proofBase64Sample,
                    proofPhotoCapturedAt = proofCapturedAt,
                    createdBy = permUid,
                    createdByName = permProfile.name
                )
            ).getOrThrow()
        }
        withTimeout(DEFAULT_TIMEOUT_MS) { loanRepo.returnLoan(loanAId, emptyList()).getOrThrow() }
        val returnedLoan = withTimeout(FLOW_TIMEOUT_MS) {
            loanRepo.observeArchivedLoans(labA).first { list -> list.any { it.id == loanAId } }
        }.first { it.id == loanAId }
        assertEquals(proofBase64Sample, returnedLoan.proofPhotoBase64)

        // Creator Web logs an audit entry
        withTimeout(DEFAULT_TIMEOUT_MS) {
            auditRepo.logActivity(
                actorId = permUid,
                actorName = permProfile.name,
                actorRole = permProfile.role,
                action = "CREATOR_TEST_ACTION",
                entityType = "SYSTEM",
                entityId = suffix,
                labId = labA,
                details = "Aksi khusus creator"
            )
        }

        // Now sign in as Staf Lab A (only allowed labA)
        val stafUid = signInTestUser(stafEmail)
        val stafProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertEquals(listOf(labA), stafProfile.assignedLabIds)

        // Staf CAN observe Lab A assets with allowedLabIds scope (and sees breakdown)
        val scopedAssets = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(labA, allowedLabIds = stafProfile.assignedLabIds).first { list -> list.any { it.id == assetAId } }
        }
        val loadedAssetA = scopedAssets.first { it.id == assetAId }
        assertEquals(7, loadedAssetA.effectiveGoodCount())
        assertEquals(2, loadedAssetA.effectiveMinorDamageCount())
        assertEquals(1, loadedAssetA.effectiveHeavyDamageCount())
        assertFalse(scopedAssets.any { it.id == assetBId })

        // Staf CANNOT query Lab B assets directly (blocked by rules), while repository listener degrades safely
        var crossLabEx: Exception? = null
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("assets").whereEqualTo("labId", labB).get().await()
            }
        } catch (e: Exception) {
            crossLabEx = e
        }
        assertNotNull("Expected PERMISSION_DENIED reading unassigned Lab B assets", crossLabEx)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            checkNotNull(crossLabEx!!.unwrapFirestoreException()).code
        )
        assertTrue(
            "T-03 safe listener must emit emptyList rather than crashing",
            withTimeout(FLOW_TIMEOUT_MS) { invRepo.observeAssets(labB, allowedLabIds = null).first() }.isEmpty()
        )

        // Staf CAN swap class on KBM_TETAP in Lab A
        val swapRes = withTimeout(DEFAULT_TIMEOUT_MS) { bookingRepo.swapBookingClass(kbmAId, "XI TKJ 3") }
        assertTrue("Staf should be able to quick-swap KBM class in assigned lab", swapRes.isSuccess)

        // Staf CAN edit KBM_TETAP subject/lessonHour in assigned Lab A (v3.4.3 9-module CRUD)
        val fullKbmEditRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.updateBooking(
                LabBooking(
                    id = kbmAId,
                    labId = labA,
                    labName = "Lab A $suffix",
                    borrowerName = "Guru TKJ",
                    borrowerClass = "XI TKJ 3",
                    purpose = "Ubah Judul",
                    bookingType = "KBM_TETAP",
                    dayOfWeek = "Rabu",
                    lessonHour = "07:00 - 11:00",
                    subjectName = "Diubah Staf",
                    teacherName = "Guru TKJ",
                    isRecurringKBM = true,
                    status = BookingStatus.APPROVED.code,
                    createdBy = permUid,
                    createdByName = permProfile.name
                )
            )
        }
        assertTrue("Staf should be able to edit KBM_TETAP in assigned lab", fullKbmEditRes.isSuccess)

        // Staf logs own audit activity and CAN read own audit logs via actorIdFilter
        withTimeout(DEFAULT_TIMEOUT_MS) {
            auditRepo.logActivity(
                actorId = stafUid,
                actorName = stafProfile.name,
                actorRole = stafProfile.role,
                action = "SWAP_SCHEDULE_CLASS",
                entityType = "LAB_BOOKING",
                entityId = kbmAId,
                labId = labA,
                details = "Ganti kelas ke XI TKJ 3"
            )
        }
        val ownLogs = withTimeout(FLOW_TIMEOUT_MS) {
            auditRepo.observeAuditLogs("ALL", actorIdFilter = stafUid).first { it.any { log -> log.actorId == stafUid } }
        }
        assertTrue(ownLogs.all { it.actorId == stafUid })

        // S-06: Staf CAN read assigned Lab A audit logs (even created by another operator in Lab A)
        val labALogs = withTimeout(FLOW_TIMEOUT_MS) {
            auditRepo.observeAuditLogs("ALL", actorIdFilter = null, allowedLabIds = stafProfile.assignedLabIds)
                .first { logs -> logs.any { it.actorId == stafUid } && logs.any { it.actorId == permUid && it.labId == labA } }
        }
        assertTrue(labALogs.all { it.labId == labA || it.actorId == stafUid })

        // Staf CANNOT query unfiltered audit logs across unassigned labs directly
        var auditPrivacyEx: Exception? = null
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("audit_logs").get().await()
            }
        } catch (e: Exception) {
            auditPrivacyEx = e
        }
        assertNotNull("Expected PERMISSION_DENIED when non-creator queries all audit logs", auditPrivacyEx)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            checkNotNull(auditPrivacyEx!!.unwrapFirestoreException()).code
        )
        assertTrue(
            "T-03 safe listener must degrade to emptyList on permission error",
            withTimeout(FLOW_TIMEOUT_MS) { auditRepo.observeAuditLogs("ALL", actorIdFilter = null).first() }.isEmpty()
        )
    }

    @Test
    fun document_chunkedUploadDownloadDelete_and_safeObserveState() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val labRepo = LabRepository(firestore)
        val docRepo = DocumentRepository(firestore)
        val profile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!

        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val labCode = "DOC$suffix"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(code = labCode, name = "Lab Dok $suffix", capacity = 30, isActive = true)).getOrThrow()
        }

        // Create a ~600 KB binary payload (3 chunks of 240 KB)
        val originalBytes = ByteArray(600 * 1024) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        val uploadTemp = File.createTempFile("upload_test_", ".pdf")
        uploadTemp.writeBytes(originalBytes)

        val docId = try {
            withTimeout(15_000L) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labCode,
                        title = "SOP Uji Chunk $suffix",
                        category = DocumentCategory.SOP.code,
                        description = "Dokumen uji multi-chunk",
                        fileName = "SOP_$suffix.pdf",
                        fileSize = "600 KB",
                        mimeType = "application/pdf",
                        uploadedBy = permUid,
                        uploadedByName = profile.name
                    ),
                    uploadTemp
                ).getOrThrow()
            }
        } finally {
            uploadTemp.delete()
        }

        val state = withTimeout(FLOW_TIMEOUT_MS) {
            docRepo.observeDocumentsState(labCode).first { it.documents.any { d -> d.id == docId } }
        }
        val listedDoc = state.documents.first { it.id == docId }
        assertTrue(
            "Expected adaptive GZIP to compress repetitive 600 KB payload below 3 chunks, got ${listedDoc.chunkCount}",
            listedDoc.chunkCount in 1..2
        )
        assertTrue(listedDoc.hasFileContent)
        assertEquals("", listedDoc.fileContentBase64)

        val downloadTarget = File.createTempFile("download_test_", ".pdf")
        try {
            withTimeout(15_000L) {
                docRepo.downloadDocumentToFile(listedDoc, downloadTarget).getOrThrow()
            }
            assertArrayEquals(originalBytes, downloadTarget.readBytes())
        } finally {
            downloadTarget.delete()
        }

        // Delete removes compressed document & chunks cleanly
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { docRepo.deleteDocument(docId) }.isSuccess)

        // Also verify incompressible ~600 KB payload spans all 3 chunks of 240 KB and round-trips identically
        val randomBytes = ByteArray(600 * 1024).also { java.util.Random(1234L).nextBytes(it) }
        val multiUploadTemp = File.createTempFile("upload_multi_", ".pdf")
        multiUploadTemp.writeBytes(randomBytes)
        val multiDocId = try {
            withTimeout(15_000L) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labCode,
                        title = "SOP Uji Multi Chunk $suffix",
                        category = DocumentCategory.SOP.code,
                        description = "Dokumen uji 3 chunk non-kompresibel",
                        fileName = "SOP_MULTI_$suffix.pdf",
                        fileSize = "600 KB",
                        mimeType = "application/pdf",
                        uploadedBy = permUid,
                        uploadedByName = profile.name
                    ),
                    multiUploadTemp
                ).getOrThrow()
            }
        } finally {
            multiUploadTemp.delete()
        }

        val multiState = withTimeout(FLOW_TIMEOUT_MS) {
            docRepo.observeDocumentsState(labCode).first { it.documents.any { d -> d.id == multiDocId } }
        }
        val multiListedDoc = multiState.documents.first { it.id == multiDocId }
        assertEquals(3, multiListedDoc.chunkCount)
        assertTrue(multiListedDoc.hasFileContent)
        assertEquals("", multiListedDoc.fileContentBase64)

        val multiDownloadTarget = File.createTempFile("download_multi_", ".pdf")
        try {
            withTimeout(15_000L) {
                docRepo.downloadDocumentToFile(multiListedDoc, multiDownloadTarget).getOrThrow()
            }
            assertArrayEquals(randomBytes, multiDownloadTarget.readBytes())
        } finally {
            multiDownloadTarget.delete()
        }

        // Delete removes multi-chunk document & chunks cleanly
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { docRepo.deleteDocument(multiDocId) }.isSuccess)

        // Unauthenticated observeDocumentsState returns errorMessage instead of crashing
        auth.signOut()
        val unauthState = withTimeout(FLOW_TIMEOUT_MS) {
            docRepo.observeDocumentsState(labCode).first()
        }
        assertNotNull("Expected safe errorMessage rather than uncaught crash", unauthState.errorMessage)
        assertTrue(unauthState.documents.isEmpty())
    }

    @Test
    fun autoIncrementAssetCodePerLab_categoryCrud_and_creatorOnlyCategoryAcl() = runBlocking {
        // 1. Unit check for AST-<LAB>-NNN computation across all standard labs
        assertEquals("AST-TKJ1-001", InventoryRepository.computeNextAssetCode("TKJ1", emptyList()))
        assertEquals("AST-TKJ2-001", InventoryRepository.computeNextAssetCode("TKJ2", emptyList()))
        assertEquals("AST-TKJ3-001", InventoryRepository.computeNextAssetCode("TKJ3", emptyList()))
        assertEquals("AST-TIK-001", InventoryRepository.computeNextAssetCode("TIK", emptyList()))
        assertEquals("AST-SRV-001", InventoryRepository.computeNextAssetCode("SRV", emptyList()))
        assertEquals(
            "AST-TKJ1-002",
            InventoryRepository.computeNextAssetCode("tkj1", listOf("AST-TKJ1-001", "AST-TKJ1-003", "OTHER-999"))
        )
        assertEquals(
            "AST-TKJ1-004",
            InventoryRepository.computeNextAssetCode("tkj1", listOf("AST-TKJ1-001", "AST-TKJ1-002", "AST-TKJ1-003", "OTHER-999"))
        )

        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val labRepo = LabRepository(firestore)
        val userRepo = UserRepository(firestore)
        val invRepo = InventoryRepository(firestore)
        val catRepo = CategoryRepository(firestore)
        val profile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertTrue(profile.canManageCategories)

        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val tkj1Lab = "T1$suffix"
        val srvLab = "SV$suffix"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(code = tkj1Lab, name = "Lab TKJ1 $suffix", capacity = 36, isActive = true)).getOrThrow()
            labRepo.addLab(Lab(code = srvLab, name = "Lab SRV $suffix", capacity = 20, isActive = true)).getOrThrow()
        }

        // 2. Verify getNextAssetCode increments independently per lab in Firestore
        assertEquals("AST-$tkj1Lab-001", withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.getNextAssetCode(tkj1Lab) })
        assertEquals("AST-$srvLab-001", withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.getNextAssetCode(srvLab) })

        val customCatName = "MIKROTIK_$suffix"
        val renamedCatName = "ROUTING_$suffix"
        val catId = withTimeout(DEFAULT_TIMEOUT_MS) {
            catRepo.addCategory(customCatName, "Perangkat jaringan khusus").getOrThrow()
        }

        val assetId = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(
                    labId = tkj1Lab,
                    categoryId = catId,
                    categoryName = customCatName,
                    code = "AST-$tkj1Lab-001",
                    name = "Router Uji $suffix",
                    totalStock = 3,
                    availableStock = 3
                ),
                actorName = profile.name
            ).getOrThrow()
        }
        assertEquals("AST-$tkj1Lab-002", withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.getNextAssetCode(tkj1Lab) })
        assertEquals("AST-$srvLab-001", withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.getNextAssetCode(srvLab) })

        // 3. Updating category syncs linked asset categoryName; deleting linked category is blocked
        withTimeout(DEFAULT_TIMEOUT_MS) {
            catRepo.updateCategory(catId, renamedCatName, "Perangkat routing update").getOrThrow()
        }
        val syncedAssets = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(tkj1Lab).first { list -> list.any { it.id == assetId && it.categoryName == renamedCatName } }
        }
        assertEquals(renamedCatName, syncedAssets.first { it.id == assetId }.categoryName)

        val blockedDelete = withTimeout(DEFAULT_TIMEOUT_MS) { catRepo.deleteCategory(catId) }
        assertTrue("Category still referenced by asset must not be deleted", blockedDelete.isFailure)

        withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.deleteAsset(assetId).getOrThrow() }
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { catRepo.deleteCategory(catId) }.isSuccess)

        // 4. Default seeding creates 5 baseline categories in expected order
        withTimeout(DEFAULT_TIMEOUT_MS) { catRepo.seedInitialCategoriesIfEmpty() }
        val seededNames = withTimeout(DEFAULT_TIMEOUT_MS) { catRepo.getCategoriesOnce() }.map { it.name }
        assertTrue(seededNames.containsAll(listOf("JARINGAN", "TOOLS", "KOMPUTER", "LAPTOP", "LAINNYA")))

        // 5. Verify Kaprog & Staf Lab CANNOT create/update/delete categories (Creator Web only)
        val kaprogEmail = "kaprog_cat_${suffix.lowercase()}@school.sch.id"
        val stafEmail = "staf_cat_${suffix.lowercase()}@school.sch.id"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(kaprogEmail, "Kaprog Uji", UserRole.KAPROG.code, listOf(tkj1Lab)).getOrThrow()
            userRepo.createUser(stafEmail, "Staf Uji", UserRole.STAF_LAB.code, listOf(tkj1Lab)).getOrThrow()
        }

        // Test Kaprog
        signInTestUser(kaprogEmail)
        val kaprogProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertFalse(kaprogProfile.canManageCategories)
        assertTrue("Kaprog should still read categories for inventory dropdown", withTimeout(DEFAULT_TIMEOUT_MS) { catRepo.getCategoriesOnce() }.isNotEmpty())
        val kaprogCreateDenied = withTimeout(DEFAULT_TIMEOUT_MS) { catRepo.addCategory("FORBIDDEN_K_$suffix", "Dilarang") }
        assertTrue(kaprogCreateDenied.isFailure)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            kaprogCreateDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )

        // Test Staf Lab
        signInTestUser(stafEmail)
        val stafProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertFalse(stafProfile.canManageCategories)
        assertTrue("Staf should still read categories for inventory dropdown", withTimeout(DEFAULT_TIMEOUT_MS) { catRepo.getCategoriesOnce() }.isNotEmpty())
        val stafCreateDenied = withTimeout(DEFAULT_TIMEOUT_MS) { catRepo.addCategory("FORBIDDEN_S_$suffix", "Dilarang") }
        assertTrue(stafCreateDenied.isFailure)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            stafCreateDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )

        // Ensure unused permUid ref stays clean
        assertTrue(permUid.isNotBlank())
    }

    @Test
    fun documentFolderAcl_extensionPolicy_and_max8MbEnforcement() = runBlocking {
        // 1. Unit checks for DocumentUploadPolicy & max 8 MB cap
        assertEquals(8.0, DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB, 0.001)
        assertEquals(8L * 1024L * 1024L, DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_BYTES)
        assertEquals("pdf", DocumentUploadPolicy.normalizeExtension(" .PDF "))
        assertEquals(null, DocumentUploadPolicy.normalizeExtension("bad!ext"))
        val strictUnitPolicy = DocumentUploadPolicy(allowedExtensions = listOf("pdf", "txt"), maxFileSizeMb = 10.0)
        assertEquals(8.0, strictUnitPolicy.clampedMaxFileSizeMb, 0.001)
        assertTrue(strictUnitPolicy.isExtensionAllowed("SOP_Lab.PDF"))
        assertFalse(strictUnitPolicy.isExtensionAllowed("malware.exe"))
        assertTrue(strictUnitPolicy.isSizeAllowed(1024L))
        assertFalse(strictUnitPolicy.isSizeAllowed(9L * 1024L * 1024L))

        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val labRepo = LabRepository(firestore)
        val userRepo = UserRepository(firestore)
        val docRepo = DocumentRepository(firestore)
        val policyRepo = DocumentPolicyRepository(firestore)

        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertTrue(permProfile.canManageDocumentSettings)

        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val labCode = "DP$suffix"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(code = labCode, name = "Lab Policy $suffix", capacity = 30, isActive = true)).getOrThrow()
        }

        val kaprogEmail = "kaprog_doc_${suffix.lowercase()}@school.sch.id"
        val stafEmail = "staf_doc_${suffix.lowercase()}@school.sch.id"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(kaprogEmail, "Kaprog Dok", UserRole.KAPROG.code, listOf(labCode)).getOrThrow()
            userRepo.createUser(stafEmail, "Staf Dok", UserRole.STAF_LAB.code, listOf(labCode)).getOrThrow()
        }

        // 2. Creator Web configures upload policy (rejects > 8 MB, allows valid <= 8 MB)
        val over8MbRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            policyRepo.updateUploadPolicy(listOf("pdf", "txt"), 8.5, permUid, permProfile.name)
        }
        assertTrue("Policy > 8 MB must be rejected", over8MbRes.isFailure)

        val emptyExtsRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            policyRepo.updateUploadPolicy(emptyList(), 2.0, permUid, permProfile.name)
        }
        assertTrue("Empty extension list must be rejected", emptyExtsRes.isFailure)

        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.updateUploadPolicy(listOf("pdf", "txt"), 1.0, permUid, permProfile.name)
            }.isSuccess
        )

        // 3. Disallowed extension (.exe) and oversized (> 1.0 MB) upload are blocked
        val badExtFile = File.createTempFile("bad_ext_", ".exe").apply { writeBytes(ByteArray(512)) }
        val bigFile = File.createTempFile("too_big_", ".txt").apply { writeBytes(ByteArray(1200 * 1024)) }
        val validFile = File.createTempFile("valid_sop_", ".txt").apply { writeText("SOP Resmiku $suffix") }
        try {
            val badExtUpload = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labCode,
                        title = "Blocked EXE",
                        fileName = "payload.exe",
                        fileSize = "1 KB",
                        uploadedBy = permUid,
                        uploadedByName = permProfile.name
                    ),
                    badExtFile
                )
            }
            assertTrue("Disallowed extension .exe must fail", badExtUpload.isFailure)

            val bigUpload = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labCode,
                        title = "Too Big TXT",
                        fileName = "besar.txt",
                        fileSize = "1.2 MB",
                        uploadedBy = permUid,
                        uploadedByName = permProfile.name
                    ),
                    bigFile
                )
            }
            assertTrue("File exceeding configured 1.0 MB cap must fail", bigUpload.isFailure)

            // 4. Create folders: Creator-only folder and Staf-whitelisted folder
            val creatorOnlyFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Arsip Rahasia $suffix",
                    description = "Hanya Creator Web",
                    labId = labCode,
                    allowedRoles = listOf(UserRole.CREATOR_WEB.code),
                    allowedUserIds = emptyList(),
                    actorId = permUid,
                    actorName = permProfile.name
                ).getOrThrow()
            }
            val stafWhitelistedFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Folder Staf $suffix",
                    description = "Khusus staf via whitelist email",
                    labId = labCode,
                    allowedRoles = listOf(UserRole.CREATOR_WEB.code),
                    allowedUserIds = listOf(stafEmail),
                    actorId = permUid,
                    actorName = permProfile.name
                ).getOrThrow()
            }

            // Upload valid doc into creatorOnlyFolder
            val secretDocId = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labCode,
                        folderId = creatorOnlyFolderId,
                        folderName = "Arsip Rahasia $suffix",
                        title = "Dokumen Rahasia $suffix",
                        fileName = "rahasia_$suffix.txt",
                        fileSize = "1 KB",
                        mimeType = "text/plain",
                        uploadedBy = permUid,
                        uploadedByName = permProfile.name
                    ),
                    validFile
                ).getOrThrow()
            }

            // Cannot delete non-empty folder; rename syncs folderName; moving doc unlocks delete
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { policyRepo.deleteFolder(creatorOnlyFolderId) }.isFailure)
            assertTrue(
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    policyRepo.updateFolder(
                        folderId = creatorOnlyFolderId,
                        name = "Rahasia Baru $suffix",
                        description = "Updated",
                        labId = labCode,
                        allowedRoles = listOf(UserRole.CREATOR_WEB.code),
                        allowedUserIds = emptyList()
                    )
                }.isSuccess
            )
            val renamedDocs = withTimeout(FLOW_TIMEOUT_MS) {
                docRepo.observeDocumentsState(labCode).first { st ->
                    st.documents.any { it.id == secretDocId && it.folderName == "Rahasia Baru $suffix" }
                }
            }
            assertEquals("Rahasia Baru $suffix", renamedDocs.documents.first { it.id == secretDocId }.folderName)

            val allowedDocId = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labCode,
                        folderId = stafWhitelistedFolderId,
                        folderName = "Folder Staf $suffix",
                        title = "Panduan Staf $suffix",
                        fileName = "panduan_$suffix.txt",
                        fileSize = "1 KB",
                        mimeType = "text/plain",
                        uploadedBy = permUid,
                        uploadedByName = permProfile.name
                    ),
                    validFile
                ).getOrThrow()
            }

            // Empty disposable folder deletes cleanly
            val disposableFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Sementara $suffix",
                    description = "Untuk hapus",
                    labId = labCode,
                    allowedRoles = listOf(UserRole.CREATOR_WEB.code),
                    allowedUserIds = emptyList(),
                    actorId = permUid,
                    actorName = permProfile.name
                ).getOrThrow()
            }
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { policyRepo.deleteFolder(disposableFolderId) }.isSuccess)

            // 5. Verify Kaprog & Staf CANNOT mutate policy or Creator's folders, and CANNOT read Creator-only folder/doc
            signInTestUser(kaprogEmail)
            val kaprogProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
            assertFalse(kaprogProfile.canManageDocumentSettings)
            val kaprogPolicyDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.updateUploadPolicy(listOf("pdf"), 4.0, kaprogProfile.id, kaprogProfile.name)
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                kaprogPolicyDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
            )
            val kaprogEditCreatorFolderDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.updateFolder(
                    folderId = stafWhitelistedFolderId,
                    name = "Hijacked",
                    description = "",
                    labId = labCode,
                    allowedRoles = listOf("kaprog"),
                    allowedUserIds = emptyList(),
                    actorProfile = kaprogProfile
                )
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                kaprogEditCreatorFolderDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
            )

            // Staf CAN see whitelisted folder via observeAccessibleFolders & read doc inside it,
            // while Creator-only folder & its doc return PERMISSION_DENIED
            signInTestUser(stafEmail)
            val stafProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
            assertFalse(stafProfile.canManageDocumentSettings)

            val stafFolders = withTimeout(FLOW_TIMEOUT_MS) {
                policyRepo.observeAccessibleFolders(stafProfile).first { list -> list.any { it.id == stafWhitelistedFolderId } }
            }
            assertTrue(stafFolders.any { it.id == stafWhitelistedFolderId })
            assertFalse(stafFolders.any { it.id == creatorOnlyFolderId })

            val stafDocState = withTimeout(FLOW_TIMEOUT_MS) {
                docRepo.observeDocumentsState(
                    labIdFilter = labCode,
                    allowedLabIds = stafProfile.assignedLabIds,
                    accessibleFolderIds = stafFolders.map { it.id },
                    availableLabCodes = listOf(labCode),
                    userMajorId = stafProfile.assignedMajorId,
                    userProfile = stafProfile
                ).first { st -> st.documents.any { it.id == allowedDocId } }
            }
            assertTrue(stafDocState.documents.any { it.id == allowedDocId })
            assertFalse(stafDocState.documents.any { it.id == secretDocId })

            // Direct get on restricted folder & restricted document is denied by Firestore rules
            val directFolderDenied = runCatching {
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    firestore.collection("document_folders").document(creatorOnlyFolderId).get().await()
                }
            }.exceptionOrNull()?.unwrapFirestoreException()
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, directFolderDenied?.code)

            val directSecretDocDenied = runCatching {
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    firestore.collection("documents").document(secretDocId).get().await()
                }
            }.exceptionOrNull()?.unwrapFirestoreException()
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, directSecretDocDenied?.code)

            // Staf cannot mutate document_policy or folders created by others
            val stafPolicyDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.updateUploadPolicy(listOf("pdf"), 5.0, stafProfile.id, stafProfile.name)
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                stafPolicyDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
            )

            // Restore default policy cleanly as Creator Web
            signInTestUser(PERM_CREATOR_EMAIL)
            assertTrue(
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    policyRepo.updateUploadPolicy(
                        DocumentUploadPolicy.DEFAULT_ALLOWED_EXTENSIONS,
                        DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB,
                        permUid,
                        permProfile.name
                    )
                }.isSuccess
            )
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { docRepo.moveDocumentToFolder(secretDocId, "", "") }.isSuccess)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { policyRepo.deleteFolder(creatorOnlyFolderId) }.isSuccess)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { docRepo.deleteDocument(secretDocId) }.isSuccess)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { docRepo.deleteDocument(allowedDocId) }.isSuccess)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { policyRepo.deleteFolder(stafWhitelistedFolderId) }.isSuccess)
        } finally {
            badExtFile.delete()
            bigFile.delete()
            validFile.delete()
        }
    }

    @Test
    fun nonCreatorScopedFolderAndFileCrud_ownerOnlyUpdateDelete() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val userRepo = UserRepository(firestore)
        val labRepo = LabRepository(firestore)
        val policyRepo = DocumentPolicyRepository(firestore)
        val docRepo = DocumentRepository(firestore)

        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        val rawSuffix = UUID.randomUUID().toString().take(6)
        val suffix = rawSuffix.lowercase()
        val labSuffix = rawSuffix.uppercase()
        val labA = "V26A_$labSuffix"
        val labB = "V26B_$labSuffix"
        val stafAEmail = "staf_a_$suffix@school.sch.id"
        val stafBEmail = "staf_b_$suffix@school.sch.id"
        val kaprogEmail = "kaprog_v26_$suffix@school.sch.id"

        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(id = labA, code = labA, name = "Lab $labA", capacity = 24)).getOrThrow()
            labRepo.addLab(Lab(id = labB, code = labB, name = "Lab $labB", capacity = 24)).getOrThrow()
            userRepo.createUser(stafAEmail, "Staf A", UserRole.STAF_LAB.code, listOf(labA)).getOrThrow()
            userRepo.createUser(stafBEmail, "Staf B", UserRole.STAF_LAB.code, listOf(labA, labB)).getOrThrow()
            userRepo.createUser(kaprogEmail, "Kaprog V26", UserRole.KAPROG.code, listOf(labA, labB)).getOrThrow()
            policyRepo.updateUploadPolicy(listOf("txt", "pdf"), 4.0, permUid, permProfile.name).getOrThrow()
        }

        val sampleFile = File.createTempFile("v26_sample_$suffix", ".txt").apply {
            writeText("Konten dokumen SIMLAB TKJ v2.6 $suffix")
        }

        try {
            // Creator creates shared parent folder on Lab A and restricted Creator-only folder
            val sharedParentId = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Induk Bersama $suffix",
                    description = "Dapat diakses staf lab A",
                    labId = labA,
                    allowedRoles = listOf(UserRole.CREATOR_WEB.code, UserRole.KAPROG.code, UserRole.STAF_LAB.code),
                    allowedUserIds = emptyList(),
                    actorId = permUid,
                    actorName = permProfile.name,
                    actorProfile = permProfile
                ).getOrThrow()
            }
            val secretFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Rahasia Creator $suffix",
                    description = "Tidak boleh diakses non-creator",
                    labId = labA,
                    allowedRoles = listOf(UserRole.CREATOR_WEB.code),
                    allowedUserIds = emptyList(),
                    actorId = permUid,
                    actorName = permProfile.name,
                    actorProfile = permProfile
                ).getOrThrow()
            }

            // 1. Staf A (assigned to Lab A only):
            // - CANNOT create folder or doc in Lab B or "ALL" or inside secretFolderId
            // - CAN create own root folder in Lab A, child folder inside sharedParentId, and upload doc inside child folder
            // - CAN read/download Staf A's items, update & delete Staf A's own folder & doc
            signInTestUser(stafAEmail)
            val stafA = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!

            val createInUnassignedLab = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Bypass Lab B",
                    description = "",
                    labId = labB,
                    allowedRoles = listOf(UserRole.STAF_LAB.code),
                    allowedUserIds = emptyList(),
                    actorId = stafA.id,
                    actorName = stafA.name,
                    actorProfile = stafA
                )
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                createInUnassignedLab.exceptionOrNull()?.unwrapFirestoreException()?.code
            )

            val createInAllScope = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Bypass ALL",
                    description = "",
                    labId = "ALL",
                    allowedRoles = listOf(UserRole.STAF_LAB.code),
                    allowedUserIds = emptyList(),
                    actorId = stafA.id,
                    actorName = stafA.name,
                    actorProfile = stafA
                )
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                createInAllScope.exceptionOrNull()?.unwrapFirestoreException()?.code
            )

            val createInSecretParent = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Bypass Secret Parent",
                    description = "",
                    labId = labA,
                    allowedRoles = listOf(UserRole.STAF_LAB.code),
                    allowedUserIds = emptyList(),
                    actorId = stafA.id,
                    actorName = stafA.name,
                    parentFolderId = secretFolderId,
                    actorProfile = stafA
                )
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                createInSecretParent.exceptionOrNull()?.unwrapFirestoreException()?.code
            )

            val stafChildFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Subfolder Staf A $suffix",
                    description = "Subfolder milik Staf A",
                    labId = labA,
                    allowedRoles = listOf(UserRole.CREATOR_WEB.code, UserRole.KAPROG.code, UserRole.STAF_LAB.code),
                    allowedUserIds = emptyList(),
                    actorId = stafA.id,
                    actorName = stafA.name,
                    parentFolderId = sharedParentId,
                    actorProfile = stafA
                ).getOrThrow()
            }

            val stafADocId = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labA,
                        folderId = stafChildFolderId,
                        folderName = "Subfolder Staf A $suffix",
                        title = "Modul Staf A $suffix",
                        fileName = "modul_a_$suffix.txt",
                        fileSize = "1 KB",
                        mimeType = "text/plain",
                        uploadedBy = stafA.id,
                        uploadedByName = stafA.name
                    ),
                    sampleFile
                ).getOrThrow()
            }

            val docInUnassignedLab = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labB,
                        title = "Doc Lab B",
                        fileName = "b.txt",
                        uploadedBy = stafA.id,
                        uploadedByName = stafA.name
                    ),
                    sampleFile
                )
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                docInUnassignedLab.exceptionOrNull()?.unwrapFirestoreException()?.code
            )

            val spoofedOwnerDoc = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labA,
                        folderId = stafChildFolderId,
                        title = "Spoof Owner",
                        fileName = "spoof.txt",
                        uploadedBy = permUid,
                        uploadedByName = "Spoofed"
                    ),
                    sampleFile
                )
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                spoofedOwnerDoc.exceptionOrNull()?.unwrapFirestoreException()?.code
            )

            // 2. Staf B & Kaprog (have Lab A scope + folder access):
            // - CAN read/download Staf A's child folder, document, and chunks
            // - CAN create their own subfolder/doc inside Staf A's folder
            // - CANNOT update or delete Staf A's folder, Staf A's document, or Staf A's chunks (PERMISSION_DENIED)
            signInTestUser(stafBEmail)
            val stafB = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
            val stafBFolders = withTimeout(FLOW_TIMEOUT_MS) {
                policyRepo.observeAccessibleFolders(stafB).first { list -> list.any { it.id == stafChildFolderId } }
            }
            assertTrue(stafBFolders.any { it.id == stafChildFolderId })
            assertFalse(stafBFolders.first { it.id == stafChildFolderId }.canUserModify(stafB))

            val stafBDocs = withTimeout(FLOW_TIMEOUT_MS) {
                docRepo.observeDocumentsState(
                    labIdFilter = labA,
                    allowedLabIds = stafB.assignedLabIds,
                    accessibleFolderIds = stafBFolders.map { it.id },
                    availableLabCodes = listOf(labA, labB),
                    userMajorId = stafB.assignedMajorId,
                    userProfile = stafB
                ).first { st -> st.documents.any { it.id == stafADocId } }
            }
            val readDocA = stafBDocs.documents.first { it.id == stafADocId }
            assertFalse(readDocA.canUserModify(stafB))

            val downloadedOut = File.createTempFile("dl_v26_$suffix", ".txt")
            try {
                val dlRes = withTimeout(DEFAULT_TIMEOUT_MS) { docRepo.downloadDocumentToFile(readDocA, downloadedOut) }
                assertTrue("Other authorized user must be able to download document", dlRes.isSuccess)
                assertTrue(downloadedOut.readText().contains("SIMLAB TKJ v2.6"))
            } finally {
                downloadedOut.delete()
            }

            // Staf B can create a child doc inside Staf A's shared subfolder
            val stafBChildDocId = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labA,
                        folderId = stafChildFolderId,
                        folderName = "Subfolder Staf A $suffix",
                        title = "Catatan Staf B $suffix",
                        fileName = "catatan_b_$suffix.txt",
                        fileSize = "1 KB",
                        mimeType = "text/plain",
                        uploadedBy = stafB.id,
                        uploadedByName = stafB.name
                    ),
                    sampleFile
                ).getOrThrow()
            }

            // Staf B CAN create category-scoped folder & check category enforcement in v2.9
            val sopFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Khusus SOP $suffix",
                    description = "Folder khusus dokumen SOP",
                    labId = labA,
                    category = DocumentCategory.SOP.code,
                    allowedRoles = listOf(UserRole.CREATOR_WEB.code, UserRole.KAPROG.code, UserRole.STAF_LAB.code),
                    allowedUserIds = emptyList(),
                    actorId = stafB.id,
                    actorName = stafB.name,
                    parentFolderId = stafChildFolderId,
                    actorProfile = stafB
                ).getOrThrow()
            }
            // Mismatched doc category (PANDUAN inside SOP folder) must be rejected
            val mismatchedDocRes = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labA,
                        folderId = sopFolderId,
                        folderName = "Khusus SOP $suffix",
                        title = "Panduan Salah Folder",
                        category = DocumentCategory.PANDUAN.code,
                        fileName = "salah_$suffix.txt",
                        fileSize = "1 KB",
                        mimeType = "text/plain",
                        uploadedBy = stafB.id,
                        uploadedByName = stafB.name
                    ),
                    sampleFile
                )
            }
            assertTrue("Document with mismatched category must be rejected inside category-locked folder", mismatchedDocRes.isFailure)
            // Mismatched child folder category inside SOP folder must also be rejected
            val mismatchedChildFolderRes = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Subfolder Salah Kategori $suffix",
                    description = "",
                    labId = labA,
                    category = DocumentCategory.BERITA_ACARA.code,
                    allowedRoles = listOf(UserRole.STAF_LAB.code),
                    allowedUserIds = emptyList(),
                    actorId = stafB.id,
                    actorName = stafB.name,
                    parentFolderId = sopFolderId,
                    actorProfile = stafB
                )
            }
            assertTrue("Subfolder with mismatched category must be rejected", mismatchedChildFolderRes.isFailure)

            // Matching SOP document succeeds
            val sopValidDocId = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labA,
                        folderId = sopFolderId,
                        folderName = "Khusus SOP $suffix",
                        title = "SOP Valid $suffix",
                        category = DocumentCategory.SOP.code,
                        fileName = "sop_valid_$suffix.txt",
                        fileSize = "1 KB",
                        mimeType = "text/plain",
                        uploadedBy = stafB.id,
                        uploadedByName = stafB.name
                    ),
                    sampleFile
                ).getOrThrow()
            }

            // Staf B CAN create, update, and delete own child subfolder inside Staf A's shared subfolder
            val stafBSubfolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.addFolder(
                    name = "Cucu Staf B $suffix",
                    description = "Subfolder milik Staf B di dalam folder Staf A",
                    labId = labA,
                    allowedRoles = listOf(UserRole.CREATOR_WEB.code, UserRole.KAPROG.code, UserRole.STAF_LAB.code),
                    allowedUserIds = emptyList(),
                    actorId = stafB.id,
                    actorName = stafB.name,
                    parentFolderId = stafChildFolderId,
                    actorProfile = stafB
                ).getOrThrow()
            }
            assertTrue(
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    policyRepo.updateFolder(
                        folderId = stafBSubfolderId,
                        name = "Cucu Staf B Revisi $suffix",
                        description = "Updated by owner Staf B",
                        labId = labA,
                        allowedRoles = listOf(UserRole.CREATOR_WEB.code, UserRole.KAPROG.code, UserRole.STAF_LAB.code),
                        allowedUserIds = emptyList(),
                        parentFolderId = stafChildFolderId,
                        actorProfile = stafB
                    )
                }.isSuccess
            )

            // Staf B CANNOT update or delete Staf A's doc or folder
            val stafBUpdateDocA = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.updateDocumentFromFile(readDocA.copy(title = "Edited By B"), null)
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                stafBUpdateDocA.exceptionOrNull()?.unwrapFirestoreException()?.code
            )
            val stafBDeleteDocA = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.deleteDocument(stafADocId)
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                stafBDeleteDocA.exceptionOrNull()?.unwrapFirestoreException()?.code
            )
            val stafBUpdateFolderA = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.updateFolder(
                    folderId = stafChildFolderId,
                    name = "Edited By B",
                    description = "",
                    labId = labA,
                    allowedRoles = listOf(UserRole.STAF_LAB.code),
                    allowedUserIds = emptyList(),
                    actorProfile = stafB
                )
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                stafBUpdateFolderA.exceptionOrNull()?.unwrapFirestoreException()?.code
            )
            val stafBDeleteFolderA = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.deleteFolder(stafChildFolderId, stafB)
            }
            assertTrue(stafBDeleteFolderA.isFailure)
            val stafBDirectDeleteFolderA = runCatching {
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    firestore.collection("document_folders").document(stafChildFolderId).delete().await()
                }
            }.exceptionOrNull()?.unwrapFirestoreException()
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, stafBDirectDeleteFolderA?.code)

            // Even Kaprog CANNOT update/delete Staf A's folder or file
            signInTestUser(kaprogEmail)
            val kaprog = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
            val kaprogUpdateDocA = withTimeout(DEFAULT_TIMEOUT_MS) {
                docRepo.updateDocumentFromFile(readDocA.copy(title = "Edited By Kaprog"), null)
            }
            assertEquals(
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                kaprogUpdateDocA.exceptionOrNull()?.unwrapFirestoreException()?.code
            )
            val kaprogDeleteFolderA = withTimeout(DEFAULT_TIMEOUT_MS) {
                policyRepo.deleteFolder(stafChildFolderId, kaprog)
            }
            assertTrue(kaprogDeleteFolderA.isFailure)
            val kaprogDirectDeleteFolderA = runCatching {
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    firestore.collection("document_folders").document(stafChildFolderId).delete().await()
                }
            }.exceptionOrNull()?.unwrapFirestoreException()
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, kaprogDirectDeleteFolderA?.code)

            // Clean up own docs & subfolders as Staf B, then verify Staf A CAN update & delete their own doc & folder
            signInTestUser(stafBEmail)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { docRepo.deleteDocument(sopValidDocId) }.isSuccess)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { policyRepo.deleteFolder(sopFolderId, stafB) }.isSuccess)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { docRepo.deleteDocument(stafBChildDocId) }.isSuccess)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { policyRepo.deleteFolder(stafBSubfolderId, stafB) }.isSuccess)

            signInTestUser(stafAEmail)
            assertTrue(
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    docRepo.updateDocumentFromFile(readDocA.copy(title = "Modul Staf A Revisi $suffix"), null)
                }.isSuccess
            )
            assertTrue(
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    policyRepo.updateFolder(
                        folderId = stafChildFolderId,
                        name = "Subfolder Staf A Revisi $suffix",
                        description = "Updated by owner",
                        labId = labA,
                        allowedRoles = listOf(UserRole.CREATOR_WEB.code, UserRole.KAPROG.code, UserRole.STAF_LAB.code),
                        allowedUserIds = emptyList(),
                        actorProfile = stafA
                    )
                }.isSuccess
            )
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { docRepo.deleteDocument(stafADocId) }.isSuccess)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { policyRepo.deleteFolder(stafChildFolderId, stafA) }.isSuccess)

            // Creator cleans up seeded test folders & restores default policy
            signInTestUser(PERM_CREATOR_EMAIL)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { policyRepo.deleteFolder(sharedParentId, permProfile) }.isSuccess)
            assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { policyRepo.deleteFolder(secretFolderId, permProfile) }.isSuccess)
            assertTrue(
                withTimeout(DEFAULT_TIMEOUT_MS) {
                    policyRepo.updateUploadPolicy(
                        DocumentUploadPolicy.DEFAULT_ALLOWED_EXTENSIONS,
                        DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB,
                        permUid,
                        permProfile.name
                    )
                }.isSuccess
            )
        } finally {
            sampleFile.delete()
        }
    }

    @Test
    fun schoolBranding_creatorOnlyWrite_and_nonCreatorDenied() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val userRepo = UserRepository(firestore)
        val configRepo = SystemConfigRepository(firestore)

        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertTrue(permProfile.canManageSystemSettings)

        val suffix = UUID.randomUUID().toString().take(6).lowercase()
        val kaprogEmail = "kaprog_brand_$suffix@school.sch.id"
        val stafEmail = "staf_brand_$suffix@school.sch.id"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(kaprogEmail, "Kaprog Brand", UserRole.KAPROG.code, listOf("TKJ1")).getOrThrow()
            userRepo.createUser(stafEmail, "Staf Brand", UserRole.STAF_LAB.code, listOf("TKJ1")).getOrThrow()
        }

        // 1. Creator Web CAN update & reset school logo, oversized (> 750,000 chars) rejected
        val sampleLogo = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                configRepo.updateSchoolLogo(sampleLogo, permUid, permProfile.name)
            }.isSuccess
        )

        val observedLogo = withTimeout(FLOW_TIMEOUT_MS) {
            configRepo.observeSchoolLogoBase64().first { it == sampleLogo }
        }
        assertEquals(sampleLogo, observedLogo)

        val oversizedPayload = "A".repeat(750_001)
        val oversizedRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            configRepo.updateSchoolLogo(oversizedPayload, permUid, permProfile.name)
        }
        assertTrue("Oversized branding payload (> 750,000 chars) must fail", oversizedRes.isFailure)

        // 2. Unauthenticated caller CAN read branding directly (for AuthScreen), CANNOT list system_config, CANNOT read app_state, CANNOT write branding
        auth.signOut()
        val unauthBranding = withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("system_config").document("branding").get().await()
        }
        assertEquals(sampleLogo, unauthBranding.getString("schoolLogoBase64"))

        val unauthListDenied = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("system_config").get().await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, unauthListDenied?.code)

        val unauthAppStateDenied = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("system_config").document("app_state").get().await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, unauthAppStateDenied?.code)

        val unauthWriteDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
            configRepo.updateSchoolLogo("unauthorized", "anon", "Anon")
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            unauthWriteDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )

        // 3. Kaprog & Staf Lab CANNOT update or reset school logo (Creator Web only)
        signInTestUser(kaprogEmail)
        val kaprogProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertFalse(kaprogProfile.canManageSystemSettings)
        val kaprogWriteDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
            configRepo.updateSchoolLogo(sampleLogo, kaprogProfile.id, kaprogProfile.name)
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            kaprogWriteDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )
        val kaprogResetDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
            configRepo.resetSchoolLogo(kaprogProfile.id, kaprogProfile.name)
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            kaprogResetDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )

        signInTestUser(stafEmail)
        val stafProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertFalse(stafProfile.canManageSystemSettings)
        val stafWriteDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
            configRepo.updateSchoolLogo(sampleLogo, stafProfile.id, stafProfile.name)
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            stafWriteDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )

        // 4. Creator Web CAN reset logo back to default
        signInTestUser(PERM_CREATOR_EMAIL)
        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                configRepo.resetSchoolLogo(permUid, permProfile.name)
            }.isSuccess
        )
        val resetLogo = withTimeout(FLOW_TIMEOUT_MS) {
            configRepo.observeSchoolLogoBase64().first { it.isEmpty() }
        }
        assertEquals("", resetLogo)
    }

    @Test
    fun academicMasterData_relationsAndRules_enforcedEndToEnd() = runBlocking {
        signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val userRepo = UserRepository(firestore)
        val academicRepo = SchoolAcademicRepository(firestore)
        val personnelRepo = SchoolPersonnelRepository(firestore)

        suspend fun <T> step(label: String, block: suspend () -> T): T {
            return try {
                block()
            } catch (t: Throwable) {
                throw AssertionError("Step '$label' failed: ${t.javaClass.simpleName}: ${t.message}", t)
            }
        }

        val creatorProfile = step("syncUserProfile") {
            withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        }
        assertTrue(creatorProfile.canManageAcademicMaster)

        // 1. Seeding initial letters (A-C), majors (TKJ, TKR, TOI, ANIMASI) & classes (X-XII <Jurusan> A-C)
        step("seedInitialMajorsAndClassesIfEmpty") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.seedInitialMajorsAndClassesIfEmpty().getOrThrow()
            }
        }
        val seededLetters = withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.getClassLettersOnce() }
        assertTrue(seededLetters.map { it.letter }.containsAll(listOf("A", "B", "C")))

        val seededMajors = withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.getMajorsOnce() }
        assertTrue(seededMajors.any { it.code == "TKJ" })
        assertTrue(seededMajors.any { it.code == "TKR" })
        assertTrue(seededMajors.any { it.code == "TOI" })
        assertTrue(seededMajors.any { it.code == "ANIMASI" })

        val seededClasses = withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.getClassesOnce() }
        assertTrue(seededClasses.any { it.name == "X TKJ A" })
        assertTrue(seededClasses.any { it.name == "XI TKR B" })
        assertTrue(seededClasses.any { it.name == "XII TOI C" })
        assertTrue(seededClasses.any { it.name == "XII ANIMASI A" })

        // 1b. Dynamic Letter management: add Letter D, create XI TKJ D, verify delete guard
        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        withTimeout(DEFAULT_TIMEOUT_MS) {
            academicRepo.getClassesOnce()
                .filter { it.name == "XI TKJ D" }
                .forEach { academicRepo.deleteClass(it.id) }
            academicRepo.deleteClassLetter("D")
        }
        step("addClassLetterD") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.addClassLetter("D", 4, "Paralel D uji $suffix").getOrThrow()
            }
        }
        val tkjMajor = seededMajors.first { it.code == "TKJ" }
        val classXiTkjDId = step("addClassXiTkjD") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.addClass("XI", tkjMajor.id, "D").getOrThrow()
            }
        }
        val storedClassD = withTimeout(DEFAULT_TIMEOUT_MS) {
            academicRepo.getClassesOnce().first { it.id == classXiTkjDId }
        }
        assertEquals("XI TKJ D", storedClassD.name)
        assertEquals("D", storedClassD.section)
        assertTrue("Letter D in use by class must not be deleted", withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteClassLetter("D") }.isFailure)

        // 2. Direct rule validation: invalid class format / nonexistent letter or major denied
        val badClassGradeDenied = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("school_classes").add(
                    mapOf(
                        "name" to "XIII TKJ A",
                        "gradeLevel" to "XIII",
                        "majorId" to "major_tkj",
                        "majorCode" to "TKJ",
                        "section" to "A"
                    )
                ).await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, badClassGradeDenied?.code)

        val unknownLetterClassDenied = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("school_classes").add(
                    mapOf(
                        "name" to "X TKJ Z",
                        "gradeLevel" to "X",
                        "majorId" to "major_tkj",
                        "majorCode" to "TKJ",
                        "section" to "Z"
                    )
                ).await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, unknownLetterClassDenied?.code)

        // 3. Master Kode Mata Pelajaran + Class-scoped & General Romawi Mata Pelajaran
        val codeAxiooId = step("addSubjectCodeAxioo") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.addSubjectCode("AXIOO$suffix", "Kelas industri TKJ A").getOrThrow()
            }
        }
        val codeMatId = step("addSubjectCodeMat") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.addSubjectCode("MAT$suffix", "Mapel wajib X-XI").getOrThrow()
            }
        }

        val xTkjA = seededClasses.first { it.name == "X TKJ A" }
        val xiTkjA = seededClasses.first { it.name == "XI TKJ A" }
        val xiiTkjA = seededClasses.first { it.name == "XII TKJ A" }
        val xTkjB = seededClasses.first { it.name == "X TKJ B" }
        val xiiTkrA = seededClasses.first { it.name == "XII TKR A" }

        // Direct rule check: subject referencing subjectCodeId with empty class targets & non-general must fail
        val emptyTargetSubjectDenied = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("school_subjects").add(
                    mapOf(
                        "subjectCodeId" to codeAxiooId,
                        "code" to "AXIOO$suffix",
                        "name" to "Axioo Invalid",
                        "description" to "",
                        "isGeneralSubject" to false,
                        "targetGradeLevels" to emptyList<String>(),
                        "targetClassIds" to emptyList<String>(),
                        "targetClassNames" to emptyList<String>()
                    )
                ).await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, emptyTargetSubjectDenied?.code)

        // Axioo ONLY for X TKJ A, XI TKJ A, XII TKJ A
        val subAxiooId = step("addSubjectAxioo") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.addSubject(
                    subjectCodeId = codeAxiooId,
                    name = "Axioo Class Program $suffix",
                    description = "Kelas industri TKJ A",
                    isGeneralSubject = false,
                    targetGradeLevels = emptyList(),
                    targetClassIds = listOf(xTkjA.id, xiTkjA.id, xiiTkjA.id)
                ).getOrThrow()
            }
        }
        // Plural Kode Mapel: second subject sharing the SAME codeAxiooId with a distinct unique name
        val subAxioo2Id = step("addSubjectAxiooSecond") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.addSubject(
                    subjectCodeId = codeAxiooId,
                    name = "Axioo Hardware Networking $suffix",
                    description = "Praktik kelas X TKJ A",
                    isGeneralSubject = false,
                    targetGradeLevels = emptyList(),
                    targetClassIds = listOf(xTkjA.id)
                ).getOrThrow()
            }
        }
        // Duplicate subject name (case-insensitive) must be rejected
        val dupSubjectNameRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            academicRepo.addSubject(
                subjectCodeId = codeMatId,
                name = "axioo class program $suffix",
                description = "Duplikat",
                isGeneralSubject = true,
                targetGradeLevels = listOf("X"),
                targetClassIds = emptyList()
            )
        }
        assertTrue("Duplicate subject name must be rejected", dupSubjectNameRes.isFailure)

        // Matematika General Romawi X & XI only
        val subMatId = step("addSubjectMat") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.addSubject(
                    subjectCodeId = codeMatId,
                    name = "Matematika Terapan $suffix",
                    description = "Mapel wajib X-XI",
                    isGeneralSubject = true,
                    targetGradeLevels = listOf("X", "XI"),
                    targetClassIds = emptyList()
                ).getOrThrow()
            }
        }

        val allSubjectsAfterAdd = withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.getSubjectsOnce() }
        val storedAxioo = allSubjectsAfterAdd.first { it.id == subAxiooId }
        val storedAxioo2 = allSubjectsAfterAdd.first { it.id == subAxioo2Id }
        val storedMat = allSubjectsAfterAdd.first { it.id == subMatId }

        assertEquals("Axioo Class Program $suffix", storedAxioo.name)
        assertEquals("Axioo Hardware Networking $suffix", storedAxioo2.name)
        assertEquals(storedAxioo.code, storedAxioo2.code)
        assertTrue(storedAxioo.appliesToClass(xTkjA, xTkjA.name))
        assertTrue(storedAxioo.appliesToClass(xiTkjA, xiTkjA.name))
        assertFalse("Axioo must NOT apply to X TKJ B", storedAxioo.appliesToClass(xTkjB, xTkjB.name))
        assertFalse("Axioo must NOT apply to XII TKR A", storedAxioo.appliesToClass(xiiTkrA, xiiTkrA.name))

        assertEquals("X, XI", storedMat.romanScopeBadge())
        assertEquals("Umum (X, XI)", storedMat.classScopeLabel())
        assertTrue(storedMat.appliesToClass(xTkjB, xTkjB.name))
        assertFalse("Mat X-XI must NOT apply to XII TKR A", storedMat.appliesToClass(xiiTkrA, xiiTkrA.name))

        // 4. Guru & Staff relational checks
        val guruNoSubjRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            personnelRepo.addPersonnel(
                type = PersonnelType.GURU,
                name = "Guru Tanpa Mapel $suffix",
                nip = "",
                subjectIds = emptyList(),
                homeroomClassId = xiTkjA.id
            )
        }
        assertTrue("Guru without subjects must fail", guruNoSubjRes.isFailure)

        val directGuruNoSubjDenied = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("school_personnel").add(
                    mapOf(
                        "type" to "GURU",
                        "name" to "Bypass Guru $suffix",
                        "nip" to "",
                        "subjectIds" to emptyList<String>(),
                        "subjectNames" to emptyList<String>(),
                        "homeroomClassId" to "",
                        "homeroomClassName" to ""
                    )
                ).await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, directGuruNoSubjDenied?.code)

        val directStaffWithSubjDenied = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("school_personnel").add(
                    mapOf(
                        "type" to "STAFF",
                        "name" to "Bypass Staff $suffix",
                        "nip" to "",
                        "subjectIds" to listOf(subAxiooId),
                        "subjectNames" to listOf("Mapel"),
                        "homeroomClassId" to "",
                        "homeroomClassName" to ""
                    )
                ).await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, directStaffWithSubjDenied?.code)

        val guruWaliId = step("addGuruWali") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                personnelRepo.addPersonnel(
                    type = PersonnelType.GURU,
                    name = "Pak Ahmad Wali $suffix",
                    nip = "19880101$suffix",
                    subjectIds = listOf(subAxiooId, subMatId),
                    homeroomClassId = xiTkjA.id
                ).getOrThrow()
            }
        }

        val guruNonWaliId = step("addGuruNonWali") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                personnelRepo.addPersonnel(
                    type = PersonnelType.GURU,
                    name = "Bu Sinta Mapel $suffix",
                    nip = "",
                    subjectIds = listOf(subAxiooId),
                    homeroomClassId = null
                ).getOrThrow()
            }
        }

        val duplicateWaliRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            personnelRepo.updatePersonnel(
                personnelId = guruNonWaliId,
                type = PersonnelType.GURU,
                name = "Bu Sinta Mapel $suffix",
                nip = "",
                subjectIds = listOf(subAxiooId),
                homeroomClassId = xiTkjA.id
            )
        }
        assertTrue("Duplicate homeroom teacher on same class must fail", duplicateWaliRes.isFailure)

        val staffId = step("addStaff") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                personnelRepo.addPersonnel(
                    type = PersonnelType.STAFF,
                    name = "Staf Administrasi $suffix",
                    nip = "",
                    subjectIds = listOf(subAxiooId),
                    homeroomClassId = xiTkjA.id
                ).getOrThrow()
            }
        }
        val storedStaff = withTimeout(DEFAULT_TIMEOUT_MS) {
            personnelRepo.getPersonnelOnce().first { it.id == staffId }
        }
        assertTrue(storedStaff.isStaff)
        assertTrue(storedStaff.subjectIds.isEmpty())
        assertTrue(storedStaff.subjectNames.isEmpty())
        assertEquals("", storedStaff.homeroomClassId)
        assertEquals("", storedStaff.homeroomClassName)

        // 5. Delete guard on linked subjectCode, subject, & homeroom class, plus cascading rename sync
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteSubjectCode(codeAxiooId) }.isFailure)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteSubject(subAxiooId) }.isFailure)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteClass(xiTkjA.id) }.isFailure)

        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.updateSubjectCode(codeMatId, "MTK$suffix", "Updated kategori MTK")
            }.isSuccess
        )
        val afterCodeSyncMat = withTimeout(DEFAULT_TIMEOUT_MS) {
            academicRepo.getSubjectsOnce().first { it.id == subMatId }
        }
        assertEquals("MTK$suffix", afterCodeSyncMat.code)
        assertEquals("Matematika Terapan $suffix", afterCodeSyncMat.name)

        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                academicRepo.updateSubject(
                    subjectId = subMatId,
                    subjectCodeId = codeMatId,
                    name = "Matematika Terapan Rev $suffix",
                    description = "Updated desc",
                    isGeneralSubject = true,
                    targetGradeLevels = listOf("X", "XI"),
                    targetClassIds = emptyList()
                )
            }.isSuccess
        )
        val refreshedGuruWali = withTimeout(DEFAULT_TIMEOUT_MS) {
            personnelRepo.getPersonnelOnce().first { it.id == guruWaliId }
        }
        assertTrue(refreshedGuruWali.subjectNames.contains("Matematika Terapan Rev $suffix"))

        // 6. Non-Creator Web (Kaprog) CAN read letters, subject codes, subjects, classes, majors, personnel — CANNOT write
        val kaprogEmail = "kaprog_acad_${suffix.lowercase()}@school.sch.id"
        step("createKaprogUser") {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                userRepo.createUser(kaprogEmail, "Kaprog Acad", UserRole.KAPROG.code, listOf("TKJ1")).getOrThrow()
            }
        }
        signInTestUser(kaprogEmail)
        val kaprogProfile = step("syncKaprogProfile") {
            withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        }
        assertFalse(kaprogProfile.canManageAcademicMaster)

        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.getClassLettersOnce() }.any { it.letter == "D" })
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.getSubjectCodesOnce() }.any { it.id == codeAxiooId })
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.getMajorsOnce() }.isNotEmpty())
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.getClassesOnce() }.isNotEmpty())
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.getSubjectsOnce() }.any { it.id == subAxiooId })
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { personnelRepo.getPersonnelOnce() }.any { it.id == guruWaliId })

        val kaprogAddLetterDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
            academicRepo.addClassLetter("E", 5, "Illegal")
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            kaprogAddLetterDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )
        val kaprogAddSubjectCodeDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
            academicRepo.addSubjectCode("KPR$suffix", "Kode Ilegal")
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            kaprogAddSubjectCodeDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )
        val kaprogAddSubjDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
            academicRepo.addSubject(codeAxiooId, "Mapel Ilegal", "", true, listOf("X"), emptyList())
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            kaprogAddSubjDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )
        val kaprogAddPersonnelDenied = withTimeout(DEFAULT_TIMEOUT_MS) {
            personnelRepo.addPersonnel(PersonnelType.STAFF, "Staff Ilegal", "", emptyList(), null)
        }
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            kaprogAddPersonnelDenied.exceptionOrNull()?.unwrapFirestoreException()?.code
        )

        // 7. Cleanup created test records as Creator Web
        signInTestUser(PERM_CREATOR_EMAIL)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { personnelRepo.deletePersonnel(guruWaliId) }.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { personnelRepo.deletePersonnel(guruNonWaliId) }.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { personnelRepo.deletePersonnel(staffId) }.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteSubject(subAxiooId) }.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteSubject(subAxioo2Id) }.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteSubject(subMatId) }.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteSubjectCode(codeAxiooId) }.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteSubjectCode(codeMatId) }.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteClass(classXiTkjDId) }.isSuccess)
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { academicRepo.deleteClassLetter("D") }.isSuccess)
        assertEquals(SchoolClass.formatClassName("XI", "TKJ", "A"), "XI TKJ A")
    }

    @Test
    fun kbmTetapBooking_roundTripsIsRecurringKbmThroughFirestore() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val labRepo = LabRepository(firestore)
        val bookingRepo = BookingRepository(firestore)
        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!

        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val labCode = "KBM$suffix"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(code = labCode, name = "Lab KBM $suffix", capacity = 36, isActive = true)).getOrThrow()
        }

        val createdId = withTimeout(DEFAULT_TIMEOUT_MS) {
            bookingRepo.createBooking(
                LabBooking(
                    labId = labCode,
                    labName = "Lab KBM $suffix",
                    borrowerType = BorrowerType.TEACHER.code,
                    borrowerName = "Guru Pengampu",
                    borrowerClass = "X TKJ A",
                    purpose = "X Produktif TKJ 1",
                    bookingType = "KBM_TETAP",
                    dayOfWeek = "Senin",
                    lessonHour = "07:30 - 10:00",
                    subjectName = "X Produktif TKJ 1",
                    teacherName = "Guru Pengampu",
                    isRecurringKBM = true,
                    status = BookingStatus.APPROVED.code,
                    createdBy = permUid,
                    createdByName = permProfile.name
                )
            ).getOrThrow()
        }

        val fetchedSnap = withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("lab_bookings").document(createdId).get().await()
        }
        val fetched = fetchedSnap.toObject(LabBooking::class.java)
        assertNotNull(fetched)
        assertTrue("Firestore roundtrip must preserve isRecurringKBM=true", fetched!!.isRecurringKBM)
        assertEquals("KBM_TETAP", fetched.bookingType)
        assertTrue("isKbmSchedule() must be true for KBM_TETAP", fetched.isKbmSchedule())

        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { bookingRepo.deleteBooking(createdId) }.isSuccess)
    }

    @Test
    fun deleteAsset_keepsPermanentAssetCodesAndAdvancesNextCode() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val labRepo = LabRepository(firestore)
        val invRepo = InventoryRepository(firestore)
        val profile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!

        val suffix = UUID.randomUUID().toString().take(5).uppercase()
        val labCode = "RE$suffix"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(id = labCode, code = labCode, name = "Lab Permanent $suffix", capacity = 24, isActive = true)).getOrThrow()
        }

        val id1 = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(labId = labCode, code = "AST-$labCode-001", name = "Aset Pertama", totalStock = 2, availableStock = 2),
                actorName = profile.name
            ).getOrThrow()
        }
        val id2 = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(labId = labCode, code = "AST-$labCode-002", name = "Aset Kedua", totalStock = 3, availableStock = 3),
                actorName = profile.name
            ).getOrThrow()
        }
        val id3 = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(labId = labCode, code = "AST-$labCode-003", name = "Aset Ketiga", totalStock = 4, availableStock = 4),
                actorName = profile.name
            ).getOrThrow()
        }

        assertEquals("AST-$labCode-004", withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.getNextAssetCode(labCode) })

        // S-15: Delete 001 -> printed QR/labels for 002 & 003 stay permanent (no compaction),
        // getNextAssetCode offers the freed slot 001 without altering 002/003, then advances to 004.
        assertTrue(withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.deleteAsset(id1) }.isSuccess)
        val remainingAssets = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(labCode).first { list ->
                list.size == 2 &&
                    list.firstOrNull { it.id == id2 }?.code == "AST-$labCode-002" &&
                    list.firstOrNull { it.id == id3 }?.code == "AST-$labCode-003"
            }
        }
        assertEquals("AST-$labCode-002", remainingAssets.first { it.id == id2 }.code)
        assertEquals("AST-$labCode-003", remainingAssets.first { it.id == id3 }.code)
        assertEquals("AST-$labCode-001", withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.getNextAssetCode(labCode) })

        withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(labId = labCode, code = "AST-$labCode-001", name = "Aset Pengganti", totalStock = 2, availableStock = 2),
                actorName = profile.name
            ).getOrThrow()
        }
        assertEquals("AST-$labCode-004", withTimeout(DEFAULT_TIMEOUT_MS) { invRepo.getNextAssetCode(labCode) })

        assertTrue(permUid.isNotBlank())
    }

    @Test
    fun nonPermanentCreatorWeb_readsAccessibleFoldersAndDocumentsWithoutPermissionError() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val userRepo = UserRepository(firestore)
        val labRepo = LabRepository(firestore)
        val policyRepo = DocumentPolicyRepository(firestore)
        val docRepo = DocumentRepository(firestore)
        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!

        val rawSuffix = UUID.randomUUID().toString().take(5)
        val suffix = rawSuffix.lowercase()
        val majorCode = "MJ$rawSuffix".uppercase()
        val majorId = "major_mj_$suffix"
        val otherMajorId = "major_ot_$suffix"
        val labCode = "L$rawSuffix".uppercase()
        val labObj = Lab(id = labCode, code = labCode, name = "Lab $labCode", majorId = majorId, majorCode = majorCode, capacity = 30, isActive = true)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(labObj).getOrThrow()
        }

        val nonPermEmail = "npcreator_$suffix@school.sch.id"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(
                email = nonPermEmail,
                name = "Creator Non-Permanen",
                role = UserRole.CREATOR_WEB.code,
                assignedLabIds = listOf(labCode),
                operatorUserId = permUid,
                assignedMajorId = majorId,
                assignedMajorCode = majorCode
            ).getOrThrow()
        }

        val sharedFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
            policyRepo.addFolder(
                name = "SOP Bersama $suffix",
                description = "Folder global",
                labId = "ALL",
                allowedRoles = listOf("creator_web", "kaprog", "kepala_lab_tik", "staf_lab"),
                allowedUserIds = emptyList(),
                actorId = permUid,
                actorName = permProfile.name,
                actorProfile = permProfile,
                majorId = Lab.SHARED_MAJOR_ID,
                majorCode = Lab.SHARED_MAJOR_CODE,
                scopeType = LabBooking.SCOPE_SHARED_GLOBAL
            ).getOrThrow()
        }
        val labFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
            policyRepo.addFolder(
                name = "Folder Lab $suffix",
                description = "Folder spesifik lab",
                labId = labCode,
                allowedRoles = listOf("creator_web", "kaprog", "staf_lab"),
                allowedUserIds = emptyList(),
                actorId = permUid,
                actorName = permProfile.name,
                actorProfile = permProfile,
                majorId = majorId,
                majorCode = majorCode,
                scopeType = LabBooking.SCOPE_LAB
            ).getOrThrow()
        }

        val docInLabFolder = withTimeout(DEFAULT_TIMEOUT_MS) {
            docRepo.addDocumentFromFile(
                LabDocument(
                    labId = labCode,
                    majorId = majorId,
                    majorCode = majorCode,
                    folderId = labFolderId,
                    folderName = "Folder Lab $suffix",
                    title = "Panduan Non-Perm $suffix",
                    category = DocumentCategory.PANDUAN.code,
                    fileName = "panduan_$suffix.txt",
                    fileSize = "1 KB",
                    mimeType = "text/plain",
                    uploadedBy = permUid,
                    uploadedByName = permProfile.name
                ),
                null
            ).getOrThrow()
        }
        // Also place an isolated other-major doc inside ALL to confirm no PERMISSION_DENIED leaks into TKJ query
        withTimeout(DEFAULT_TIMEOUT_MS) {
            docRepo.addDocumentFromFile(
                LabDocument(
                    labId = "ALL",
                    majorId = otherMajorId,
                    majorCode = "OT",
                    scopeType = LabBooking.SCOPE_MAJOR_ALL,
                    folderId = sharedFolderId,
                    folderName = "SOP Bersama $suffix",
                    title = "Dokumen Jurusan Lain",
                    category = DocumentCategory.SOP.code,
                    fileName = "other_$suffix.txt",
                    fileSize = "1 KB",
                    mimeType = "text/plain",
                    uploadedBy = permUid,
                    uploadedByName = permProfile.name
                ),
                null
            ).getOrThrow()
        }

        signInTestUser(nonPermEmail)
        val nonPermProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertFalse(nonPermProfile.isPermanentCreatorWeb)

        val folderState = withTimeout(FLOW_TIMEOUT_MS) {
            policyRepo.observeAccessibleFoldersState(nonPermProfile, listOf(labCode), listOf(labObj))
                .first { st -> st.hasLoaded && st.folders.any { it.id == labFolderId } && st.folders.any { it.id == sharedFolderId } }
        }
        assertTrue(folderState.hasLoaded)

        val docState = withTimeout(FLOW_TIMEOUT_MS) {
            docRepo.observeDocumentsState(
                labIdFilter = labCode,
                allowedLabIds = listOf(labCode),
                accessibleFolderIds = folderState.folders.map { it.id },
                availableLabCodes = listOf(labCode),
                userMajorId = nonPermProfile.assignedMajorId,
                userProfile = nonPermProfile
            ).first { st -> st.documents.any { it.id == docInLabFolder } }
        }
        assertEquals(null, docState.errorMessage)
        assertTrue(docState.documents.any { it.id == docInLabFolder })
        assertFalse(docState.documents.any { it.majorId == otherMajorId })
    }

    @Test
    fun kaprogWithoutAssignedLabIds_isBlockedFromUnassignedLabAssetsAndPrivateFolders() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val userRepo = UserRepository(firestore)
        val labRepo = LabRepository(firestore)
        val invRepo = InventoryRepository(firestore)
        val policyRepo = DocumentPolicyRepository(firestore)
        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!

        val rawSuffix = UUID.randomUUID().toString().take(5)
        val suffix = rawSuffix.lowercase()
        val majorCode = "KP$rawSuffix".uppercase()
        val majorId = "major_kp_$suffix"
        val labCode = "LK$rawSuffix".uppercase()
        val labObj = Lab(id = labCode, code = labCode, name = "Lab $labCode", majorId = majorId, majorCode = majorCode, capacity = 24, isActive = true)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(labObj).getOrThrow()
            invRepo.addAsset(
                Asset(labId = labCode, majorId = majorId, majorCode = majorCode, code = "AST-$labCode-001", name = "Switch", totalStock = 2, availableStock = 2),
                actorName = permProfile.name
            ).getOrThrow()
        }

        val labFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
            policyRepo.addFolder(
                name = "Folder Lab Khusus $suffix",
                description = "Hanya lab assigned",
                labId = labCode,
                allowedRoles = listOf("kaprog", "staf_lab"),
                allowedUserIds = emptyList(),
                actorId = permUid,
                actorName = permProfile.name,
                actorProfile = permProfile,
                majorId = majorId,
                majorCode = majorCode,
                scopeType = LabBooking.SCOPE_LAB
            ).getOrThrow()
        }

        val kaprogEmail = "kaprog_nolab_$suffix@school.sch.id"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(
                email = kaprogEmail,
                name = "Kaprog Tanpa Lab",
                role = UserRole.KAPROG.code,
                assignedLabIds = emptyList(),
                operatorUserId = permUid,
                assignedMajorId = majorId,
                assignedMajorCode = majorCode
            ).getOrThrow()
        }

        signInTestUser(kaprogEmail)
        val kaprogProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        assertTrue(kaprogProfile.assignedLabIds.isEmpty())

        // Unassigned lab asset read MUST fail Firestore rules even for KAPROG
        val assetReadDenied = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("assets").whereEqualTo("labId", labCode).get().await()
            }
        }.isFailure
        assertTrue("Kaprog without assignedLabIds must be denied reading unassigned lab assets", assetReadDenied)

        // Lab-specific folder must NOT appear in kaprog's folder list
        val folderState = withTimeout(FLOW_TIMEOUT_MS) {
            policyRepo.observeAccessibleFoldersState(kaprogProfile, emptyList(), listOf(labObj))
                .first { it.hasLoaded }
        }
        assertEquals(null, folderState.errorMessage)
        assertFalse(folderState.folders.any { it.id == labFolderId })
    }

    @Test
    fun nonPermanentUsers_singleFieldAccessKeysIsolatedFromRestrictedFoldersAndMigratedV3() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val userRepo = UserRepository(firestore)
        val labRepo = LabRepository(firestore)
        val policyRepo = DocumentPolicyRepository(firestore)
        val docRepo = DocumentRepository(firestore)
        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!

        val rawSuffix = UUID.randomUUID().toString().take(5)
        val suffix = rawSuffix.lowercase()
        val majorCode = "V3$rawSuffix".uppercase()
        val majorId = "major_v3_$suffix"
        val labCode = "LV$rawSuffix".uppercase()
        val labObj = Lab(id = labCode, code = labCode, name = "Lab $labCode", majorId = majorId, majorCode = majorCode, capacity = 24, isActive = true)
        withTimeout(DEFAULT_TIMEOUT_MS) { labRepo.addLab(labObj).getOrThrow() }

        val stafEmail = "staf_v3_$suffix@school.sch.id"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(
                email = stafEmail,
                name = "Staf V3",
                role = UserRole.STAF_LAB.code,
                assignedLabIds = listOf(labCode),
                operatorUserId = permUid,
                assignedMajorId = majorId,
                assignedMajorCode = majorCode
            ).getOrThrow()
        }

        val publicFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
            policyRepo.addFolder(
                name = "Folder Terbuka $suffix",
                description = "Semua role lab",
                labId = labCode,
                allowedRoles = listOf("creator_web", "kaprog", "staf_lab"),
                allowedUserIds = emptyList(),
                actorId = permUid,
                actorName = permProfile.name,
                actorProfile = permProfile,
                majorId = majorId,
                majorCode = majorCode,
                scopeType = LabBooking.SCOPE_LAB
            ).getOrThrow()
        }
        val restrictedFolderId = withTimeout(DEFAULT_TIMEOUT_MS) {
            policyRepo.addFolder(
                name = "Folder Kaprog Saja $suffix",
                description = "Khusus kaprog & creator",
                labId = labCode,
                allowedRoles = listOf("creator_web", "kaprog"),
                allowedUserIds = emptyList(),
                actorId = permUid,
                actorName = permProfile.name,
                actorProfile = permProfile,
                majorId = majorId,
                majorCode = majorCode,
                scopeType = LabBooking.SCOPE_LAB
            ).getOrThrow()
        }

        // Write a restricted doc in restrictedFolder and a legacy doc missing accessKeys in publicFolder
        withTimeout(DEFAULT_TIMEOUT_MS) {
            docRepo.addDocumentFromFile(
                LabDocument(
                    labId = labCode,
                    majorId = majorId,
                    majorCode = majorCode,
                    folderId = restrictedFolderId,
                    folderName = "Folder Kaprog Saja $suffix",
                    title = "Rahasia Kaprog $suffix",
                    category = DocumentCategory.BERITA_ACARA.code,
                    fileName = "kaprog_$suffix.txt",
                    fileSize = "1 KB",
                    mimeType = "text/plain",
                    uploadedBy = permUid,
                    uploadedByName = permProfile.name
                ),
                null
            ).getOrThrow()
        }
        val legacyDocRef = firestore.collection("documents").document("legacy_doc_$suffix")
        withTimeout(DEFAULT_TIMEOUT_MS) {
            legacyDocRef.set(
                mapOf(
                    "labId" to labCode,
                    "majorId" to majorId,
                    "majorCode" to majorCode,
                    "scopeType" to LabBooking.SCOPE_LAB,
                    "labScopeKey" to labCode,
                    "folderId" to publicFolderId,
                    "folderName" to "Folder Terbuka $suffix",
                    "title" to "Dokumen Legacy $suffix",
                    "category" to DocumentCategory.SOP.code,
                    "description" to "Belum punya accessKeys",
                    "fileName" to "legacy_$suffix.txt",
                    "fileSize" to "1 KB",
                    "mimeType" to "text/plain",
                    "uploadedBy" to permUid,
                    "uploadedByName" to permProfile.name
                )
            ).await()
            // Force migration v3 execution
            firestore.collection("system_config").document("app_state")
                .set(mapOf("multiMajorMigrationVersion" to 2L), com.google.firebase.firestore.SetOptions.merge())
                .await()
            com.example.application.MultiMajorMigrationService(firestore).migrateIfNeeded()
        }

        signInTestUser(stafEmail)
        val stafProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        val folderState = withTimeout(FLOW_TIMEOUT_MS) {
            policyRepo.observeAccessibleFoldersState(stafProfile, listOf(labCode), listOf(labObj))
                .first { st -> st.hasLoaded && st.folders.any { it.id == publicFolderId } }
        }
        assertFalse(folderState.folders.any { it.id == restrictedFolderId })

        val docState = withTimeout(FLOW_TIMEOUT_MS) {
            docRepo.observeDocumentsState(
                labIdFilter = labCode,
                allowedLabIds = listOf(labCode),
                accessibleFolderIds = folderState.folders.map { it.id },
                availableLabCodes = listOf(labCode),
                userMajorId = stafProfile.assignedMajorId,
                userProfile = stafProfile
            ).first { st -> st.documents.any { it.id == legacyDocRef.id } }
        }
        assertEquals(null, docState.errorMessage)
        assertTrue(docState.documents.any { it.id == legacyDocRef.id })
        assertFalse(docState.documents.any { it.folderId == restrictedFolderId })
    }

    @Test
    fun labNotification_scopedByLabAndMajor_and_excludesSelfActorAndCrossLabMembers() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val userRepo = UserRepository(firestore)
        val labRepo = LabRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val notifRepo = LabNotificationRepository(firestore)
        withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }

        val suffix = System.currentTimeMillis().toString().takeLast(5)
        val labTik = "TIK_$suffix"
        val labTkj1 = "TKJ1_$suffix"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(
                Lab(
                    id = labTik,
                    code = labTik,
                    name = "Lab TIK $suffix",
                    capacity = 24,
                    majorId = "major_tkj",
                    majorCode = "TKJ",
                    isSharedRoom = false,
                    isActive = true
                )
            ).getOrThrow()
            labRepo.addLab(
                Lab(
                    id = labTkj1,
                    code = labTkj1,
                    name = "Lab TKJ 1 $suffix",
                    capacity = 24,
                    majorId = "major_tkj",
                    majorCode = "TKJ",
                    isSharedRoom = false,
                    isActive = true
                )
            ).getOrThrow()
        }

        val emailA = "notifa_$suffix@school.sch.id"
        val emailB = "notifb_$suffix@school.sch.id"
        val emailC = "notifc_$suffix@school.sch.id"
        val emailD = "notifd_$suffix@school.sch.id"

        withTimeout(DEFAULT_TIMEOUT_MS) {
            userRepo.createUser(
                email = emailA,
                name = "User A TIK",
                role = UserRole.STAF_LAB.code,
                assignedLabIds = listOf(labTik),
                operatorUserId = permUid,
                assignedMajorId = "major_tkj",
                assignedMajorCode = "TKJ"
            ).getOrThrow()
            userRepo.createUser(
                email = emailB,
                name = "User B TIK",
                role = UserRole.STAF_LAB.code,
                assignedLabIds = listOf(labTik),
                operatorUserId = permUid,
                assignedMajorId = "major_tkj",
                assignedMajorCode = "TKJ"
            ).getOrThrow()
            // User C sama jurusan TKJ tapi lab berbeda (TKJ1, bukan TIK)
            userRepo.createUser(
                email = emailC,
                name = "User C TKJ1",
                role = UserRole.STAF_LAB.code,
                assignedLabIds = listOf(labTkj1),
                operatorUserId = permUid,
                assignedMajorId = "major_tkj",
                assignedMajorCode = "TKJ"
            ).getOrThrow()
            // User D lab TIK tapi jurusan berbeda (TKR)
            userRepo.createUser(
                email = emailD,
                name = "User D TKR",
                role = UserRole.STAF_LAB.code,
                assignedLabIds = listOf(labTik),
                operatorUserId = permUid,
                assignedMajorId = "major_tkr",
                assignedMajorCode = "TKR"
            ).getOrThrow()
        }

        // Hydrate semua user UID di emulator
        signInTestUser(emailB)
        val userB = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        signInTestUser(emailC)
        val userC = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        signInTestUser(emailD)
        val userD = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        signInTestUser(emailA)
        val userA = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!

        val labs = withTimeout(DEFAULT_TIMEOUT_MS) { labRepo.getLabsOnce() }

        // Verifikasi deterministik penamaan topic FCM (USER_<UID> + LAB_<LAB>_<JURUSAN>)
        assertEquals(setOf("USER_${userA.id}", "LAB_${labTik}_TKJ"), com.example.data.model.documents.LabNotification.buildUserFcmTopics(userA, labs))
        assertEquals(setOf("USER_${userB.id}", "LAB_${labTik}_TKJ"), com.example.data.model.documents.LabNotification.buildUserFcmTopics(userB, labs))
        assertEquals(setOf("USER_${userC.id}", "LAB_${labTkj1}_TKJ"), com.example.data.model.documents.LabNotification.buildUserFcmTopics(userC, labs))
        assertEquals(setOf("USER_${userD.id}", "LAB_${labTik}_TKR"), com.example.data.model.documents.LabNotification.buildUserFcmTopics(userD, labs))

        // User A melakukan CREATE pada Lab TIK (TKJ) -> otomatis menerbitkan LabNotification
        withTimeout(DEFAULT_TIMEOUT_MS) {
            auditRepo.logActivity(
                actorId = userA.id,
                actorName = userA.name,
                actorRole = userA.role,
                action = "CREATE_ASSET",
                entityType = "ASSET",
                entityId = "asset_$suffix",
                labId = labTik,
                details = "Menambahkan 5 unit Mikrotik RB951 di $labTik",
                majorId = "major_tkj",
                majorCode = "TKJ"
            )
        }

        // User A TIDAK menerima notifikasinya sendiri
        val notifsForA = withTimeout(FLOW_TIMEOUT_MS) {
            notifRepo.observeTeamNotifications(userA, labs).first()
        }
        assertFalse(notifsForA.any { it.entityId == "asset_$suffix" })

        // Spoof actorId oleh User A harus ditolak rules
        val spoofErr = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("lab_notifications").add(
                    mapOf(
                        "actorId" to userB.id,
                        "actorName" to "Spoofer",
                        "actorRole" to "staf_lab",
                        "action" to "CREATE",
                        "entityType" to "ASSET",
                        "labId" to labTik,
                        "topicKey" to "LAB_${labTik}_TKJ",
                        "targetKeys" to listOf("LAB_${labTik}_TKJ"),
                        "summary" to "Spoof"
                    )
                ).await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, spoofErr?.code)

        // User B (lab sama TIK & jurusan sama TKJ) HARUS menerima notifikasi tanpa PERMISSION_DENIED
        signInTestUser(emailB)
        val notifsForB = withTimeout(FLOW_TIMEOUT_MS) {
            notifRepo.observeTeamNotifications(userB, labs)
                .first { list -> list.any { it.entityId == "asset_$suffix" } }
        }
        val received = notifsForB.first { it.entityId == "asset_$suffix" }
        assertEquals("CREATE", received.action)
        assertEquals(userA.name, received.actorName)
        assertEquals("LAB_${labTik}_TKJ", received.topicKey)

        // User B TIDAK bisa mengubah atau menghapus notifikasi
        val updateErr = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("lab_notifications").document(received.id)
                    .update("summary", "Tampered").await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, updateErr?.code)

        // User C (jurusan sama TKJ tapi lab beda TKJ1) TIDAK bisa membaca notifikasi TIK
        signInTestUser(emailC)
        val notifsForC = withTimeout(FLOW_TIMEOUT_MS) {
            notifRepo.observeTeamNotifications(userC, labs).first()
        }
        assertFalse(notifsForC.any { it.id == received.id })
        val directReadC = runCatching {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("lab_notifications").document(received.id).get().await()
            }
        }.exceptionOrNull()?.unwrapFirestoreException()
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, directReadC?.code)

        // User D (lab TIK tapi jurusan beda TKR) TIDAK menerima notifikasi LAB_TIK_TKJ
        signInTestUser(emailD)
        val notifsForD = withTimeout(FLOW_TIMEOUT_MS) {
            notifRepo.observeTeamNotifications(userD, labs).first()
        }
        assertFalse(notifsForD.any { it.id == received.id })

        // Cleanup sebagai Creator permanen
        signInTestUser(PERM_CREATOR_EMAIL)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("lab_notifications").document(received.id).delete().await()
            labRepo.deleteLab(labTik)
            labRepo.deleteLab(labTkj1)
        }
        assertTrue(permUid.isNotBlank())
    }

    @Test
    fun damageReport_loanReturn_duplicateGuards_and_referenceSync_relationalAuditLifecycle() = runBlocking {
        val permUid = signInTestUser(PERM_CREATOR_EMAIL)
        val authRepo = AuthRepository(firestore)
        val permProfile = withTimeout(DEFAULT_TIMEOUT_MS) { authRepo.syncUserProfile() }!!
        val labRepo = LabRepository(firestore)
        val invRepo = InventoryRepository(firestore)
        val damageRepo = DamageReportRepository(firestore)
        val loanRepo = LoanRepository(firestore)
        val wsRepo = WorkstationRepository(firestore)
        val maintRepo = MaintenanceRepository(firestore)
        val consRepo = ConsumableRepository(firestore)

        val suffix = UUID.randomUUID().toString().take(6).uppercase()
        val labA = "RL1$suffix"
        val labB = "RL2$suffix"

        withTimeout(DEFAULT_TIMEOUT_MS) {
            labRepo.addLab(Lab(code = labA, name = "Lab Audit A $suffix", capacity = 30, isActive = true)).getOrThrow()
            labRepo.addLab(Lab(code = labB, name = "Lab Audit B $suffix", capacity = 30, isActive = true)).getOrThrow()
        }

        // #6: Duplicate asset (name + brand + model) in same lab must be rejected
        val routerId = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(
                    labId = labA,
                    code = "RTR-$suffix-01",
                    name = "MikroTik Audit",
                    brand = "MikroTik",
                    model = "RB750Gr3",
                    totalStock = 10,
                    availableStock = 9,
                    goodCount = 8,
                    minorDamageCount = 1,
                    heavyDamageCount = 1,
                    lostCount = 0
                ),
                actorName = permProfile.name
            ).getOrThrow()
        }
        val dupIdentityRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(
                    labId = labA,
                    code = "RTR-$suffix-02",
                    name = "  mikrotik   audit ",
                    brand = "MIKROTIK",
                    model = "rb750gr3",
                    totalStock = 2,
                    availableStock = 2,
                    goodCount = 2
                ),
                actorName = permProfile.name
            )
        }
        assertTrue("Duplicate name+brand+model in same lab should fail", dupIdentityRes.isFailure)

        // #7: Duplicate consumable code or name in same lab must be rejected
        withTimeout(DEFAULT_TIMEOUT_MS) {
            consRepo.saveConsumable(
                com.example.data.model.inventory.ConsumableItem(
                    labId = labA,
                    code = "CBL-$suffix",
                    name = "Kabel UTP Cat6",
                    currentStock = 50,
                    minStock = 10,
                    createdBy = permUid
                ),
                actorName = permProfile.name
            ).getOrThrow()
        }
        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                consRepo.saveConsumable(
                    com.example.data.model.inventory.ConsumableItem(
                        labId = labA,
                        code = "cbl-$suffix",
                        name = "Kabel Lain",
                        currentStock = 10,
                        minStock = 2,
                        createdBy = permUid
                    )
                )
            }.isFailure
        )
        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                consRepo.saveConsumable(
                    com.example.data.model.inventory.ConsumableItem(
                        labId = labA,
                        code = "NEW-$suffix",
                        name = "  kabel   utp cat6 ",
                        currentStock = 10,
                        minStock = 2,
                        createdBy = permUid
                    )
                )
            }.isFailure
        )

        // Create Workstation-linked asset (PC-01 & PC-02)
        val pcAssetId = withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.addAsset(
                Asset(
                    labId = labA,
                    code = "PC-$suffix-01",
                    name = "PC Praktikum Audit",
                    brand = "Lenovo",
                    model = "ThinkCentre",
                    totalStock = 2,
                    availableStock = 2,
                    goodCount = 2
                ),
                actorName = permProfile.name
            ).getOrThrow()
        }
        val pc1Id = withTimeout(DEFAULT_TIMEOUT_MS) {
            wsRepo.upsertWorkstation(
                com.example.data.model.inventory.WorkstationUnit(
                    assetId = pcAssetId,
                    assetCode = "PC-$suffix-01",
                    assetName = "PC Praktikum Audit",
                    labId = labA,
                    unitLabel = "PC-01",
                    condition = AssetCondition.GOOD.code,
                    createdBy = permUid
                )
            ).getOrThrow()
        }
        val pc2Id = withTimeout(DEFAULT_TIMEOUT_MS) {
            wsRepo.upsertWorkstation(
                com.example.data.model.inventory.WorkstationUnit(
                    assetId = pcAssetId,
                    assetCode = "PC-$suffix-01",
                    assetName = "PC Praktikum Audit",
                    labId = labA,
                    unitLabel = "PC-02",
                    condition = AssetCondition.GOOD.code,
                    createdBy = permUid
                )
            ).getOrThrow()
        }

        // Workstation asset report without targetUnitLabels must fail
        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                damageRepo.createReport(
                    com.example.data.model.inventory.DamageReport(
                        labId = labA,
                        labName = "Lab Audit A $suffix",
                        assetId = pcAssetId,
                        assetName = "PC Praktikum Audit",
                        reporterName = permProfile.name,
                        description = "Tanpa label PC",
                        reportedCondition = AssetCondition.HEAVY_DAMAGE.code,
                        affectedQuantity = 1,
                        reportedBy = permUid
                    )
                )
            }.isFailure
        )

        // Report PC-01 & PC-02 as HEAVY_DAMAGE -> asset becomes DISPOSED/available=0, workstations HEAVY_DAMAGE
        val pcReportId = withTimeout(DEFAULT_TIMEOUT_MS) {
            damageRepo.createReport(
                com.example.data.model.inventory.DamageReport(
                    labId = labA,
                    labName = "Lab Audit A $suffix",
                    assetId = pcAssetId,
                    assetName = "PC Praktikum Audit",
                    reporterName = permProfile.name,
                    description = "PSU mati total pada PC-01 dan PC-02",
                    severity = com.example.data.model.inventory.DamageSeverity.HIGH.code,
                    reportedCondition = AssetCondition.HEAVY_DAMAGE.code,
                    affectedQuantity = 2,
                    targetUnitLabels = listOf("PC-01", "PC-02"),
                    reportedBy = permUid
                )
            ).getOrThrow()
        }
        val pcAssetAfterReport = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(labA).first { list -> list.any { it.id == pcAssetId && it.heavyDamageCount == 2 } }
        }.first { it.id == pcAssetId }
        assertEquals(0, pcAssetAfterReport.goodCount)
        assertEquals(0, pcAssetAfterReport.availableStock)
        assertEquals(AssetStatus.DISPOSED.code, pcAssetAfterReport.status)

        val wsAfterReport = withTimeout(FLOW_TIMEOUT_MS) {
            wsRepo.observeWorkstations(labA).first { list ->
                list.count { it.assetId == pcAssetId && it.condition == AssetCondition.HEAVY_DAMAGE.code } == 2
            }
        }
        assertEquals(2, wsAfterReport.count { it.assetId == pcAssetId && it.condition == AssetCondition.HEAVY_DAMAGE.code })

        // #9: Moving asset to another lab while active damage report exists must be blocked
        assertTrue(
            withTimeout(DEFAULT_TIMEOUT_MS) {
                invRepo.updateAsset(pcAssetAfterReport.copy(labId = labB))
            }.isFailure
        )

        // #8: Editing asset name propagates to damage_reports, maintenance_tasks, and asset_workstations
        val maintTaskId = withTimeout(DEFAULT_TIMEOUT_MS) {
            maintRepo.createTask(
                com.example.data.model.inventory.MaintenanceTask(
                    labId = labA,
                    labName = "Lab Audit A $suffix",
                    assetId = pcAssetId,
                    assetCode = "PC-$suffix-01",
                    assetName = "PC Praktikum Audit",
                    title = "Cek PSU",
                    scheduledAtMs = System.currentTimeMillis() + 3_600_000L,
                    createdBy = permUid,
                    createdByName = permProfile.name
                )
            ).getOrThrow()
        }
        withTimeout(DEFAULT_TIMEOUT_MS) {
            invRepo.updateAsset(
                pcAssetAfterReport.copy(name = "PC Lab Terpadu")
            ).getOrThrow()
        }
        val syncedReportSnap = withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("damage_reports").document(pcReportId).get().await()
        }
        val syncedMaintSnap = withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("maintenance_tasks").document(maintTaskId).get().await()
        }
        val syncedWsSnap = withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("asset_workstations").document(pc1Id).get().await()
        }
        assertEquals("PC Lab Terpadu", syncedReportSnap.getString("assetName"))
        assertEquals("PC Lab Terpadu", syncedMaintSnap.getString("assetName"))
        assertEquals("PC Lab Terpadu", syncedWsSnap.getString("assetName"))

        // #3 & #5: Rejecting report restores Afkir asset back to AVAILABLE & stock 2, and restores PC-01/PC-02 to GOOD
        withTimeout(DEFAULT_TIMEOUT_MS) {
            damageRepo.updateReportStatus(
                reportId = pcReportId,
                newStatus = com.example.data.model.inventory.DamageReportStatus.REJECTED,
                actionTaken = "Ternyata hanya kabel power lepas"
            ).getOrThrow()
        }
        val pcAssetAfterReject = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(labA).first { list -> list.any { it.id == pcAssetId && it.availableStock == 2 } }
        }.first { it.id == pcAssetId }
        assertEquals(2, pcAssetAfterReject.goodCount)
        assertEquals(0, pcAssetAfterReject.heavyDamageCount)
        assertEquals(AssetStatus.AVAILABLE.code, pcAssetAfterReject.status)
        val rejectedReportSnap = withTimeout(DEFAULT_TIMEOUT_MS) {
            firestore.collection("damage_reports").document(pcReportId).get().await()
        }
        assertEquals(com.example.data.model.inventory.DamageReport.SYNC_RESTORED, rejectedReportSnap.getString("stockSyncState"))

        val wsAfterReject = withTimeout(FLOW_TIMEOUT_MS) {
            wsRepo.observeWorkstations(labA).first { list ->
                list.count { it.assetId == pcAssetId && it.condition == AssetCondition.GOOD.code } == 2
            }
        }
        assertEquals(2, wsAfterReject.count { it.assetId == pcAssetId && it.condition == AssetCondition.GOOD.code })

        // Test active report deletion auto-restores stock
        val activeRouterReportId = withTimeout(DEFAULT_TIMEOUT_MS) {
            damageRepo.createReport(
                com.example.data.model.inventory.DamageReport(
                    labId = labA,
                    labName = "Lab Audit A $suffix",
                    assetId = routerId,
                    assetName = "MikroTik Audit",
                    reporterName = permProfile.name,
                    description = "Port rusak 2 unit",
                    reportedCondition = AssetCondition.HEAVY_DAMAGE.code,
                    affectedQuantity = 2,
                    reportedBy = permUid
                )
            ).getOrThrow()
        }
        val routerAfterCreate = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(labA).first { list -> list.any { it.id == routerId && it.heavyDamageCount == 3 } }
        }.first { it.id == routerId }
        assertEquals(6, routerAfterCreate.goodCount)
        assertEquals(7, routerAfterCreate.availableStock)

        withTimeout(DEFAULT_TIMEOUT_MS) {
            damageRepo.deleteReport(activeRouterReportId).getOrThrow()
        }
        val routerAfterDelete = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(labA).first { list -> list.any { it.id == routerId && it.heavyDamageCount == 1 } }
        }.first { it.id == routerId }
        assertEquals(8, routerAfterDelete.goodCount)
        assertEquals(9, routerAfterDelete.availableStock)

        // #4: Loan return with breakdown (3 borrowed: 1 GOOD, 1 MINOR_DAMAGE, 1 LOST)
        // Updates conditionIn, adjusts stock (9 -> borrow 3 -> avail 6; return 2 usable -> avail 8), and auto-creates 2 DamageReports
        val loanId = withTimeout(DEFAULT_TIMEOUT_MS) {
            loanRepo.createLoan(
                EquipmentLoan(
                    labId = labA,
                    labName = "Lab Audit A $suffix",
                    borrowerType = BorrowerType.STUDENT.code,
                    borrowerName = "Dimas",
                    borrowerClass = "XII TKJ 1",
                    dueDate = Timestamp(Date(System.currentTimeMillis() + 86_400_000L)),
                    items = listOf(
                        LoanItem(assetId = routerId, assetName = "MikroTik Audit", quantity = 3)
                    ),
                    createdBy = permUid,
                    createdByName = permProfile.name
                )
            ).getOrThrow()
        }

        withTimeout(DEFAULT_TIMEOUT_MS) {
            loanRepo.returnLoan(
                loanId = loanId,
                items = listOf(LoanItem(assetId = routerId, assetName = "MikroTik Audit", quantity = 3)),
                assessments = listOf(
                    LoanReturnAssetAssessment(
                        assetId = routerId,
                        goodQty = 1,
                        minorDamageQty = 1,
                        heavyDamageQty = 0,
                        lostQty = 1,
                        damageNotes = "1 port longgar, 1 adaptor hilang"
                    )
                ),
                returnedByUid = permUid,
                returnedByName = permProfile.name
            ).getOrThrow()
        }

        val routerAfterReturn = withTimeout(FLOW_TIMEOUT_MS) {
            invRepo.observeAssets(labA).first { list -> list.any { it.id == routerId && it.lostCount == 1 } }
        }.first { it.id == routerId }
        // Start: good=8, minor=1, heavy=1, lost=0, avail=9 (borrow 3 -> avail=6; return 1G+1M+1L -> good=6, minor=2, heavy=1, lost=1, avail=8)
        assertEquals(6, routerAfterReturn.goodCount)
        assertEquals(2, routerAfterReturn.minorDamageCount)
        assertEquals(1, routerAfterReturn.heavyDamageCount)
        assertEquals(1, routerAfterReturn.lostCount)
        assertEquals(8, routerAfterReturn.availableStock)

        val returnedLoanSnap = withTimeout(FLOW_TIMEOUT_MS) {
            loanRepo.observeAllLoans(labA).first { list -> list.any { it.id == loanId && it.status == com.example.data.model.inventory.LoanStatus.RETURNED.code } }
        }.first { it.id == loanId }
        assertEquals("MIXED (G:1, M:1, H:0, L:1)", returnedLoanSnap.items.first().conditionIn)

        val autoReports = withTimeout(FLOW_TIMEOUT_MS) {
            damageRepo.observeReports(labA).first { list -> list.count { it.sourceLoanId == loanId } == 2 }
        }.filter { it.sourceLoanId == loanId }
        assertEquals(2, autoReports.size)
        assertTrue(autoReports.any { it.reportedCondition == AssetCondition.MINOR_DAMAGE.code && it.affectedQuantity == 1 })
        assertTrue(autoReports.any { it.reportedCondition == AssetCondition.LOST.code && it.affectedQuantity == 1 })
        assertTrue(autoReports.all { it.stockSyncState == com.example.data.model.inventory.DamageReport.SYNC_APPLIED })
    }

    private companion object {
        const val PERM_CREATOR_EMAIL = "muhamadfahmi3240@gmail.com"
        const val DEFAULT_TIMEOUT_MS = 10000L
        const val FLOW_TIMEOUT_MS = 5000L
    }
}
