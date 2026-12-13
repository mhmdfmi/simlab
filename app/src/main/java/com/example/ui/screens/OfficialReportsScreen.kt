package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Lab
import com.example.data.model.ProcurementRequest
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.data.repository.AppPreferencesRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.ConsumableRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.ReportSignatureRepository
import com.example.data.repository.ReportVerificationRepository
import com.example.data.repository.SystemGeneralInfo
import com.example.data.repository.SystemReportSignatory
import com.example.data.repository.WorkstationRepository
import com.example.domain.AccessPolicy
import com.example.report.IndonesianNumber
import com.example.report.ReportType
import com.example.ui.components.DocumentVerificationDialog
import com.example.ui.components.PrintReportDialog
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabPageHeader
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusGreenText
import com.example.ui.theme.labelFor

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
    reportVerificationRepository: ReportVerificationRepository? = null
) {
    val lang = LocalAppLanguage.current

    val operableLabs = remember(labs, userProfile) {
        labs.filter { AccessPolicy.canOperateLab(userProfile, it) }
            .sortedBy { it.code }
    }
    val initialSelectedLab = remember(selectedLabId, operableLabs) {
        operableLabs.firstOrNull { it.code.equals(selectedLabId, ignoreCase = true) }
            ?: operableLabs.firstOrNull()
    }
    val sortedRequests = remember(sharedProcurementRequests) {
        sharedProcurementRequests.sortedByDescending {
            it.updatedAt?.toDate()?.time ?: it.submittedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
        }
    }

    var activeDialogType by remember { mutableStateOf<ReportType?>(null) }
    var dialogInitialRequest by remember { mutableStateOf<ProcurementRequest?>(null) }
    var showVerifyDocumentDialog by remember { mutableStateOf(false) }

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
                        "Buat dokumen PDF & Word (.docx) siap cetak dengan kontrol tanda tangan per pejabat",
                        "Generate print-ready PDF & Word (.docx) documents with per-signer controls"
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

                            androidx.compose.material3.OutlinedButton(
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

            // Card 1: Inventory Report
            item(key = "card_inventory_report") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_official_inventory_report"),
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
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Inventory2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Laporan Inventaris Laboratorium",
                                        "Laboratory Inventory Report"
                                    ),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "A4 Lanskap • Daftar aset, rekap kondisi, BHP & lampiran workstation",
                                        "A4 Landscape • Asset ledger, condition recap, consumables & workstations"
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
                                activeDialogType = ReportType.INVENTORY
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_open_inventory_report_dialog")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = SimlabStrings.pick(
                                    lang,
                                    "Pilih Lab & Cetak Laporan",
                                    "Select Lab & Print Report"
                                ),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Card 2 Header: Procurement Form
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
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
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
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "A4 Potret • Pilih pengajuan di bawah untuk mencetak PDF atau Word",
                                        "A4 Portrait • Tap a request below to generate PDF or Word"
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
                                color = MaterialTheme.colorScheme.primary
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
                            tint = MaterialTheme.colorScheme.primary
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
            lockTargetType = true,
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
