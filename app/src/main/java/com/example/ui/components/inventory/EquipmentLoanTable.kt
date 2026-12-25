package com.example.ui.components.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppLanguage
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizeConditionString
import com.example.ui.theme.localizedText
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ProofPhotoBadge
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.TableHeaderCell
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState

@Composable
fun LoanStatMiniCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    bgTint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(text = title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(text = value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
    }
}

internal fun canUserActOnLoan(userProfile: UserProfile?, loan: EquipmentLoan, labs: List<Lab>): Boolean {
    if (userProfile == null || userProfile.banned) return false
    if (userProfile.isPermanentCreatorWeb) return true
    val matchedLab = labs.firstOrNull { it.code.equals(loan.labId, ignoreCase = true) }
    return if (matchedLab != null) userProfile.hasLabScope(matchedLab) else userProfile.hasLabScope(loan.labId)
}

internal fun canUserDeleteLoan(userProfile: UserProfile?, loan: EquipmentLoan, labs: List<Lab>): Boolean {
    if (userProfile == null || userProfile.banned) return false
    if (loan.status != LoanStatus.RETURNED.code) return false
    return com.example.domain.shared.AccessPolicy.canOperateLab(userProfile, loan.labId, labs)
}

@Composable
fun LoanDataTable(
    loans: List<EquipmentLoan>,
    labs: List<Lab> = emptyList(),
    userProfile: UserProfile?,
    modifier: Modifier = Modifier,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    onViewDetail: (EquipmentLoan) -> Unit,
    onViewQr: (EquipmentLoan) -> Unit = onViewDetail,
    onEdit: (EquipmentLoan) -> Unit,
    onDelete: (EquipmentLoan) -> Unit,
    onReturn: (EquipmentLoan) -> Unit
) {
    val lang = LocalAppLanguage.current
    val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
    val horizontalScrollState = rememberScrollState()
    val dateFormat = remember(lang) { SimpleDateFormat("dd/MM/yy HH:mm", locale) }
    val wScale = if (isWideMode) 1.25f else 1f
    val colId = 110.dp * wScale
    val colLab = 95.dp * wScale
    val colBorrower = 190.dp * wScale
    val colItems = 230.dp * wScale
    val colDates = 170.dp * wScale
    val colStatus = 140.dp * wScale
    val colPhoto = 105.dp * wScale
    val colApprover = 130.dp * wScale
    val colActions = 296.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScrollState)
        ) {
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell(text = "NO / ID", width = colId)
                TableHeaderCell(text = SimlabStrings.labRoom(lang).uppercase(), width = colLab)
                TableHeaderCell(text = localizedText("PEMINJAM", "BORROWER"), width = colBorrower)
                TableHeaderCell(text = localizedText("DAFTAR ASET & JUMLAH", "ASSETS & QUANTITY"), width = colItems)
                TableHeaderCell(text = localizedText("TGL PINJAM - KEMBALI", "LOAN - DUE DATE"), width = colDates)
                TableHeaderCell(text = "STATUS", width = colStatus)
                TableHeaderCell(text = localizedText("BUKTI FOTO", "PROOF PHOTO"), width = colPhoto)
                TableHeaderCell(text = localizedText("PETUGAS APPROVAL", "APPROVED BY"), width = colApprover)
                TableHeaderCell(text = localizedText("AKSI", "ACTIONS"), width = colActions)
            }

            val tableListState = rememberSimlabLookaheadLazyListState()
            LazyColumn(state = tableListState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = loans,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "loan_table_row" }
                ) { index, loan ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }
                    val canAct = canUserActOnLoan(userProfile, loan, labs)
                    val canDeleteLoan = canUserDeleteLoan(userProfile, loan, labs)

                    val statusVariant = when (loan.loanStatus) {
                        LoanStatus.BORROWED -> BadgeVariant.WARNING
                        LoanStatus.RETURNED -> BadgeVariant.SUCCESS
                        LoanStatus.OVERDUE -> BadgeVariant.DANGER
                        LoanStatus.PARTIALLY_RETURNED -> BadgeVariant.INFO
                    }

                    val loanDateStr = loan.loanDate?.toDate()?.let { dateFormat.format(it) } ?: "-"
                    val dueDateStr = loan.dueDate?.toDate()?.let { dateFormat.format(it) } ?: "-"

                    Row(
                        modifier = Modifier
                            .animateItem()
                            .background(rowBg)
                            .border(width = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(colId)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x200284C7))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = loan.id.takeLast(8).uppercase(),
                                    color = Color(0xFF0284C7),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Box(modifier = Modifier.width(colLab)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x2014B8A6))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = loan.labName.ifBlank { loan.labId },
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Column(modifier = Modifier.width(colBorrower).padding(end = 10.dp)) {
                            Text(
                                text = loan.borrowerName,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${loan.borrowerTypeEnum.labelFor(lang)} • ${loan.borrowerClass}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(modifier = Modifier.width(colItems).padding(end = 10.dp)) {
                            val itemsSummary = loan.items.joinToString(", ") { "${it.assetName} (${it.quantity}x)" }
                            Text(
                                text = itemsSummary.ifBlank { localizedText("Aset Lab", "Lab Asset") },
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = if (isWideMode) 3 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val conditionOutStr = localizeConditionString(loan.items.firstOrNull()?.conditionOut ?: "GOOD", lang)
                            Text(
                                text = localizedText("Kondisi Keluar: $conditionOutStr", "Condition Out: $conditionOutStr"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }

                        Column(modifier = Modifier.width(colDates).padding(end = 8.dp)) {
                            Text(
                                text = "$loanDateStr – $dueDateStr",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (loan.loanStatus == LoanStatus.RETURNED && loan.returnedAt != null) {
                                val retStr = dateFormat.format(loan.returnedAt.toDate())
                                Text(
                                    text = localizedText("Kembali: $retStr", "Returned: $retStr"),
                                    color = Color(0xFF10B981),
                                    fontSize = 10.sp
                                )
                            }
                        }

                        Box(modifier = Modifier.width(colStatus)) {
                            SimlabStatusBadge(text = loan.loanStatus.labelFor(lang), variant = statusVariant)
                        }

                        Box(modifier = Modifier.width(colPhoto)) {
                            ProofPhotoBadge(hasPhoto = loan.proofPhotoBase64.isNotBlank())
                        }

                        Box(modifier = Modifier.width(colApprover).padding(end = 8.dp)) {
                            Text(
                                text = loan.approvedByName.ifBlank { "-" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.width(colActions),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canAct && (loan.loanStatus == LoanStatus.BORROWED || loan.loanStatus == LoanStatus.OVERDUE)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x2010B981))
                                        .clickable { onReturn(loan) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.AssignmentReturn,
                                            contentDescription = localizedText("Kembalikan", "Return"),
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            localizedText("Kembalikan", "Return"),
                                            color = Color(0xFF10B981),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x184338CA))
                                    .clickable { onViewQr(loan) }
                                    .testTag("btn_loan_table_qr_${loan.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.QrCode2, contentDescription = localizedText("Tiket & Label QR", "QR Ticket & Labels"), tint = Color(0xFF4338CA), modifier = Modifier.size(16.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable { onViewDetail(loan) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Info, contentDescription = localizedText("Detail", "Details"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                            if (canAct) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x2014B8A6))
                                        .clickable { onEdit(loan) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = SimlabStrings.edit(lang), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                            if (canDeleteLoan) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x20EF4444))
                                        .clickable { onDelete(loan) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = SimlabStrings.delete(lang), tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(if (isFocusMode) 16.dp else 84.dp)) }
            }
        }
    }
}
