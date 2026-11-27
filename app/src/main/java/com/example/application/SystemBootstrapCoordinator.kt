package com.example.application

import com.example.data.model.UserProfile
import com.example.data.repository.AppPreferencesRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.CategoryRepository
import com.example.data.repository.DamageReportRepository
import com.example.data.repository.DocumentPolicyRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LabRepository
import com.example.data.repository.LoanRepository
import com.example.data.repository.SchoolAcademicRepository
import com.example.data.repository.SecuritySessionRepository
import com.example.data.repository.SystemConfigRepository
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
