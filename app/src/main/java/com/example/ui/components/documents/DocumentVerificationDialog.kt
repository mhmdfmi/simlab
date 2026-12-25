package com.example.ui.components.documents

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.model.reporting.ReportVerificationRecord
import com.example.data.model.access.UserRole
import com.example.data.repository.reporting.DocumentVerificationLookupResult
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.report.shared.IndonesianNumber
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.StatusGreenBg
import com.example.ui.theme.StatusGreenText
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.StatusRedText
import com.example.ui.theme.TealDark
import com.example.util.QrCodeUtils
import kotlinx.coroutines.launch
import com.example.ui.components.inventory.CameraQrPreviewBox

@Composable
fun DocumentVerificationDialog(
    reportVerificationRepository: ReportVerificationRepository,
    initialQuery: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var queryInput by remember(initialQuery) {
        val parsed = initialQuery?.let { QrCodeUtils.parseDocQrPayload(it) }
        mutableStateOf(parsed?.verificationCode ?: parsed?.docNo ?: initialQuery.orEmpty())
    }
    var showScanner by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var isVerifying by remember { mutableStateOf(false) }
    var lookupResult by remember { mutableStateOf<DocumentVerificationLookupResult?>(null) }
    var lookupError by remember { mutableStateOf<String?>(null) }
    var isCheckingFileHash by remember { mutableStateOf(false) }
    var fileHashCheckResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var fileHashError by remember { mutableStateOf<String?>(null) }

    val fileCheckLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val verifiedRecord = (lookupResult as? DocumentVerificationLookupResult.Verified)?.record
        if (uri != null && verifiedRecord != null) {
            scope.launch {
                isCheckingFileHash = true
                fileHashError = null
                fileHashCheckResult = null
                ReportVerificationRepository.computeSha256Hex(context, uri)
                    .onSuccess { actualSha ->
                        val matches = actualSha.equals(verifiedRecord.fileSha256.trim(), ignoreCase = true)
                        fileHashCheckResult = matches to actualSha
                    }
                    .onFailure { err ->
                        fileHashError = err.message ?: SimlabStrings.pick(
                            lang,
                            "Gagal menghitung SHA-256 berkas.",
                            "Failed to compute file SHA-256."
                        )
                    }
                isCheckingFileHash = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            showScanner = false
            Toast.makeText(
                context,
                SimlabStrings.pick(
                    lang,
                    "Izin kamera ditolak. Masukkan kode verifikasi secara manual.",
                    "Camera permission denied. Please enter the verification code manually."
                ),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun runVerify(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || isVerifying) return
        if (QrCodeUtils.isAssetQr(trimmed) ||
            QrCodeUtils.isLabQr(trimmed) ||
            QrCodeUtils.isLoanQr(trimmed) ||
            QrCodeUtils.isLoanUnitQr(trimmed) ||
            QrCodeUtils.isBookingQr(trimmed)
        ) {
            lookupResult = null
            lookupError = SimlabStrings.pick(
                lang,
                "QR ini adalah label operasional (Aset/Unit, Ruang Lab, Pinjaman, atau Booking). Silakan pindai melalui Pemindai QR Cerdas Global.",
                "This QR is an operational label (Asset/Unit, Lab Room, Loan, or Booking). Please scan it using the Global Smart QR Scanner."
            )
            return
        }
        val parsed = QrCodeUtils.parseDocQrPayload(trimmed)
        queryInput = parsed.verificationCode ?: parsed.docNo ?: trimmed
        isVerifying = true
        lookupError = null
        fileHashCheckResult = null
        fileHashError = null
        scope.launch {
            reportVerificationRepository.verifyDocument(trimmed)
                .onSuccess { res ->
                    lookupResult = res
                }
                .onFailure { err ->
                    lookupResult = null
                    lookupError = err.message ?: SimlabStrings.pick(
                        lang,
                        "Gagal memverifikasi dokumen.",
                        "Failed to verify document."
                    )
                }
            isVerifying = false
        }
    }

    LaunchedEffect(initialQuery) {
        val q = initialQuery?.trim().orEmpty()
        if (q.isNotBlank()) {
            runVerify(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .testTag("document_verification_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = SimlabStrings.pick(lang, "Verifikasi Keaslian Dokumen", "Document Authenticity Check"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("btn_close_verify_dialog")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = SimlabStrings.close(lang)
                    )
                }
            }
        },
        text = {
            BackHandler(onBack = onDismiss)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Masukkan Kode Verifikasi (mis. SLV-XXXXXXXX) atau Nomor Dokumen, atau pindai QR verifikasi pada dokumen resmi.",
                        "Enter a Verification Code (e.g. SLV-XXXXXXXX) or Document Number, or scan the verification QR on an official report."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = queryInput,
                    onValueChange = {
                        queryInput = it
                        lookupError = null
                    },
                    label = {
                        Text(
                            SimlabStrings.pick(
                                lang,
                                "Kode Verifikasi / No. Dokumen",
                                "Verification Code / Document No."
                            )
                        )
                    },
                    placeholder = { Text("SLV-A7K9M2P4") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_verify_doc_code")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { runVerify(queryInput) },
                        enabled = queryInput.isNotBlank() && !isVerifying,
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_verify_doc_lookup")
                    ) {
                        if (isVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            SimlabStrings.pick(lang, "Verifikasi", "Verify"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (showScanner) {
                                showScanner = false
                                torchEnabled = false
                            } else {
                                if (!hasCameraPermission) {
                                    cameraLauncher.launch(Manifest.permission.CAMERA)
                                }
                                showScanner = true
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_toggle_verify_qr_camera")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (showScanner) {
                                SimlabStrings.pick(lang, "Tutup Kamera", "Hide Camera")
                            } else {
                                SimlabStrings.pick(lang, "Pindai QR", "Scan QR")
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    }
                }

                if (showScanner) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0F172A))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hasCameraPermission) {
                            CameraQrPreviewBox(
                                torchEnabled = torchEnabled,
                                onQrDetected = { rawValue ->
                                    if (!isVerifying) {
                                        showScanner = false
                                        torchEnabled = false
                                        runVerify(rawValue)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .size(150.dp)
                                    .border(2.dp, Color(0xFF14B8A6), RoundedCornerShape(14.dp))
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xAA0F172A),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .clickable { torchEnabled = !torchEnabled }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                        contentDescription = SimlabStrings.pick(lang, "Flash Kamera", "Camera Flash"),
                                        tint = if (torchEnabled) Color(0xFFFBBF24) else Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text("Flash", color = Color.White, fontSize = 11.sp)
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Izin kamera diperlukan untuk memindai QR dokumen.",
                                        "Camera permission is required to scan the document QR."
                                    ),
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                                Button(
                                    onClick = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                                    colors = ButtonDefaults.buttonColors(containerColor = TealDark)
                                ) {
                                    Text(SimlabStrings.pick(lang, "Aktifkan Kamera", "Enable Camera"))
                                }
                            }
                        }
                    }
                }

                if (lookupError != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(StatusAmberBg)
                            .border(1.dp, StatusAmberText.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                            .testTag("card_verify_error"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = StatusAmberText)
                            Text(
                                text = SimlabStrings.pick(lang, "Verifikasi Tertunda", "Verification Unavailable"),
                                fontWeight = FontWeight.Bold,
                                color = StatusAmberText,
                                fontSize = 13.5.sp
                            )
                        }
                        Text(
                            text = lookupError.orEmpty(),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                when (val res = lookupResult) {
                    is DocumentVerificationLookupResult.Verified -> {
                        VerifiedRecordCard(
                            record = res.record,
                            fromCache = res.fromCache,
                            isCheckingFileHash = isCheckingFileHash,
                            fileHashCheckResult = fileHashCheckResult,
                            fileHashError = fileHashError,
                            onVerifyPhysicalFile = {
                                fileCheckLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "*/*"
                                    )
                                )
                            },
                            onCopyCode = { code ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Kode Verifikasi SIMLAB", code))
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Kode verifikasi disalin", "Verification code copied"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }

                    is DocumentVerificationLookupResult.NotConfirmed -> {
                        val isRevoked = res.record.isRevoked()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isRevoked) StatusRedBg else StatusAmberBg)
                                .border(
                                    1.dp,
                                    (if (isRevoked) StatusRedText else StatusAmberText).copy(alpha = 0.45f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(14.dp)
                                .testTag("card_verify_not_confirmed"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isRevoked) Icons.Default.GppBad else Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = if (isRevoked) StatusRedText else StatusAmberText
                                )
                                Text(
                                    text = if (isRevoked) {
                                        SimlabStrings.pick(lang, "DOKUMEN TELAH DICABUT (REVOKED)", "DOCUMENT REVOKED")
                                    } else {
                                        SimlabStrings.pick(
                                            lang,
                                            "DOKUMEN BELUM SAH (PENDING)",
                                            "DOCUMENT NOT CONFIRMED (PENDING)"
                                        )
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = if (isRevoked) StatusRedText else StatusAmberText,
                                    fontSize = 13.5.sp
                                )
                            }
                            Text(
                                text = if (isRevoked) {
                                    SimlabStrings.pick(
                                        lang,
                                        "Dokumen \"${res.record.docNo.ifBlank { res.normalizedQuery }}\" telah dicabut dan tidak lagi berlaku sebagai dokumen resmi.",
                                        "Document \"${res.record.docNo.ifBlank { res.normalizedQuery }}\" has been revoked and is no longer valid."
                                    )
                                } else {
                                    SimlabStrings.pick(
                                        lang,
                                        "Kode \"${res.record.verificationCode.ifBlank { res.normalizedQuery }}\" terdaftar sebagai draf sementara (PENDING) dan belum dikonfirmasi tersimpan di perangkat maupun terkirim/dibuka di aplikasi lain.",
                                        "Code \"${res.record.verificationCode.ifBlank { res.normalizedQuery }}\" is still PENDING and has not been confirmed saved or delivered."
                                    )
                                },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (res.fromCache) {
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Dimuat dari cache lokal (offline)",
                                        "Loaded from local cache (offline)"
                                    ),
                                    fontSize = 11.sp,
                                    color = StatusAmberText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    is DocumentVerificationLookupResult.NotFound -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(StatusRedBg)
                                .border(1.dp, StatusRedText.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(14.dp)
                                .testTag("card_verify_not_found"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.GppBad, contentDescription = null, tint = StatusRedText)
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "DOKUMEN TIDAK TERDAFTAR / TIDAK VALID",
                                        "DOCUMENT NOT REGISTERED / INVALID"
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = StatusRedText,
                                    fontSize = 13.5.sp
                                )
                            }
                            Text(
                                text = SimlabStrings.pick(
                                    lang,
                                    "Kode atau nomor dokumen \"${res.normalizedQuery}\" tidak ditemukan pada catatan verifikasi SIMLAB. Pastikan kode sesuai atau dokumen dicetak saat koneksi online.",
                                    "Code or document number \"${res.normalizedQuery}\" was not found in SIMLAB's verification ledger."
                                ),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    null -> Unit
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(SimlabStrings.close(lang))
            }
        }
    )
}

@Composable
private fun VerifiedRecordCard(
    record: ReportVerificationRecord,
    fromCache: Boolean,
    isCheckingFileHash: Boolean,
    fileHashCheckResult: Pair<Boolean, String>?,
    fileHashError: String?,
    onVerifyPhysicalFile: () -> Unit,
    onCopyCode: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val parsedType = com.example.report.shared.ReportType.fromCode(record.reportType)
    val typeLabel = when {
        parsedType != null -> if (lang == com.example.data.repository.shared.AppLanguage.ENGLISH) {
            parsedType.titleEn()
        } else {
            parsedType.titleId()
        }
        else -> record.reportType.ifBlank { "-" }
    }
    val roleLabel = UserRole.fromCode(record.issuedByRole).displayName
    val labMajor = listOf(
        record.labName.ifBlank { record.labId },
        record.majorCode
    ).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "-" }

    val deliveryProofText = remember(record, lang) {
        buildList {
            if (record.savedToDevice) add(SimlabStrings.pick(lang, "Disimpan di perangkat", "Saved to device"))
            if (record.sharedConfirmed) add(SimlabStrings.pick(lang, "Terkonfirmasi dikirim", "Confirmed shared"))
            if (record.openedExternally) add(SimlabStrings.pick(lang, "Dibuka di aplikasi lain", "Opened externally"))
        }.joinToString(" • ").ifBlank {
            SimlabStrings.pick(lang, "Dokumen terbitan sebelumnya (terverifikasi)", "Legacy issued document (verified)")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StatusGreenBg)
            .border(1.dp, StatusGreenText.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("card_verify_valid"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StatusGreenText)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = SimlabStrings.pick(lang, "DOKUMEN TERDAFTAR & VALID", "VERIFIED OFFICIAL DOCUMENT"),
                    fontWeight = FontWeight.Bold,
                    color = StatusGreenText,
                    fontSize = 13.5.sp
                )
                if (fromCache) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Dimuat dari cache lokal (offline)",
                            "Loaded from local cache (offline)"
                        ),
                        fontSize = 11.sp,
                        color = StatusAmberText,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        HorizontalDivider(color = StatusGreenText.copy(alpha = 0.25f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = SimlabStrings.pick(lang, "Kode Verifikasi", "Verification Code"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = record.verificationCode.ifBlank { record.id },
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = { onCopyCode(record.verificationCode.ifBlank { record.id }) },
                modifier = Modifier.testTag("btn_copy_verified_code")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = SimlabStrings.pick(lang, "Salin Kode Verifikasi", "Copy Verification Code"),
                    tint = StatusGreenText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        VerifiedMetaRow(SimlabStrings.pick(lang, "Nomor Dokumen", "Document No."), record.docNo.ifBlank { "-" })
        VerifiedMetaRow(SimlabStrings.pick(lang, "Jenis & Format", "Type & Format"), "$typeLabel (${record.format})")
        VerifiedMetaRow(SimlabStrings.pick(lang, "Lab & Jurusan", "Lab & Major"), labMajor)
        VerifiedMetaRow(SimlabStrings.pick(lang, "Perihal / Judul", "Subject / Title"), record.title.ifBlank { "-" })
        VerifiedMetaRow(
            SimlabStrings.pick(lang, "Diterbitkan Oleh", "Issued By"),
            "${record.issuedByName.ifBlank { "-" }} ($roleLabel)"
        )
        VerifiedMetaRow(
            SimlabStrings.pick(lang, "Waktu Terbit", "Issued At"),
            IndonesianNumber.formatDateTimeWib(record.issuedAtMs)
        )
        VerifiedMetaRow(
            SimlabStrings.pick(lang, "Bukti Distribusi", "Delivery Proof"),
            buildString {
                append(deliveryProofText)
                if (record.deliveryTarget.isNotBlank()) append("\n${record.deliveryTarget}")
                if (record.deliveryConfirmedAtMs > 0L) {
                    append("\n${IndonesianNumber.formatDateTimeWib(record.deliveryConfirmedAtMs)}")
                }
            }
        )
        if (record.signerSummary.isNotBlank()) {
            VerifiedMetaRow(SimlabStrings.pick(lang, "Penanda Tangan", "Signatories"), record.signerSummary)
        }
        if (record.fileSha256.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "SHA-256",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = record.fileSha256,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    enabled = !isCheckingFileHash,
                    onClick = onVerifyPhysicalFile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_verify_physical_sha256")
                ) {
                    if (isCheckingFileHash) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Periksa Berkas Fisik (SHA-256)",
                            "Verify Physical File (SHA-256)"
                        ),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
                if (fileHashError != null) {
                    Text(
                        text = fileHashError,
                        fontSize = 11.5.sp,
                        color = StatusRedText
                    )
                }
                if (fileHashCheckResult != null) {
                    val (matches, actualSha) = fileHashCheckResult
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (matches) Color.White.copy(alpha = 0.7f) else StatusRedBg)
                            .border(
                                1.dp,
                                (if (matches) StatusGreenText else StatusRedText).copy(alpha = 0.55f),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(10.dp)
                            .testTag(if (matches) "card_sha256_match" else "card_sha256_mismatch"),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (matches) Icons.Default.VerifiedUser else Icons.Default.GppBad,
                                contentDescription = null,
                                tint = if (matches) StatusGreenText else StatusRedText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (matches) {
                                    SimlabStrings.pick(lang, "ASLI & UTUH (SHA-256 COCOK)", "AUTHENTIC & INTACT (SHA-256 MATCH)")
                                } else {
                                    SimlabStrings.pick(
                                        lang,
                                        "PERINGATAN: BERKAS TELAH DIUBAH / TIDAK COCOK",
                                        "WARNING: FILE MODIFIED / MISMATCH"
                                    )
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (matches) StatusGreenText else StatusRedText
                            )
                        }
                        Text(
                            text = actualSha,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerifiedMetaRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
