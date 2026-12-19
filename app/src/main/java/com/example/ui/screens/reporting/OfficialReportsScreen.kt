package com.example.ui.screens.reporting

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.inventory.DamageReportRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.inventory.LabShiftLogRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.inventory.MaintenanceRepository
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.data.repository.inventory.StockOpnameRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.inventory.WorkstationRepository
import com.example.domain.shared.AccessPolicy
import com.example.report.shared.IndonesianNumber
import com.example.report.shared.ReportType
import com.example.ui.components.documents.DocumentVerificationDialog
import com.example.ui.components.reporting.PrintReportDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusGreenText
import com.example.ui.theme.labelFor

private data class OfficialReportCardMeta(
    val type: ReportType,
    val subtitleId: String,
    val subtitleEn: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun OfficialReportsScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    selectedLabId: String,
    sharedProcurementRequests: List<ProcurementRequest>,
    generalInfo: SystemGeneralInfo,
    reportSignatory: SystemReportSignatory,
    schoolLogoBase64: String,
    inventoryRepository: InventoryRepository,
    consumableRepository: ConsumableRepository,
    workstationRepository: WorkstationRepository,
    reportSignatureRepository: ReportSignatureRepository,
    appPreferencesRepository: AppPreferencesRepository,
    auditRepository: AuditRepository,
    reportVerificationRepository: ReportVerificationRepository? = null,
    bookingRepository: BookingRepository? = null,
    maintenanceRepository: MaintenanceRepository? = null,
    loanRepository: LoanRepository? = null,
    damageReportRepository: DamageReportRepository? = null,
    stockOpnameRepository: StockOpnameRepository? = null,
    labShiftLogRepository: LabShiftLogRepository? = null,
    systemConfigRepository: SystemConfigRepository? = null,
    kbmExclusionRepository: KbmExclusionRepository? = null
) {
    val lang = LocalAppLanguage.current

    val operableLabs = remember(labs, userProfile) {
        labs.filter { AccessPolicy.canOperateLab(userProfile, it) }
            .sortedBy { it.code }
    }
    val initialSelectedLab = remember(selectedLabId, operableLabs) {
        if (selectedLabId.equals("ALL", ignoreCase = true) || selectedLabId.isBlank()) null
        else operableLabs.firstOrNull { it.code.equals(selectedLabId, ignoreCase = true) }
    }
    val sortedRequests = remember(sharedProcurementRequests) {
        sharedProcurementRequests.sortedByDescending {
            it.updatedAt?.toDate()?.time ?: it.submittedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
        }
    }

    var activeDialogType by remember { mutableStateOf<ReportType?>(null) }
    var activeDialogLocked by remember { mutableStateOf(true) }
    var dialogInitialRequest by remember { mutableStateOf<ProcurementRequest?>(null) }
    var showVerifyDocumentDialog by remember { mutableStateOf(false) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    val officialReportCards = remember(
        primaryColor,
        secondaryColor,
        maintenanceRepository,
        bookingRepository,
        loanRepository,
        damageReportRepository,
        stockOpnameRepository,
        labShiftLogRepository
    ) {
        listOfNotNull(
            OfficialReportCardMeta(
                type = ReportType.INVENTORY,
                subtitleId = "A4 Lanskap • Daftar aset, rekap kondisi, BHP & lampiran workstation",
                subtitleEn = "A4 Landscape • Asset ledger, condition recap, consumables & workstations",
                icon = Icons.Default.Inventory2,
                accent = primaryColor
            ),
            if (maintenanceRepository != null) OfficialReportCardMeta(
                type = ReportType.MAINTENANCE,
                subtitleId = "A4 Lanskap • Rekap bulanan jadwal perawatan, status & catatan teknisi",
                subtitleEn = "A4 Landscape • Monthly maintenance summary, status & technician notes",
                icon = Icons.Default.Build,
                accent = Color(0xFF0284C7)
            ) else null,
            if (bookingRepository != null) OfficialReportCardMeta(
                type = ReportType.LAB_BOOKING,
                subtitleId = "A4 Lanskap • Riwayat 1 semester (maks. 6 bln), KBM tetap & Tanpa KBM",
                subtitleEn = "A4 Landscape • Semester history (max 6 mo), fixed KBM & Tanpa KBM",
                icon = Icons.Default.CalendarMonth,
                accent = Color(0xFF0D9488)
            ) else null,
            if (loanRepository != null) OfficialReportCardMeta(
                type = ReportType.EQUIPMENT_LOAN,
                subtitleId = "A4 Lanskap • Peminjaman aktif (termasuk sebagian & terlambat) dan pengembalian",
                subtitleEn = "A4 Landscape • Active loans (incl. partial & overdue) and returns",
                icon = Icons.Default.Handyman,
                accent = Color(0xFFD97706)
            ) else null,
            if (damageReportRepository != null) OfficialReportCardMeta(
                type = ReportType.DAMAGE_REPORT,
                subtitleId = "A4 Lanskap • Seluruh laporan kerusakan termasuk pending, perbaikan, selesai & ditolak",
                subtitleEn = "A4 Landscape • Full damage log including pending, in repair, resolved & rejected",
                icon = Icons.Default.ReportProblem,
                accent = Color(0xFFDC2626)
            ) else null,
            OfficialReportCardMeta(
                type = ReportType.CONSUMABLE,
                subtitleId = "A4 Lanskap • Stok Bahan Habis Pakai (BHP) per kategori & riwayat mutasi",
                subtitleEn = "A4 Landscape • Consumable supplies stock by category & mutation history",
                icon = Icons.Default.Science,
                accent = Color(0xFF7C3AED)
            ),
            if (stockOpnameRepository != null) OfficialReportCardMeta(
                type = ReportType.STOCK_OPNAME,
                subtitleId = "A4 Lanskap • Rekap sesi Stock Opname & detail selisih pemeriksaan fisik",
                subtitleEn = "A4 Landscape • Stock opname sessions summary & physical audit discrepancies",
                icon = Icons.Default.Checklist,
                accent = Color(0xFF059669)
            ) else null,
            if (labShiftLogRepository != null) OfficialReportCardMeta(
                type = ReportType.SHIFT_LOGBOOK,
                subtitleId = "A4 Lanskap • Logbook serah terima shift, checklist kelayakan & catatan ruang lab",
                subtitleEn = "A4 Landscape • Lab shift handover logs, safety checks & operator notes",
                icon = Icons.AutoMirrored.Filled.EventNote,
                accent = secondaryColor
            ) else null
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("official_reports_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                SimlabPageHeader(
                    title = SimlabStrings.pick(lang, "Cetak Laporan Resmi", "Print Official Reports"),
                    subtitle = SimlabStrings.pick(
                        lang,
                        "Buat dokumen PDF & Word (.docx) siap cetak dengan kontrol tanda tangan per laporan",
                        "Generate print-ready PDF & Word (.docx) documents with per-report signer controls"
                    ),
                    leadingIcon = Icons.Default.Print
                )
            }

            if (reportVerificationRepository != null) {
                item(key = "card_verify_document") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_verify_official_document"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    StatusGreenText.copy(alpha = 0.35f),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = StatusGreenText.copy(alpha = 0.14f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = StatusGreenText,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .size(24.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = SimlabStrings.pick(
                                            lang,
                                            "Verifikasi Keaslian Dokumen",
                                            "Document Authenticity Verification"
                                        ),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = SimlabStrings.pick(
                                            lang,
                                            "Pindai QR atau masukkan Kode Verifikasi / Nomor Dokumen untuk memeriksa keaslian laporan resmi.",
                                            "Scan a QR code or enter a Verification Code / Document No. to verify official reports."
                                        ),
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { showVerifyDocumentDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_open_verify_document_dialog")
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Pindai QR / Cek Kode Dokumen",
                                        "Scan QR / Check Document Code"
                                    ),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Combined Multi-Report Hero Card
            item(key = "card_combined_report") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_official_combined_report"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                primaryColor.copy(alpha = 0.4f),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = primaryColor.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                                    contentDescription = null,
                                    tint = primaryColor,
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Cetak Gabungan / Semua Laporan (1 File)",
                                        "Print Combined / All Reports (1 File)"
                                    ),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Pilih beberapa jenis laporan atau cetak semua laporan sekaligus dalam 1 dokumen PDF/Word dengan daftar isi & 1 kode verifikasi.",
                                        "Select multiple reports or combine all reports into 1 PDF/Word document with table of contents & single verification code."
                                    ),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            enabled = operableLabs.isNotEmpty(),
                            onClick = {
                                dialogInitialRequest = null
                                activeDialogLocked = false
                                activeDialogType = ReportType.COMBINED
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_open_combined_report_dialog")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.LibraryBooks, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = SimlabStrings.pick(
                                    lang,
                                    "Pilih & Gabungkan Laporan",
                                    "Select & Combine Reports"
                                ),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Individual Official Report Cards
            items(officialReportCards, key = { "official_card_${it.type.code}" }) { cardMeta ->
                val title = if (lang == AppLanguage.ENGLISH) cardMeta.type.titleEn() else cardMeta.type.titleId()
                val subtitle = if (lang == AppLanguage.ENGLISH) cardMeta.subtitleEn else cardMeta.subtitleId
                val btnTag = if (cardMeta.type == ReportType.INVENTORY) {
                    "btn_open_inventory_report_dialog"
                } else {
                    "btn_open_${cardMeta.type.code.lowercase()}_report_dialog"
                }
                val cardTag = if (cardMeta.type == ReportType.INVENTORY) {
                    "card_official_inventory_report"
                } else {
                    "card_official_${cardMeta.type.code.lowercase()}_report"
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(cardTag),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cardMeta.accent.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    imageVector = cardMeta.icon,
                                    contentDescription = null,
                                    tint = cardMeta.accent,
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = title, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = subtitle,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedButton(
                            enabled = operableLabs.isNotEmpty(),
                            onClick = {
                                dialogInitialRequest = null
                                activeDialogLocked = true
                                activeDialogType = cardMeta.type
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(btnTag)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = SimlabStrings.pick(
                                    lang,
                                    "Atur Filter & Cetak",
                                    "Configure & Print"
                                ),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Procurement Form Section + Selectable Requests
            item(key = "card_procurement_header") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_official_procurement_report"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = secondaryColor.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCart,
                                    contentDescription = null,
                                    tint = secondaryColor,
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Formulir Pengajuan Alat & Bahan",
                                        "Equipment & Supply Request Form"
                                    ),
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "A4 Potret • Pilih pengajuan di bawah untuk mencetak PDF, Word, atau Excel (.xlsx)",
                                        "A4 Portrait • Tap a request below to generate PDF, Word, or Excel (.xlsx)"
                                    ),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (sortedRequests.isEmpty()) {
                            HorizontalDivider()
                            SimlabEmptyState(
                                icon = Icons.Default.Description,
                                title = SimlabStrings.pick(
                                    lang,
                                    "Belum ada pengajuan terbaca",
                                    "No procurement requests found"
                                ),
                                subtitle = SimlabStrings.pick(
                                    lang,
                                    "Pengajuan yang tersedia pada scope lab Anda akan muncul di sini.",
                                    "Requests within your lab scope will appear here."
                                )
                            )
                        }
                    }
                }
            }

            items(sortedRequests, key = { "proc_print_${it.id}" }) { req ->
                val dateText = (req.submittedAt ?: req.createdAt)?.toDate()?.time?.let {
                    IndonesianNumber.formatTanggalPendek(it, generalInfo.timeZoneId)
                } ?: "-"
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            dialogInitialRequest = req
                            activeDialogLocked = true
                            activeDialogType = ReportType.PROCUREMENT
                        }
                        .testTag("item_print_procurement_${req.id}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "${req.requestNo.ifBlank { req.id }} • ${req.statusEnum.labelFor(lang)}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor
                            )
                            Text(
                                text = req.title.ifBlank { "-" },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${req.labName.ifBlank { req.labId }} • $dateText • Rp ${IndonesianNumber.formatRupiah(req.totalEstimatedCost)}",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Default.Print,
                            contentDescription = SimlabStrings.pick(lang, "Cetak Formulir", "Print Form"),
                            tint = primaryColor
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    val openType = activeDialogType
    if (openType != null) {
        PrintReportDialog(
            initialType = openType,
            initialLab = initialSelectedLab,
            initialRequest = dialogInitialRequest,
            lockTargetType = activeDialogLocked,
            userProfile = userProfile,
            labs = labs,
            majors = majors,
            generalInfo = generalInfo,
            reportSignatory = reportSignatory,
            schoolLogoBase64 = schoolLogoBase64,
            requests = sortedRequests,
            inventoryRepository = inventoryRepository,
            consumableRepository = consumableRepository,
            workstationRepository = workstationRepository,
            reportSignatureRepository = reportSignatureRepository,
            appPreferencesRepository = appPreferencesRepository,
            auditRepository = auditRepository,
            reportVerificationRepository = reportVerificationRepository,
            bookingRepository = bookingRepository,
            maintenanceRepository = maintenanceRepository,
            loanRepository = loanRepository,
            damageReportRepository = damageReportRepository,
            stockOpnameRepository = stockOpnameRepository,
            labShiftLogRepository = labShiftLogRepository,
            systemConfigRepository = systemConfigRepository,
            kbmExclusionRepository = kbmExclusionRepository,
            onDismiss = {
                activeDialogType = null
                dialogInitialRequest = null
            }
        )
    }

    if (showVerifyDocumentDialog && reportVerificationRepository != null) {
        DocumentVerificationDialog(
            reportVerificationRepository = reportVerificationRepository,
            onDismiss = { showVerifyDocumentDialog = false }
        )
    }
}
