package com.example.ui.screens.governance

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.DataGovernanceRepository
import com.example.domain.inventory.AssetStockPolicy
import com.example.domain.governance.BulkImportParser
import com.example.domain.governance.BulkImportPreview
import com.example.domain.governance.BulkImportType
import com.example.domain.governance.ParsedImportAssetRow
import com.example.domain.governance.ParsedImportScheduleRow
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.SimlabUniformStatGrid
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.localizedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkImportScreen(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    existingAssets: List<Asset>,
    categories: List<AssetCategory> = emptyList(),
    dataGovernanceRepository: DataGovernanceRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    if (currentUserProfile?.isPermanentCreatorWeb != true) {
        CreatorOnlyAccessGuard()
        return
    }

    var importType by remember { mutableStateOf(BulkImportType.ASSETS) }
    var isProcessing by remember { mutableStateOf(false) }
    var assetPreview by remember { mutableStateOf<BulkImportPreview<ParsedImportAssetRow>?>(null) }
    var schedulePreview by remember { mutableStateOf<BulkImportPreview<ParsedImportScheduleRow>?>(null) }
    var selectedFileName by remember { mutableStateOf("") }

    val sampleLabCode = remember(labs) { labs.firstOrNull()?.code ?: "LAB-TKJ-1" }
    val existingCodes = remember(existingAssets) { existingAssets.map { it.code.trim().uppercase() }.toSet() }
    val existingIdentities = remember(existingAssets) {
        existingAssets.map {
            "${it.labId.trim().uppercase()}|${AssetStockPolicy.assetIdentityKey(it.name, it.brand, it.model)}"
        }.toSet()
    }

    val createCsvTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = BulkImportParser.generateCsvTemplate(importType, sampleLabCode)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Gagal menulis template CSV.")
                }
            }
            res.onSuccess {
                Toast.makeText(
                    context,
                    SimlabStrings.pick(lang, "Template CSV berhasil disimpan.", "CSV template saved."),
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
            }
        }
    }

    val createXlsxTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = BulkImportParser.generateXlsxTemplate(importType, sampleLabCode)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Gagal menulis template XLSX.")
                }
            }
            res.onSuccess {
                Toast.makeText(
                    context,
                    SimlabStrings.pick(lang, "Template Excel XLSX berhasil disimpan.", "XLSX template saved."),
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
            }
        }
    }

    val pickImportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isProcessing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = runCatching {
                        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) c.getString(0) else null
                        }
                    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

                    val isXlsx = fileName.endsWith(".xlsx", ignoreCase = true) ||
                        context.contentResolver.getType(uri)?.contains("spreadsheetml", ignoreCase = true) == true

                    val matrix = context.contentResolver.openInputStream(uri)?.use { stream ->
                        if (isXlsx) {
                            BulkImportParser.parseXlsxMatrix(stream)
                        } else {
                            BulkImportParser.parseCsvMatrix(stream.readBytes().toString(StandardCharsets.UTF_8))
                        }
                    } ?: error("Tidak dapat membuka berkas import.")

                    Triple(fileName, matrix, isXlsx)
                }
            }
            isProcessing = false
            result.onSuccess { (fileName, matrix, _) ->
                selectedFileName = fileName
                if (importType == BulkImportType.ASSETS) {
                    assetPreview = BulkImportParser.validateAssetsMatrix(
                        rawMatrix = matrix,
                        labs = labs,
                        existingAssetCodes = existingCodes,
                        existingAssetIdentitiesByLab = existingIdentities,
                        categories = categories
                    )
                    schedulePreview = null
                } else {
                    schedulePreview = BulkImportParser.validateScheduleMatrix(matrix, labs)
                    assetPreview = null
                }
            }.onFailure { err ->
                Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
            }
        }
    }

    val activePreviewTotal = assetPreview?.totalDataRows ?: schedulePreview?.totalDataRows ?: 0
    val activeValidCount = assetPreview?.validRows?.size ?: schedulePreview?.validRows?.size ?: 0
    val activeErrors = assetPreview?.errors ?: schedulePreview?.errors.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            SimlabPageHeader(
                title = SimlabStrings.bulkImport(lang),
                subtitle = localizedText(
                    "Unduh template CSV/XLSX, validasi dry-run, lalu impor aset & jadwal KBM sekaligus.",
                    "Download CSV/XLSX templates, preview dry-run validation, then batch import assets & schedules."
                ),
                leadingIcon = Icons.Default.UploadFile,
                trailingContent = {
                    SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
                }
            )
        }

        item(key = "type_selector") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(localizedText("1. Pilih Jenis Data Import", "1. Select Import Data Type"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BulkImportType.entries.forEach { t ->
                        FilterChip(
                            selected = importType == t,
                            onClick = {
                                importType = t
                                assetPreview = null
                                schedulePreview = null
                                selectedFileName = ""
                            },
                            label = { Text(t.label(lang), fontSize = 12.sp) },
                            modifier = Modifier.testTag("chip_import_type_${t.name.lowercase()}")
                        )
                    }
                }

                Text(localizedText("2. Template & Unggah Berkas", "2. Templates & Upload File"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val name = if (importType == BulkImportType.ASSETS) "Template_Import_Assets.csv" else "Template_Import_Schedules.csv"
                            createCsvTemplateLauncher.launch(name)
                        },
                        enabled = !isProcessing,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_download_csv_template")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Template CSV", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            val name = if (importType == BulkImportType.ASSETS) "Template_Import_Assets.xlsx" else "Template_Import_Schedules.xlsx"
                            createXlsxTemplateLauncher.launch(name)
                        },
                        enabled = !isProcessing,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_download_xlsx_template")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Template XLSX", fontSize = 12.sp)
                    }
                }

                Button(
                    onClick = {
                        pickImportFileLauncher.launch(
                            arrayOf(
                                "text/csv",
                                "text/comma-separated-values",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/octet-stream",
                                "*/*"
                            )
                        )
                    },
                    enabled = !isProcessing,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_pick_import_file")
                ) {
                    com.example.ui.components.shared.SimlabButtonContent(
                        isLoading = isProcessing,
                        loadingText = localizedText("Memproses...", "Processing..."),
                        indicatorColor = Color.White
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedFileName.isBlank()) localizedText("Pilih Berkas CSV / XLSX", "Select CSV / XLSX File")
                            else "${localizedText("File:", "File:")} $selectedFileName",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (assetPreview != null || schedulePreview != null) {
            item(key = "preview_stats") {
                SimlabUniformStatGrid(
                    stats = listOf(
                        SimlabMiniStatItem(
                            title = localizedText("Baris Valid", "Valid Rows"),
                            value = activeValidCount.toString(),
                            subtitle = "${localizedText("Dari", "Out of")} $activePreviewTotal",
                            icon = Icons.Default.CheckCircle,
                            accentColor = Color(0xFF10B981)
                        ),
                        SimlabMiniStatItem(
                            title = localizedText("Baris Error", "Row Errors"),
                            value = activeErrors.size.toString(),
                            subtitle = localizedText("Dilewati saat simpan", "Skipped on commit"),
                            icon = Icons.Default.ErrorOutline,
                            accentColor = Color(0xFFDC2626)
                        )
                    )
                )
            }

            if (activeValidCount > 0) {
                item(key = "commit_btn") {
                    Button(
                        onClick = {
                            isProcessing = true
                            scope.launch {
                                val actorId = currentUserProfile.id
                                val actorName = currentUserProfile.name.ifBlank { currentUserProfile.email }
                                val res = if (importType == BulkImportType.ASSETS) {
                                    dataGovernanceRepository.importAssets(assetPreview?.validRows.orEmpty(), actorId)
                                } else {
                                    dataGovernanceRepository.importSchedules(schedulePreview?.validRows.orEmpty(), actorId, actorName)
                                }
                                isProcessing = false
                                res.onSuccess { importedCount ->
                                    auditRepository.logActivity(
                                        actorId = actorId,
                                        actorName = actorName.ifBlank { "Creator Web" },
                                        actorRole = currentUserProfile.role,
                                        action = "BULK_IMPORT_${importType.name}",
                                        entityType = importType.name,
                                        entityId = "bulk_import",
                                        labId = "ALL",
                                        details = "Impor massal $importedCount baris (${importType.name}) dari $selectedFileName"
                                    )
                                    Toast.makeText(
                                        context,
                                        SimlabStrings.pick(
                                            lang,
                                            "$importedCount baris berhasil diimpor ke Firestore!",
                                            "$importedCount rows imported to Firestore!"
                                        ),
                                        Toast.LENGTH_LONG
                                    ).show()
                                    assetPreview = null
                                    schedulePreview = null
                                    selectedFileName = ""
                                }.onFailure { err ->
                                    Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = !isProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_commit_bulk_import")
                    ) {
                        Text(
                            text = localizedText("Simpan $activeValidCount Baris Valid ke Database", "Commit $activeValidCount Valid Rows"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            if (activeErrors.isNotEmpty()) {
                item(key = "error_header") {
                    Text(
                        text = localizedText("Daftar Baris Bermasalah", "Validation Errors"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFDC2626)
                    )
                }
                items(activeErrors.take(30), key = { "${it.rowNumber}_${it.columnHint}_${it.messageEn}" }) { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x12EF4444))
                            .border(1.dp, Color(0x35EF4444), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SimlabStatusBadge(text = "R${err.rowNumber} • ${err.columnHint}", variant = BadgeVariant.DANGER)
                        Text(
                            text = err.message(lang),
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            val validAssets = assetPreview?.validRows.orEmpty()
            if (validAssets.isNotEmpty()) {
                item(key = "valid_assets_hdr") {
                    Text(
                        text = localizedText("Pratinjau Baris Aset Valid (Maks. 15)", "Valid Asset Preview (Max 15)"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(validAssets.take(15), key = { "${it.rowNumber}_${it.code}" }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${row.code} • ${row.name}", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            Text("${SimlabStrings.labRoom(lang)} ${row.labId} • ${row.categoryName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SimlabStatusBadge(text = SimlabStrings.unitCount(row.totalStock, lang), variant = BadgeVariant.SUCCESS)
                    }
                }
            }

            val validSchedules = schedulePreview?.validRows.orEmpty()
            if (validSchedules.isNotEmpty()) {
                item(key = "valid_sched_hdr") {
                    Text(
                        text = localizedText("Pratinjau Jadwal KBM Valid (Maks. 15)", "Valid Schedule Preview (Max 15)"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(validSchedules.take(15), key = { "${it.rowNumber}_${it.labId}_${it.dayOfWeek}_${it.lessonHour}" }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${row.subjectName} (${row.className})", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            Text("${row.labId} • ${row.dayOfWeek} (${row.lessonHour}) • ${row.teacherName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SimlabStatusBadge(text = "OK", variant = BadgeVariant.SUCCESS)
                    }
                }
            }
        }
    }
}
