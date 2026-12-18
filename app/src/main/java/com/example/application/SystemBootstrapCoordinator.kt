package com.example.application

import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.inventory.CategoryRepository
import com.example.data.repository.inventory.DamageReportRepository
import com.example.data.repository.documents.DocumentPolicyRepository
import com.example.data.repository.documents.DocumentRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.academic.LabRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.academic.SchoolAcademicRepository
import com.example.data.repository.access.SecuritySessionRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Application coordinator untuk bootstrap sistem, pencatatan login, inisialisasi master data awal,
 * serta orkestrasi migrasi multi-jurusan saat pengguna masuk.
 */
class SystemBootstrapCoordinator(
    private val db: FirebaseFirestore,
    private val labRepository: LabRepository,
    private val categoryRepository: CategoryRepository,
    private val schoolAcademicRepository: SchoolAcademicRepository,
    private val documentPolicyRepository: DocumentPolicyRepository,
    private val systemConfigRepository: SystemConfigRepository,
    private val inventoryRepository: InventoryRepository,
    private val bookingRepository: BookingRepository,
    private val loanRepository: LoanRepository,
    private val damageReportRepository: DamageReportRepository,
    private val auditRepository: AuditRepository,
    private val documentRepository: DocumentRepository,
    private val appPreferencesRepository: AppPreferencesRepository? = null,
    private val securitySessionRepository: SecuritySessionRepository? = null
) {
    private val migrationService = MultiMajorMigrationService(db)

    suspend fun onAuthenticatedSession(
        profile: UserProfile,
        justSignedIn: Boolean,
        onLoginLogged: () -> Unit
    ) {
        if (!profile.isActiveApproved) return

        val sessionId = appPreferencesRepository?.getOrCreateDeviceSessionId().orEmpty()
        if (sessionId.isNotBlank()) {
            securitySessionRepository?.recordLoginAndUpsertSession(
                userId = profile.id,
                sessionId = sessionId,
                recordNewHistory = justSignedIn
            )
        }

        if (justSignedIn) {
            auditRepository.logActivity(
                actorId = profile.id,
                actorName = profile.name.ifBlank { profile.email },
                actorRole = profile.role,
                action = "LOGIN",
                entityType = "AUTH",
                entityId = profile.id,
                labId = profile.assignedLabIds.firstOrNull() ?: "ALL",
                majorId = profile.assignedMajorId,
                majorCode = profile.assignedMajorCode,
                details = "Login ke SIMLAB (${profile.email})"
            )
            onLoginLogged()
        }

        if (profile.isCreatorWeb) {
            labRepository.seedInitialLabsIfEmpty()
            categoryRepository.seedInitialCategoriesIfEmpty()
            schoolAcademicRepository.seedInitialMajorsAndClassesIfEmpty()
        }

        if (profile.isPermanentCreatorWeb) {
            val isDummyCleaned = systemConfigRepository.isDummyCleanedFromCloud()
            documentPolicyRepository.seedDefaultFoldersAndPolicyIfEmpty(profile.id, profile.name)
            documentPolicyRepository.migrateLegacyDocumentsFolderField()

            if (!isDummyCleaned) {
                inventoryRepository.seedInitialAssetsIfEmpty()
                bookingRepository.seedInitialBookingsIfEmpty()
                loanRepository.seedInitialLoansIfEmpty()
                damageReportRepository.seedInitialReportsIfEmpty()
                auditRepository.seedInitialAuditIfEmpty()
                documentRepository.seedInitialDocsIfEmpty()
            }
            migrationService.migrateIfNeeded()
        }
    }
}
