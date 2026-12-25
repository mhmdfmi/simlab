package com.example.ui.components.shared

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.repository.governance.SystemNumberingQrPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.util.BookingQrTarget
import com.example.util.LabelPrintHelper
import com.example.util.QrCodeUtils
import com.example.util.QrLabelIdentityBuilder
import com.example.util.UnifiedLabelRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val LoanAccent = Color(0xFF4338CA)
private val BookingAccent = Color(0xFF047857)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoanQrTicketDialog(
    loan: EquipmentLoan,
    schoolName: String = "SIMLAB",
    numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    onDismiss: () -> Unit,
    onPrinted: (labelCount: Int, pageCount: Int, uniqueLoanCode: String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val uniqueLoanCode = remember(loan, numberingQrPolicy.loanCodePrefix) {
        QrLabelIdentityBuilder.buildUniqueLoanCode(loan, numberingQrPolicy.loanCodePrefix)
    }
    val unitTargets = remember(loan, numberingQrPolicy.loanCodePrefix) {
        QrLabelIdentityBuilder.buildLoanUnitTargets(loan, numberingQrPolicy.loanCodePrefix)
    }
    val preset = numberingQrPolicy.resolvedQrPreset

    var showUnitsTab by remember(loan.id) { mutableStateOf(false) }
    var activeUnitIdx by remember(loan.id, unitTargets.size) { mutableIntStateOf(0) }
    val safeUnitIdx = activeUnitIdx.coerceIn(0, (unitTargets.size - 1).coerceAtLeast(0))
    val activeUnitTarget = unitTargets.getOrNull(safeUnitIdx)

    var includeTicketInPrint by remember(loan.id) { mutableStateOf(true) }
    var selectedUnitKeys by remember(loan.id, unitTargets.size) {
        mutableStateOf(unitTargets.map { it.selectionKey }.toSet())
    }

    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        showUnitsTab,
        activeUnitTarget,
        uniqueLoanCode,
        schoolName,
        lang,
        numberingQrPolicy.showSchoolLogoOnQr
    ) {
        value = withContext(Dispatchers.Default) {
            val logo = QrCodeUtils.loadCachedLogoBitmapIfEnabled(context, numberingQrPolicy.showSchoolLogoOnQr)
            try {
                if (showUnitsTab && activeUnitTarget != null) {
                    UnifiedLabelRenderer.createLoanUnitLabelBitmap(
                        target = activeUnitTarget,
                        schoolName = schoolName,
                        language = lang,
                        logoBitmap = logo
                    )
                } else {
                    UnifiedLabelRenderer.createLoanTicketBitmap(
                        loan = loan,
                        uniqueLoanCode = uniqueLoanCode,
                        schoolName = schoolName,
                        language = lang,
                        logoBitmap = logo
                    )
                }
            } finally {
                runCatching { logo?.recycle() }
            }
        }
    }

    val unitsToPrint = remember(selectedUnitKeys, unitTargets) {
        unitTargets.filter { it.selectionKey in selectedUnitKeys }
    }
    val totalPrintCount = (if (includeTicketInPrint) 1 else 0) + unitsToPrint.size
    val estPages = remember(totalPrintCount, preset) {
        LabelPrintHelper.totalLabelPages(totalPrintCount, preset.labelsPerPage)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = LoanAccent)
                Column {
                    Text(
                        localizedText("QR Tiket & Unit Pinjaman", "Loan Ticket & Unit QR"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$uniqueLoanCode • ${unitTargets.size} unit",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                if (unitTargets.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !showUnitsTab,
                            onClick = { showUnitsTab = false },
                            label = { Text(localizedText("Tiket Transaksi", "Transaction Ticket"), fontSize = 11.5.sp) },
                            modifier = Modifier.testTag("chip_loan_qr_ticket_tab")
                        )
                        FilterChip(
                            selected = showUnitsTab,
                            onClick = { showUnitsTab = true },
                            label = { Text(localizedText("Label Unit (${unitTargets.size})", "Unit Labels (${unitTargets.size})"), fontSize = 11.5.sp) },
                            modifier = Modifier.testTag("chip_loan_qr_units_tab")
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(UnifiedLabelRenderer.PREVIEW_WIDTH_PX.toFloat() / UnifiedLabelRenderer.PREVIEW_HEIGHT_PX.toFloat())
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = if (showUnitsTab && activeUnitTarget != null) {
                                "QR ${activeUnitTarget.uniqueUnitId}"
                            } else {
                                "QR $uniqueLoanCode"
                            },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp, color = LoanAccent)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val activeCode = if (showUnitsTab && activeUnitTarget != null) {
                        activeUnitTarget.uniqueUnitId
                    } else {
                        uniqueLoanCode
                    }
                    val activeTitle = if (showUnitsTab && activeUnitTarget != null) {
                        "${activeUnitTarget.item.assetName} • ${activeUnitTarget.unitBadgeText}"
                    } else {
                        "${loan.borrowerName} • ${loan.labName.ifBlank { loan.labId }}"
                    }
                    Text(activeTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LoanAccent)
                    Text(
                        text = "ID QR Unik: $activeCode",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (showUnitsTab && unitTargets.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        unitTargets.forEachIndexed { idx, target ->
                            FilterChip(
                                selected = idx == safeUnitIdx,
                                onClick = { activeUnitIdx = idx },
                                label = {
                                    Text(
                                        "${target.item.assetName.take(12)} ${target.unitBadgeText}",
                                        fontSize = 10.5.sp,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }

                if (showUnitsTab && unitTargets.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { includeTicketInPrint = !includeTicketInPrint }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (includeTicketInPrint) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (includeTicketInPrint) LoanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                localizedText("Sertakan Tiket Transaksi ($uniqueLoanCode)", "Include Transaction Ticket ($uniqueLoanCode)"),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { selectedUnitKeys = unitTargets.map { it.selectionKey }.toSet() },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(localizedText("Pilih Semua Unit", "Select All Units"), fontSize = 11.sp)
                            }
                            TextButton(
                                onClick = { selectedUnitKeys = emptySet() },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(localizedText("Kosongkan", "Clear"), fontSize = 11.sp)
                            }
                        }
                        unitTargets.forEachIndexed { idx, target ->
                            val isChecked = target.selectionKey in selectedUnitKeys
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isChecked) LoanAccent.copy(alpha = 0.08f) else Color.Transparent)
                                    .clickable {
                                        selectedUnitKeys = if (isChecked) selectedUnitKeys - target.selectionKey
                                        else selectedUnitKeys + target.selectionKey
                                        activeUnitIdx = idx
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = null,
                                    tint = if (isChecked) LoanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${target.item.assetName} • ${target.unitBadgeText}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        target.uniqueUnitId,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val res = if (showUnitsTab && activeUnitTarget != null) {
                                QrCodeUtils.shareLoanUnitLabelBitmap(context, activeUnitTarget, schoolName, lang)
                            } else {
                                QrCodeUtils.shareLoanTicketBitmap(context, loan, uniqueLoanCode, schoolName, lang)
                            }
                            if (res.isFailure) {
                                Toast.makeText(
                                    context,
                                    SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal membagikan QR pinjaman", "Failed to share loan QR"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_share_loan_qr")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (showUnitsTab) localizedText("Bagikan Unit Ini", "Share This Unit")
                            else localizedText("Bagikan Tiket", "Share Ticket"),
                            fontSize = 12.sp
                        )
                    }
                }

                Text(
                    text = localizedText(
                        "Cetak siap: $totalPrintCount label (estimasi ${estPages.coerceAtLeast(1)} halaman A4 • ${preset.localizedLabel(lang)})",
                        "Ready to print: $totalPrintCount labels (est. ${estPages.coerceAtLeast(1)} A4 pages • ${preset.localizedLabel(lang)})"
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val res = LabelPrintHelper.printLoanTicketAndUnits(
                        context = context,
                        loan = loan,
                        uniqueLoanCode = uniqueLoanCode,
                        includeTicket = includeTicketInPrint,
                        selectedUnits = unitsToPrint,
                        schoolName = schoolName,
                        language = lang,
                        preset = preset,
                        showSchoolLogo = numberingQrPolicy.showSchoolLogoOnQr,
                        signatory = reportSignatory
                    )
                    if (res.isSuccess) {
                        onPrinted(totalPrintCount, res.getOrDefault(1), uniqueLoanCode)
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal mencetak QR pinjaman", "Failed to print loan QR"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                enabled = totalPrintCount > 0,
                colors = ButtonDefaults.buttonColors(containerColor = LoanAccent),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_print_loan_qr_bundle")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(localizedText("Cetak ($totalPrintCount Label)", "Print ($totalPrintCount Labels)"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(SimlabStrings.close(lang))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingQrTicketDialog(
    booking: LabBooking,
    schoolName: String = "SIMLAB",
    numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    onDismiss: () -> Unit,
    onPrinted: (pageCount: Int, uniqueBookingCode: String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val target = remember(booking, numberingQrPolicy.bookingCodePrefix) {
        QrLabelIdentityBuilder.buildBookingQrTarget(booking, numberingQrPolicy.bookingCodePrefix)
    }
    val preset = numberingQrPolicy.resolvedQrPreset

    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        target,
        schoolName,
        lang,
        numberingQrPolicy.showSchoolLogoOnQr
    ) {
        value = withContext(Dispatchers.Default) {
            val logo = QrCodeUtils.loadCachedLogoBitmapIfEnabled(context, numberingQrPolicy.showSchoolLogoOnQr)
            try {
                UnifiedLabelRenderer.createBookingTicketBitmap(
                    booking = target.booking,
                    uniqueBookingCode = target.uniqueBookingCode,
                    schoolName = schoolName,
                    language = lang,
                    logoBitmap = logo
                )
            } finally {
                runCatching { logo?.recycle() }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = BookingAccent)
                Column {
                    Text(
                        localizedText("Tiket QR Peminjaman Lab", "Lab Booking QR Ticket"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = target.uniqueBookingCode,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(UnifiedLabelRenderer.PREVIEW_WIDTH_PX.toFloat() / UnifiedLabelRenderer.PREVIEW_HEIGHT_PX.toFloat())
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "QR ${target.uniqueBookingCode}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp, color = BookingAccent)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${booking.labName.ifBlank { booking.labId }} • ${booking.borrowerName}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = BookingAccent
                    )
                    Text(
                        text = "ID QR Unik: ${target.uniqueBookingCode}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val res = QrCodeUtils.shareBookingTicketBitmap(
                                context = context,
                                booking = target.booking,
                                uniqueBookingCode = target.uniqueBookingCode,
                                schoolName = schoolName,
                                language = lang
                            )
                            if (res.isFailure) {
                                Toast.makeText(
                                    context,
                                    SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal membagikan tiket QR", "Failed to share QR ticket"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_share_booking_qr")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(localizedText("Bagikan Tiket", "Share Ticket"), fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val res = LabelPrintHelper.printBookingTickets(
                        context = context,
                        targets = listOf(BookingQrTarget(target.booking, target.uniqueBookingCode)),
                        schoolName = schoolName,
                        language = lang,
                        preset = preset,
                        showSchoolLogo = numberingQrPolicy.showSchoolLogoOnQr,
                        signatory = reportSignatory
                    )
                    if (res.isSuccess) {
                        onPrinted(res.getOrDefault(1), target.uniqueBookingCode)
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal mencetak tiket QR", "Failed to print QR ticket"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = BookingAccent),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_print_booking_qr")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(localizedText("Cetak Tiket", "Print Ticket"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(SimlabStrings.close(lang))
            }
        }
    )
}
