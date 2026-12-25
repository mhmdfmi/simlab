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
import com.example.util.QrCodeUtils
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.example.ui.components.shared.DetailRow

import com.example.data.model.booking.LabBooking
import com.example.util.ParsedAssetQr

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabRoomQrScannerDialog(
    labs: List<Lab>,
    assets: List<Asset> = emptyList(),
    bookings: List<LabBooking> = emptyList(),
    bookingCodePrefix: String = "BKG",
    title: String? = null,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    onBookingFound: ((booking: LabBooking, scannedViaQr: Boolean) -> Unit)? = null,
    onAssetUnitFound: ((lab: Lab, matchedAsset: Asset, parsed: ParsedAssetQr, scannedViaQr: Boolean) -> Unit)? = null,
    onLabFound: (lab: Lab, matchedAsset: Asset?, scannedViaQr: Boolean) -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val performHaptic = rememberAppHaptic()
    val resolvedTitle = title ?: SimlabStrings.pick(lang, "Pindai QR Peminjaman Lab", "Scan Lab Booking QR")
    val resolvedSubtitle = subtitle ?: if (onBookingFound != null) {
        SimlabStrings.pick(
            lang,
            "Pindai QR Ruang Lab, QR Aset/Unit, atau Tiket QR Booking Lab secara otomatis.",
            "Automatically scan Lab Room QRs, Asset/Unit QRs, or Lab Booking Ticket QRs."
        )
    } else {
        SimlabStrings.pick(
            lang,
            "Arahkan kamera ke stiker QR Ruang Lab (atau QR Aset di dalam lab) untuk membuka form peminjaman lab otomatis.",
            "Point the camera at a Lab Room QR sticker (or an Asset QR inside the room) to launch lab booking automatically."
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

    val quickSuggestions = remember(manualCodeQuery, labs) {
        val q = manualCodeQuery.trim()
        val base = if (q.isBlank()) {
            labs
        } else {
            labs.filter {
                it.code.contains(q, ignoreCase = true) ||
                    it.name.contains(q, ignoreCase = true) ||
                    it.effectiveMajorCode().contains(q, ignoreCase = true)
            }
        }
        base.take(6)
    }

    fun tryResolveRaw(raw: String, viaQr: Boolean) {
        if (onBookingFound != null && QrCodeUtils.isBookingQr(raw)) {
            val matchedBooking = QrCodeUtils.findMatchingBooking(raw, bookings, bookingCodePrefix)
            if (matchedBooking != null) {
                if (viaQr) performHaptic(HapticFeedbackType.LongPress)
                onBookingFound(matchedBooking, viaQr)
            } else {
                if (viaQr) lastRejectedRaw = raw
                scanErrorMessage = SimlabStrings.pick(
                    lang,
                    "QR Tiket Booking Lab tidak ditemukan di cakupan Anda.",
                    "Lab Booking Ticket QR was not found in your scope."
                )
            }
            return
        }
        if (QrCodeUtils.isLoanQr(raw) || QrCodeUtils.isLoanUnitQr(raw)) {
            if (viaQr) lastRejectedRaw = raw
            scanErrorMessage = SimlabStrings.pick(
                lang,
                "Ini QR Tiket/Unit Pinjaman Alat. Gunakan Pemindai QR Global atau menu Peminjaman Alat.",
                "This is an Equipment Loan Ticket/Unit QR. Use the Global QR Scanner or Equipment Loans menu."
            )
            return
        }
        val matchedLab = QrCodeUtils.findMatchingLab(raw, labs, assets)
        if (matchedLab != null) {
            if (viaQr) performHaptic(HapticFeedbackType.LongPress)
            val matchedAsset = QrCodeUtils.findMatchingAsset(raw, assets)
                ?.takeIf { it.labId.equals(matchedLab.code, ignoreCase = true) }
            if (matchedAsset != null && onAssetUnitFound != null) {
                onAssetUnitFound(matchedLab, matchedAsset, QrCodeUtils.parseQrPayload(raw), viaQr)
            } else {
                onLabFound(matchedLab, matchedAsset, viaQr)
            }
        } else {
            if (viaQr) lastRejectedRaw = raw
            val parsedLab = QrCodeUtils.parseLabQrPayload(raw)
            val display = parsedLab.labCode ?: raw.trim()
            scanErrorMessage = SimlabStrings.pick(
                lang,
                "QR / kode \"$display\" tidak cocok dengan Ruang Lab di cakupan Anda.",
                "QR / code \"$display\" does not match any Lab Room in your scope."
            )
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
                        modifier = Modifier.testTag("btn_close_lab_qr_scanner")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = localizedText("Tutup Pemindai QR Lab", "Close Lab QR Scanner")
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
                                    tryResolveRaw(rawValue, viaQr = true)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .border(2.5.dp, Color(0xFF0284C7), RoundedCornerShape(20.dp))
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
                                    .testTag("btn_lab_qr_torch")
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
                                        text = if (torchEnabled) localizedText("Flash Aktif", "Flash On") else "Flash",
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
                                tint = Color(0xFF38BDF8),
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
                                    "Aktifkan kamera atau ketik kode Ruang Lab (misal TKJ1) / tempel isi QR di bawah untuk memulai peminjaman.",
                                    "Enable camera access or enter a Lab Room code (e.g. TKJ1) / QR payload below to start booking."
                                ),
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_request_lab_qr_camera")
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
                        text = localizedText("Cari / Input Kode QR Ruang Lab", "Lookup / Enter Lab Room QR Code"),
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
                                    if (onBookingFound != null) {
                                        localizedText("Contoh: TKJ1 / BKG-... / AST-001-U01", "Example: TKJ1 / BKG-... / AST-001-U01")
                                    } else {
                                        localizedText("Contoh: TKJ1 atau SIMLAB:LAB:TKJ1", "Example: TKJ1 or SIMLAB:LAB:TKJ1")
                                    },
                                    fontSize = 12.sp
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_lab_qr_manual_code")
                        )
                        Button(
                            onClick = {
                                val trimmedQuery = manualCodeQuery.trim()
                                if (onBookingFound != null) {
                                    val matchedBooking = QrCodeUtils.findMatchingBooking(trimmedQuery, bookings, bookingCodePrefix)
                                    if (matchedBooking != null) {
                                        onBookingFound(matchedBooking, false)
                                        return@Button
                                    }
                                }
                                if (QrCodeUtils.isLoanQr(trimmedQuery) || QrCodeUtils.isLoanUnitQr(trimmedQuery)) {
                                    scanErrorMessage = SimlabStrings.pick(
                                        lang,
                                        "Ini QR Tiket/Unit Pinjaman Alat. Gunakan Pemindai QR Global atau menu Peminjaman Alat.",
                                        "This is an Equipment Loan Ticket/Unit QR. Use the Global QR Scanner or Equipment Loans menu."
                                    )
                                    return@Button
                                }
                                val directMatch = QrCodeUtils.findMatchingLab(trimmedQuery, labs, assets)
                                    ?: labs.firstOrNull {
                                        it.code.contains(trimmedQuery, ignoreCase = true) ||
                                            it.name.contains(trimmedQuery, ignoreCase = true)
                                    }
                                if (directMatch != null) {
                                    val matchedAsset = QrCodeUtils.findMatchingAsset(trimmedQuery, assets)
                                        ?.takeIf { it.labId.equals(directMatch.code, ignoreCase = true) }
                                    if (matchedAsset != null && onAssetUnitFound != null) {
                                        onAssetUnitFound(directMatch, matchedAsset, QrCodeUtils.parseQrPayload(trimmedQuery), false)
                                    } else {
                                        onLabFound(directMatch, matchedAsset, false)
                                    }
                                } else {
                                    scanErrorMessage = SimlabStrings.pick(
                                        lang,
                                        "Ruang Lab / Tiket Booking \"$trimmedQuery\" tidak ditemukan.",
                                        "Lab Room / Booking Ticket \"$trimmedQuery\" was not found."
                                    )
                                }
                            },
                            enabled = manualCodeQuery.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_lab_qr_manual_lookup")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(localizedText("Pinjam Lab", "Book Lab"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickSuggestions.take(4).forEach { lab ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                        .clickable { onLabFound(lab, null, false) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                        .testTag("chip_lab_qr_suggestion_${lab.code}")
                                ) {
                                    Text(
                                        text = "${lab.code} • ${lab.name}",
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


