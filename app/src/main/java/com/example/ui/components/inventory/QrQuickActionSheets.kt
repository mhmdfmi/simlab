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
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.ParsedAssetQr
import com.example.util.QrCodeUtils
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.example.ui.components.shared.DetailRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssetQuickActionSheet(
    asset: Asset,
    activeLoans: List<EquipmentLoan>,
    canOperate: Boolean,
    inOpnameMode: Boolean = false,
    canScheduleMaintenance: Boolean = canOperate,
    scannedUnitInfo: ParsedAssetQr? = null,
    onDismiss: () -> Unit,
    onBorrowAsset: (Asset) -> Unit,
    onReportDamage: (Asset) -> Unit,
    onScheduleMaintenance: (Asset) -> Unit,
    onViewDetail: (Asset) -> Unit,
    onOpenTimeline: ((Asset) -> Unit)? = null,
    onVerifyInOpname: ((Asset) -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val effectiveAvail = remember(asset, activeLoans) {
        AssetStockPolicy.effectiveAvailableStock(asset, activeLoans)
    }
    val usableUnits = remember(asset) { AssetStockPolicy.usableUnits(asset) }
    val nonActiveUnits = remember(asset) { AssetStockPolicy.nonActiveOrLostUnits(asset) }
    val canBorrow = canOperate && AssetStockPolicy.isActuallyAvailable(asset, activeLoans)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = asset.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${asset.code} • ${SimlabStrings.labRoom(lang)} ${asset.labId}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (scannedUnitInfo?.unitIndex != null || !scannedUnitInfo?.uniqueUnitId.isNullOrBlank()) {
                    val unitBadge = buildString {
                        val idx = scannedUnitInfo?.unitIndex
                        val tot = scannedUnitInfo?.totalUnits
                        if (idx != null && tot != null) append("Unit $idx/$tot")
                        else if (idx != null) append("Unit $idx")
                        val label = scannedUnitInfo?.unitLabel?.takeIf { it.isNotBlank() }
                        if (label != null) {
                            if (isNotEmpty()) append(" • ")
                            append(label)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (unitBadge.isNotBlank()) {
                            Text(
                                text = localizedText("Unit Terpindai: $unitBadge", "Scanned Unit: $unitBadge"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        scannedUnitInfo?.uniqueUnitId?.takeIf { it.isNotBlank() }?.let { uniqueId ->
                            Text(
                                text = "ID QR Unik: $uniqueId",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                DetailRow(
                    SimlabStrings.pick(lang, "Kategori", "Category"),
                    asset.categoryName.ifBlank { SimlabStrings.pick(lang, "Aset Lab", "Lab Asset") }
                )
                DetailRow(
                    SimlabStrings.pick(lang, "Status & Kondisi", "Status & Condition"),
                    "${asset.assetStatus.labelFor(lang)} • ${asset.assetCondition.labelFor(lang)}"
                )
                DetailRow(
                    SimlabStrings.pick(lang, "Stok Siap Pakai", "Usable Stock"),
                    SimlabStrings.pick(
                        lang,
                        "$effectiveAvail tersedia dari $usableUnits siap pakai (Total ${asset.totalStock})",
                        "$effectiveAvail available of $usableUnits usable (Total ${asset.totalStock})"
                    )
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickUnitPill("${SimlabStrings.pick(lang, "Baik", "Good")}: ${asset.effectiveGoodCount()}", Color(0xFF059669))
                    QuickUnitPill("${SimlabStrings.pick(lang, "R.Ringan", "Minor")}: ${asset.effectiveMinorDamageCount()}", Color(0xFFD97706))
                    QuickUnitPill("${SimlabStrings.pick(lang, "R.Berat", "Heavy")}: ${asset.effectiveHeavyDamageCount()}", Color(0xFFDC2626))
                    QuickUnitPill("${SimlabStrings.pick(lang, "Hilang", "Lost")}: ${asset.effectiveLostCount()}", Color(0xFF64748B))
                    if (nonActiveUnits > 0) {
                        QuickUnitPill("${SimlabStrings.pick(lang, "Nonaktif/Hilang", "Non-Active/Lost")}: $nonActiveUnits", Color(0xFFB91C1C))
                    }
                }

                Text(
                    text = SimlabStrings.pick(lang, "Aksi Cepat Teknisi / Staf Lab:", "Technician / Lab Staff Quick Actions:"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (inOpnameMode && onVerifyInOpname != null) {
                    Button(
                        onClick = { onVerifyInOpname(asset) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_qr_action_opname")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            SimlabStrings.pick(lang, "Verifikasi Opname Unit Ini", "Verify Unit in Opname"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = { onBorrowAsset(asset) },
                    enabled = canBorrow,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_qr_action_borrow")
                ) {
                    Icon(Icons.Default.Handyman, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (canBorrow) {
                            SimlabStrings.pick(
                                lang,
                                "Pinjamkan Aset Ini ($effectiveAvail tersedia)",
                                "Loan This Asset ($effectiveAvail available)"
                            )
                        } else {
                            SimlabStrings.pick(lang, "Stok Tidak Tersedia", "Stock Unavailable")
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onReportDamage(asset) },
                        enabled = canOperate,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_qr_action_report")
                    ) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            SimlabStrings.pick(lang, "Lapor Rusak", "Report Damage"),
                            fontSize = 11.5.sp,
                            color = Color(0xFFDC2626),
                            maxLines = 1
                        )
                    }

                    if (canScheduleMaintenance) {
                        OutlinedButton(
                            onClick = { onScheduleMaintenance(asset) },
                            enabled = canOperate && canScheduleMaintenance,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_qr_action_maintenance")
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                SimlabStrings.maintenance(lang),
                                fontSize = 11.5.sp,
                                color = Color(0xFFD97706),
                                maxLines = 1
                            )
                        }
                    }
                }

                if (onOpenTimeline != null) {
                    OutlinedButton(
                        onClick = { onOpenTimeline(asset) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_qr_action_timeline")
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(SimlabStrings.assetTimeline360(lang), fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = { onViewDetail(asset) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_qr_action_detail")
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        SimlabStrings.pick(
                            lang,
                            "Lihat Detail & Bagikan Label QR",
                            "View Details & Share QR Label"
                        ),
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.close(lang)) }
        }
    )
}

@Composable
private fun QuickUnitPill(text: String, tint: Color) {
    Box(
        modifier = Modifier
            .background(tint.copy(alpha = 0.13f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun LabQuickActionSheet(
    lab: Lab,
    canBookLab: Boolean,
    canViewSchedule: Boolean = true,
    canViewInventory: Boolean = true,
    onDismiss: () -> Unit,
    onBookLab: (Lab) -> Unit,
    onOpenSchedule: (Lab) -> Unit,
    onOpenInventory: (Lab) -> Unit
) {
    val lang = LocalAppLanguage.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = TealDark)
                Column {
                    Text(
                        text = lab.name.ifBlank { lab.code },
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${lab.code} • ${lab.effectiveMajorCode()}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = TealDark
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow(
                    SimlabStrings.pick(lang, "Lokasi Ruang", "Room Location"),
                    lab.location.ifBlank { "-" }
                )
                DetailRow(
                    SimlabStrings.pick(lang, "Kapasitas", "Capacity"),
                    "${lab.capacity} ${localizedText("kursi", "seats")}"
                )
                DetailRow(
                    SimlabStrings.pick(lang, "Penanggung Jawab", "PIC"),
                    lab.picName.ifBlank { "-" }
                )

                Text(
                    text = SimlabStrings.pick(lang, "Pilih Aksi Ruang Lab:", "Choose Lab Room Action:"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Button(
                    onClick = { onBookLab(lab) },
                    enabled = canBookLab && lab.isActive,
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_qr_lab_action_booking")
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (!lab.isActive) {
                            SimlabStrings.pick(lang, "Lab Nonaktif", "Lab Inactive")
                        } else {
                            SimlabStrings.pick(lang, "Booking / Pinjam Lab Ini", "Book This Lab Room")
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }

                if (canViewSchedule) {
                    OutlinedButton(
                        onClick = { onOpenSchedule(lab) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_qr_lab_action_schedule")
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            SimlabStrings.pick(lang, "Lihat Jadwal & KBM Lab", "View Lab Schedule & KBM"),
                            fontSize = 12.sp
                        )
                    }
                }

                if (canViewInventory) {
                    OutlinedButton(
                        onClick = { onOpenInventory(lab) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_qr_lab_action_inventory")
                    ) {
                        Icon(Icons.Default.Inventory2, contentDescription = null, tint = Color(0xFF0F766E), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            SimlabStrings.pick(lang, "Lihat Inventaris Lab", "View Lab Inventory"),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.close(lang)) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)

@Composable
fun LabQrQuickActionSheet(
    lab: Lab,
    activeBookingsCount: Int,
    canBookLab: Boolean,
    onDismiss: () -> Unit,
    onBookLab: (Lab) -> Unit,
    onViewSchedule: (Lab) -> Unit,
    onViewInventory: (Lab) -> Unit
) {
    val lang = LocalAppLanguage.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MeetingRoom,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Column {
                    Text(
                        text = lab.name.ifBlank { lab.code },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${lab.code} • ${lab.effectiveMajorCode()} • ${lab.capacity} ${localizedText("Kursi", "Seats")}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailRow(
                    label = localizedText("Lokasi Ruang", "Room Location"),
                    value = lab.location.ifBlank { "-" }
                )
                DetailRow(
                    label = localizedText("Penanggung Jawab", "PIC"),
                    value = lab.picName.ifBlank { "-" }
                )
                DetailRow(
                    label = localizedText("Booking Aktif", "Active Bookings"),
                    value = "$activeBookingsCount ${localizedText("jadwal", "bookings")}"
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canBookLab) {
                        Button(
                            onClick = { onBookLab(lab) },
                            colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_lab_qr_book")
                        ) {
                            Icon(Icons.Default.MeetingRoom, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                localizedText("Ajukan / Catat Peminjaman Lab", "Book / Reserve This Lab"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { onViewSchedule(lab) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_lab_qr_schedule")
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            localizedText("Lihat Jadwal KBM & Penggunaan Lab", "View Lab & KBM Schedule"),
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { onViewInventory(lab) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_lab_qr_inventory")
                    ) {
                        Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            localizedText("Lihat Inventaris Aset Lab", "View Lab Asset Inventory"),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.close(lang))
            }
        }
    )
}


