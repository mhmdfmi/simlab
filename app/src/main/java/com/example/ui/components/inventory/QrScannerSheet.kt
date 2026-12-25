package com.example.ui.components.inventory

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.domain.inventory.AssetStockPolicy
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import com.example.util.ParsedAssetQr
import com.example.util.QrCodeUtils
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.example.ui.components.shared.DetailRow

@Composable
fun QrScannerDialog(
    assets: List<Asset>,
    labs: List<Lab> = emptyList(),
    loans: List<EquipmentLoan> = emptyList(),
    bookings: List<LabBooking> = emptyList(),
    loanCodePrefix: String = "PNJ",
    bookingCodePrefix: String = "BKG",
    title: String? = null,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    onDocumentQrDetected: ((String) -> Unit)? = null,
    onLabFound: ((lab: Lab, scannedViaQr: Boolean) -> Unit)? = null,
    onLoanFound: ((loan: EquipmentLoan, rawPayload: String, scannedViaQr: Boolean) -> Unit)? = null,
    onBookingFound: ((booking: LabBooking, rawPayload: String, scannedViaQr: Boolean) -> Unit)? = null,
    onAssetUnitFound: ((asset: Asset, parsed: ParsedAssetQr, scannedViaQr: Boolean) -> Unit)? = null,
    onAssetFound: (asset: Asset, scannedViaQr: Boolean) -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val performHaptic = rememberAppHaptic()
    val isSmartMode = onLabFound != null || onLoanFound != null || onBookingFound != null
    val resolvedTitle = title ?: if (isSmartMode) {
        SimlabStrings.pick(lang, "Pindai QR Cerdas SIMLAB", "Smart SIMLAB QR Scanner")
    } else {
        SimlabStrings.pick(lang, "Pindai QR Aset Lab", "Scan Lab Asset QR")
    }
    val resolvedSubtitle = subtitle ?: if (isSmartMode) {
        SimlabStrings.pick(
            lang,
            "Pindai QR Aset/Unit, Ruang Lab, Tiket/Unit Pinjaman, Booking Lab, atau Verifikasi Dokumen.",
            "Scan Asset/Unit QR, Lab Room, Loan Ticket/Unit, Lab Booking, or Document Verification QR."
        )
    } else {
        SimlabStrings.pick(
            lang,
            "Arahkan kamera ke stiker QR aset atau masukkan kode aset secara manual.",
            "Point the camera at an asset QR sticker or enter the asset code manually."
        )
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var manualCodeQuery by remember { mutableStateOf("") }
    var scanErrorMessage by remember { mutableStateOf<String?>(null) }
    var lastRejectedRaw by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            permissionRequested = true
            cameraLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val quickSuggestions = remember(manualCodeQuery, assets) {
        val q = manualCodeQuery.trim()
        if (q.isBlank()) {
            assets.take(6)
        } else {
            assets.filter {
                it.code.contains(q, ignoreCase = true) ||
                    it.name.contains(q, ignoreCase = true) ||
                    it.labId.contains(q, ignoreCase = true)
            }.take(6)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = resolvedTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = resolvedSubtitle,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_qr_scanner")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = localizedText("Tutup Pemindai QR", "Close QR Scanner")
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasCameraPermission) {
                        CameraQrPreviewBox(
                            torchEnabled = torchEnabled,
                            onQrDetected = { rawValue ->
                                if (rawValue != lastRejectedRaw) {
                                    when {
                                        onDocumentQrDetected != null && QrCodeUtils.isDocVerificationQr(rawValue) -> {
                                            performHaptic(HapticFeedbackType.LongPress)
                                            onDocumentQrDetected(rawValue)
                                        }
                                        onLoanFound != null && (QrCodeUtils.isLoanQr(rawValue) || QrCodeUtils.isLoanUnitQr(rawValue)) -> {
                                            val matchedLoan = QrCodeUtils.findMatchingLoan(rawValue, loans, loanCodePrefix)
                                            if (matchedLoan != null) {
                                                performHaptic(HapticFeedbackType.LongPress)
                                                onLoanFound(matchedLoan, rawValue, true)
                                            } else {
                                                lastRejectedRaw = rawValue
                                                scanErrorMessage = SimlabStrings.pick(
                                                    lang,
                                                    "QR Peminjaman Alat tidak ditemukan di cakupan Anda.",
                                                    "Equipment Loan QR was not found in your scope."
                                                )
                                            }
                                        }
                                        onBookingFound != null && QrCodeUtils.isBookingQr(rawValue) -> {
                                            val matchedBooking = QrCodeUtils.findMatchingBooking(rawValue, bookings, bookingCodePrefix)
                                            if (matchedBooking != null) {
                                                performHaptic(HapticFeedbackType.LongPress)
                                                onBookingFound(matchedBooking, rawValue, true)
                                            } else {
                                                lastRejectedRaw = rawValue
                                                scanErrorMessage = SimlabStrings.pick(
                                                    lang,
                                                    "QR Booking Lab tidak ditemukan di cakupan Anda.",
                                                    "Lab Booking QR was not found in your scope."
                                                )
                                            }
                                        }
                                        onLabFound != null && QrCodeUtils.isLabQr(rawValue) -> {
                                            val matchedLab = QrCodeUtils.findMatchingLab(rawValue, labs, emptyList())
                                            if (matchedLab != null) {
                                                performHaptic(HapticFeedbackType.LongPress)
                                                onLabFound(matchedLab, true)
                                            } else {
                                                lastRejectedRaw = rawValue
                                                val parsedLab = QrCodeUtils.parseLabQrPayload(rawValue)
                                                val display = parsedLab.labCode ?: parsedLab.raw
                                                scanErrorMessage = SimlabStrings.pick(
                                                    lang,
                                                    "QR Ruang Lab \"$display\" tidak ditemukan di cakupan Anda.",
                                                    "Lab Room QR \"$display\" was not found in your scope."
                                                )
                                            }
                                        }
                                        else -> {
                                            val matchedAsset = QrCodeUtils.findMatchingAsset(rawValue, assets)
                                            if (matchedAsset != null) {
                                                performHaptic(HapticFeedbackType.LongPress)
                                                val parsedAsset = QrCodeUtils.parseQrPayload(rawValue)
                                                if (onAssetUnitFound != null) {
                                                    onAssetUnitFound(matchedAsset, parsedAsset, true)
                                                } else {
                                                    onAssetFound(matchedAsset, true)
                                                }
                                            } else if (onLabFound != null && !QrCodeUtils.isAssetQr(rawValue)) {
                                                val matchedLab = QrCodeUtils.findMatchingLab(rawValue, labs, emptyList())
                                                if (matchedLab != null) {
                                                    performHaptic(HapticFeedbackType.LongPress)
                                                    onLabFound(matchedLab, true)
                                                } else {
                                                    lastRejectedRaw = rawValue
                                                    val parsed = QrCodeUtils.parseQrPayload(rawValue)
                                                    val display = parsed.assetCode ?: parsed.raw
                                                    scanErrorMessage = SimlabStrings.pick(
                                                        lang,
                                                        "QR \"$display\" tidak ditemukan di cakupan aset atau lab Anda.",
                                                        "QR \"$display\" was not found in your asset or lab scope."
                                                    )
                                                }
                                            } else {
                                                lastRejectedRaw = rawValue
                                                scanErrorMessage = when {
                                                    QrCodeUtils.isLoanQr(rawValue) || QrCodeUtils.isLoanUnitQr(rawValue) -> SimlabStrings.pick(
                                                        lang,
                                                        "Ini QR Tiket/Unit Pinjaman Alat. Gunakan Pemindai QR Global atau menu Peminjaman Alat.",
                                                        "This is an Equipment Loan Ticket/Unit QR. Use the Global QR Scanner or Equipment Loans menu."
                                                    )
                                                    QrCodeUtils.isBookingQr(rawValue) -> SimlabStrings.pick(
                                                        lang,
                                                        "Ini QR Tiket Booking Lab. Gunakan Pemindai QR Global atau menu Peminjaman Lab.",
                                                        "This is a Lab Booking Ticket QR. Use the Global QR Scanner or Lab Bookings menu."
                                                    )
                                                    else -> {
                                                        val parsed = QrCodeUtils.parseQrPayload(rawValue)
                                                        val display = parsed.uniqueUnitId ?: parsed.assetCode ?: parsed.raw
                                                        SimlabStrings.pick(
                                                            lang,
                                                            "QR \"$display\" tidak ditemukan di cakupan aset lab Anda.",
                                                            "QR \"$display\" was not found in your lab asset scope."
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .border(2.5.dp, Color(0xFF14B8A6), RoundedCornerShape(20.dp))
                        )

                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xAA0F172A),
                                modifier = Modifier
                                    .clickable { torchEnabled = !torchEnabled }
                                    .testTag("btn_qr_torch")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                        contentDescription = localizedText("Lampu Flash Kamera", "Camera Flash"),
                                        tint = if (torchEnabled) Color(0xFFFBBF24) else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (torchEnabled) {
                                            localizedText("Flash Aktif", "Flash On")
                                        } else {
                                            "Flash"
                                        },
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (scanErrorMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xE6DC2626),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(12.dp)
                                    .fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = scanErrorMessage!!,
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            lastRejectedRaw = null
                                            scanErrorMessage = null
                                        }
                                    ) {
                                        Text(
                                            localizedText("Scan Ulang", "Scan Again"),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                tint = Color(0xFF14B8A6),
                                modifier = Modifier.size(56.dp)
                            )
                            Text(
                                text = localizedText(
                                    "Izin Kamera Diperlukan untuk Pindai QR",
                                    "Camera Permission Required to Scan QR"
                                ),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = localizedText(
                                    "Anda dapat memberikan izin kamera atau langsung memasukkan kode aset di kolom pencarian manual di bawah.",
                                    "Grant camera access or enter the asset code manually in the lookup field below."
                                ),
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                                modifier = Modifier.testTag("btn_request_camera_permission")
                            ) {
                                Text(localizedText("Aktifkan Kamera", "Enable Camera"))
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isSmartMode) {
                            localizedText("Cari / Input Kode QR Manual", "Search / Enter QR Code Manually")
                        } else {
                            localizedText("Cari / Input Kode Aset Manual", "Search / Enter Asset Code Manually")
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = manualCodeQuery,
                            onValueChange = {
                                manualCodeQuery = it
                                scanErrorMessage = null
                            },
                            placeholder = {
                                Text(
                                    text = if (isSmartMode) {
                                        localizedText("AST-001-U01 / PNJ-... / BKG-... / TKJ1", "AST-001-U01 / PNJ-... / BKG-... / TKJ1")
                                    } else {
                                        localizedText("Contoh: AST-TKJ1-001 atau AST-TKJ1-001-U01", "Example: AST-TKJ1-001 or AST-TKJ1-001-U01")
                                    },
                                    fontSize = 12.sp
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_qr_manual_code")
                        )
                        Button(
                            onClick = {
                                val trimmedQuery = manualCodeQuery.trim()
                                when {
                                    onDocumentQrDetected != null && QrCodeUtils.isDocVerificationQr(trimmedQuery) -> {
                                        onDocumentQrDetected(trimmedQuery)
                                    }
                                    onLoanFound != null && (QrCodeUtils.isLoanQr(trimmedQuery) || QrCodeUtils.isLoanUnitQr(trimmedQuery)) -> {
                                        val matchedLoan = QrCodeUtils.findMatchingLoan(trimmedQuery, loans, loanCodePrefix)
                                        if (matchedLoan != null) {
                                            onLoanFound(matchedLoan, trimmedQuery, false)
                                        } else {
                                            scanErrorMessage = SimlabStrings.pick(
                                                lang,
                                                "Tiket/Unit Pinjaman \"$trimmedQuery\" tidak ditemukan.",
                                                "Loan Ticket/Unit \"$trimmedQuery\" was not found."
                                            )
                                        }
                                    }
                                    onBookingFound != null && QrCodeUtils.isBookingQr(trimmedQuery) -> {
                                        val matchedBooking = QrCodeUtils.findMatchingBooking(trimmedQuery, bookings, bookingCodePrefix)
                                        if (matchedBooking != null) {
                                            onBookingFound(matchedBooking, trimmedQuery, false)
                                        } else {
                                            scanErrorMessage = SimlabStrings.pick(
                                                lang,
                                                "Tiket Booking Lab \"$trimmedQuery\" tidak ditemukan.",
                                                "Lab Booking Ticket \"$trimmedQuery\" was not found."
                                            )
                                        }
                                    }
                                    onLabFound != null && QrCodeUtils.isLabQr(trimmedQuery) -> {
                                        val matchedLab = QrCodeUtils.findMatchingLab(trimmedQuery, labs, emptyList())
                                        if (matchedLab != null) {
                                            onLabFound(matchedLab, false)
                                        } else {
                                            scanErrorMessage = SimlabStrings.pick(
                                                lang,
                                                "Ruang Lab \"$trimmedQuery\" tidak ditemukan.",
                                                "Lab Room \"$trimmedQuery\" was not found."
                                            )
                                        }
                                    }
                                    else -> {
                                        val matchedAsset = QrCodeUtils.findMatchingAsset(trimmedQuery, assets)
                                            ?: assets.firstOrNull {
                                                it.code.contains(trimmedQuery, ignoreCase = true) ||
                                                    it.name.contains(trimmedQuery, ignoreCase = true)
                                            }
                                        val matchedLoanManual = if (matchedAsset == null && onLoanFound != null) {
                                            QrCodeUtils.findMatchingLoan(trimmedQuery, loans, loanCodePrefix)
                                        } else null
                                        val matchedBookingManual = if (matchedAsset == null && matchedLoanManual == null && onBookingFound != null) {
                                            QrCodeUtils.findMatchingBooking(trimmedQuery, bookings, bookingCodePrefix)
                                        } else null
                                        if (matchedAsset != null) {
                                            val parsedAsset = QrCodeUtils.parseQrPayload(trimmedQuery)
                                            if (onAssetUnitFound != null) {
                                                onAssetUnitFound(matchedAsset, parsedAsset, false)
                                            } else {
                                                onAssetFound(matchedAsset, false)
                                            }
                                        } else if (matchedLoanManual != null && onLoanFound != null) {
                                            onLoanFound(matchedLoanManual, trimmedQuery, false)
                                        } else if (matchedBookingManual != null && onBookingFound != null) {
                                            onBookingFound(matchedBookingManual, trimmedQuery, false)
                                        } else if (onLabFound != null) {
                                            val matchedLab = QrCodeUtils.findMatchingLab(trimmedQuery, labs, emptyList())
                                                ?: labs.firstOrNull {
                                                    it.code.contains(trimmedQuery, ignoreCase = true) ||
                                                        it.name.contains(trimmedQuery, ignoreCase = true)
                                                }
                                            if (matchedLab != null) {
                                                onLabFound(matchedLab, false)
                                            } else {
                                                scanErrorMessage = SimlabStrings.pick(
                                                    lang,
                                                    "Aset atau Ruang Lab dengan kode/nama \"$trimmedQuery\" tidak ditemukan.",
                                                    "Asset or Lab Room with code/name \"$trimmedQuery\" was not found."
                                                )
                                            }
                                        } else {
                                            scanErrorMessage = when {
                                                QrCodeUtils.isLoanQr(trimmedQuery) || QrCodeUtils.isLoanUnitQr(trimmedQuery) -> SimlabStrings.pick(
                                                    lang,
                                                    "Ini QR Tiket/Unit Pinjaman Alat. Gunakan Pemindai QR Global atau menu Peminjaman Alat.",
                                                    "This is an Equipment Loan Ticket/Unit QR. Use the Global QR Scanner or Equipment Loans menu."
                                                )
                                                QrCodeUtils.isBookingQr(trimmedQuery) -> SimlabStrings.pick(
                                                    lang,
                                                    "Ini QR Tiket Booking Lab. Gunakan Pemindai QR Global atau menu Peminjaman Lab.",
                                                    "This is a Lab Booking Ticket QR. Use the Global QR Scanner or Lab Bookings menu."
                                                )
                                                else -> SimlabStrings.pick(
                                                    lang,
                                                    "Aset dengan kode/nama \"$trimmedQuery\" tidak ditemukan.",
                                                    "Asset with code/name \"$trimmedQuery\" was not found."
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = manualCodeQuery.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_qr_manual_lookup")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(localizedText("Buka", "Open"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (scanErrorMessage != null && !hasCameraPermission) {
                        Text(
                            text = scanErrorMessage!!,
                            color = Color(0xFFEF4444),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (quickSuggestions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickSuggestions.take(3).forEach { asset ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                        .clickable { onAssetFound(asset, false) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "${asset.code} • ${asset.name}",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CameraQrPreviewBox(
    torchEnabled: Boolean,
    onQrDetected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraController = remember(context) {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        }
    }
    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    LaunchedEffect(torchEnabled) {
        runCatching { cameraController.enableTorch(torchEnabled) }
    }

    DisposableEffect(lifecycleOwner, cameraController, barcodeScanner) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        cameraController.setImageAnalysisAnalyzer(
            mainExecutor,
            MlKitAnalyzer(
                listOf(barcodeScanner),
                ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                mainExecutor
            ) { result ->
                val raw = result
                    ?.getValue(barcodeScanner)
                    ?.firstOrNull { !it.rawValue.isNullOrBlank() }
                    ?.rawValue
                if (!raw.isNullOrBlank()) {
                    onQrDetected(raw)
                }
            }
        )
        runCatching { cameraController.bindToLifecycle(lifecycleOwner) }
        onDispose {
            runCatching { cameraController.clearImageAnalysisAnalyzer() }
            runCatching { cameraController.unbind() }
            runCatching { barcodeScanner.close() }
        }
    }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = PreviewView.ScaleType.FILL_CENTER
                controller = cameraController
            }
        },
        modifier = modifier
    )
}
