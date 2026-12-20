package com.example.data.repository.shared

import android.content.Context
import com.example.application.SystemBootstrapCoordinator
import com.google.firebase.firestore.FirebaseFirestore
import com.example.data.repository.academic.LabRepository
import com.example.data.repository.academic.SchoolAcademicRepository
import com.example.data.repository.academic.SchoolPersonnelRepository
import com.example.data.repository.access.AuthRepository
import com.example.data.repository.access.SecuritySessionRepository
import com.example.data.repository.access.UserRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.documents.DocumentPolicyRepository
import com.example.data.repository.documents.DocumentRepository
import com.example.data.repository.documents.GlobalAnnouncementRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.DataGovernanceRepository
import com.example.data.repository.governance.HolidayCacheRepository
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.inventory.CategoryRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.inventory.DamageReportRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.LabShiftLogRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.inventory.MaintenanceRepository
import com.example.data.repository.inventory.StockOpnameRepository
import com.example.data.repository.inventory.WorkstationRepository
import com.example.data.repository.notification.LabNotificationRepository
import com.example.data.repository.notification.ReminderPreferencesRepository
import com.example.data.repository.procurement.ProcurementRepository
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.data.repository.governance.SystemConfigRepository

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
    val procurementRepository = ProcurementRepository(db, auditRepository, appContext = appContext)
    val reportSignatureRepository = ReportSignatureRepository(db)
    val reportVerificationRepository = ReportVerificationRepository(db)
    val kbmExclusionRepository = KbmExclusionRepository(db)
    val holidayCacheRepository = HolidayCacheRepository(db)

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
