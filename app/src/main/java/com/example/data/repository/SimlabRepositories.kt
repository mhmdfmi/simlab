package com.example.data.repository

import android.content.Context
import com.example.application.SystemBootstrapCoordinator
import com.google.firebase.firestore.FirebaseFirestore

class SimlabRepositories(context: Context) {
    val appContext: Context = context.applicationContext
    val firestoreGeneration: Long = FirestoreProvider.instanceGeneration.value
    val db: FirebaseFirestore = FirestoreProvider.getFirestore(appContext)
    val authRepository = AuthRepository(db, appContext)
    val labRepository = LabRepository(db)
    val inventoryRepository = InventoryRepository(db)
    val categoryRepository = CategoryRepository(db)
    val bookingRepository = BookingRepository(db)
    val loanRepository = LoanRepository(db)
    val damageReportRepository = DamageReportRepository(db)
    val auditRepository = AuditRepository(db, appContext)
    val userRepository = UserRepository(db, appContext)
    val documentRepository = DocumentRepository(db)
    val documentPolicyRepository = DocumentPolicyRepository(db)
    val systemConfigRepository = SystemConfigRepository(db)
    val schoolAcademicRepository = SchoolAcademicRepository(db)
    val schoolPersonnelRepository = SchoolPersonnelRepository(db)
    val reminderPreferencesRepository = ReminderPreferencesRepository(appContext)
    val labNotificationRepository = LabNotificationRepository(db, appContext)
    val appPreferencesRepository = AppPreferencesRepository(appContext)
    val securitySessionRepository = SecuritySessionRepository(db, appContext)
    val stockOpnameRepository = StockOpnameRepository(db)
    val maintenanceRepository = MaintenanceRepository(db)
    val workstationRepository = WorkstationRepository(db)
    val consumableRepository = ConsumableRepository(db)
    val labShiftLogRepository = LabShiftLogRepository(db)
    val globalAnnouncementRepository = GlobalAnnouncementRepository(db)
    val dataGovernanceRepository = DataGovernanceRepository(db)
    val systemPoliciesRepository = SystemPoliciesRepository(db)
    val procurementRepository = ProcurementRepository(db, auditRepository)
    val reportSignatureRepository = ReportSignatureRepository(db)
    val reportVerificationRepository = ReportVerificationRepository(db)
    val kbmExclusionRepository = KbmExclusionRepository(db)

    val bootstrapCoordinator = SystemBootstrapCoordinator(
        db = db,
        labRepository = labRepository,
        categoryRepository = categoryRepository,
        schoolAcademicRepository = schoolAcademicRepository,
        documentPolicyRepository = documentPolicyRepository,
        systemConfigRepository = systemConfigRepository,
        inventoryRepository = inventoryRepository,
        bookingRepository = bookingRepository,
        loanRepository = loanRepository,
        damageReportRepository = damageReportRepository,
        auditRepository = auditRepository,
        documentRepository = documentRepository,
        appPreferencesRepository = appPreferencesRepository,
        securitySessionRepository = securitySessionRepository
    )
}
