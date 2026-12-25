package com.example.ui.components.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizeConditionString
import com.example.ui.theme.localizedText
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ProofPhotoBadge
import com.example.ui.components.shared.SimlabStatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoanItemCard(
    loan: EquipmentLoan,
    labs: List<Lab> = emptyList(),
    userProfile: UserProfile?,
    isCompact: Boolean = false,
    onViewDetail: () -> Unit,
    onViewQr: () -> Unit = onViewDetail,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReturn: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
    val dateFormat = remember(lang) { SimpleDateFormat("dd MMM yyyy • HH:mm", locale) }
    val loanDateStr = loan.loanDate?.toDate()?.let { dateFormat.format(it) } ?: localizedText("Waktu Pinjam", "Loan Date")
    val dueDateStr = loan.dueDate?.toDate()?.let { dateFormat.format(it) } ?: localizedText("Tenggat", "Due Date")
    val canAct = canUserActOnLoan(userProfile, loan, labs)
    val canDelete = canUserDeleteLoan(userProfile, loan, labs)

    val statusVariant = when (loan.loanStatus) {
        LoanStatus.BORROWED -> BadgeVariant.WARNING
        LoanStatus.RETURNED -> BadgeVariant.SUCCESS
        LoanStatus.OVERDUE -> BadgeVariant.DANGER
        LoanStatus.PARTIALLY_RETURNED -> BadgeVariant.INFO
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(if (isCompact) 12.dp else 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color(0x200F766E), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = loan.labName.ifBlank { loan.labId },
                            color = TealLight,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    ProofPhotoBadge(hasPhoto = loan.proofPhotoBase64.isNotBlank())
                    SimlabStatusBadge(text = loan.loanStatus.labelFor(lang), variant = statusVariant)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "${loan.borrowerName} • ${loan.borrowerClass}",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "$loanDateStr – $dueDateStr",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0x100F766E), RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = localizedText("Aset Dipinjam", "Borrowed Assets"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    loan.items.take(3).forEach { item ->
                        Text(
                            text = "• ${item.assetName} (${SimlabStrings.unitCount(item.quantity, lang)}) - ${localizeConditionString(item.conditionOut, lang)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (loan.items.size > 3) {
                        Text(
                            text = localizedText("+${loan.items.size - 3} aset lainnya", "+${loan.items.size - 3} more assets"),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onViewQr,
                    modifier = Modifier.testTag("btn_loan_card_qr_${loan.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode2,
                        contentDescription = localizedText("Tiket & Label QR Pinjaman", "Loan QR Ticket & Labels"),
                        tint = Color(0xFF4338CA),
                        modifier = Modifier.size(20.dp)
                    )
                }
                OutlinedButton(onClick = onViewDetail, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(36.dp)) {
                    Text(localizedText("Detail", "Details"), fontSize = 11.sp)
                }
                if (canAct) {
                    OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(36.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.edit(lang), fontSize = 11.sp)
                    }
                }
                if (canDelete) {
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color(0xFFEF4444))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.delete(lang), fontSize = 11.sp, color = Color(0xFFEF4444))
                    }
                }
                if (canAct && (loan.loanStatus == LoanStatus.BORROWED || loan.loanStatus == LoanStatus.OVERDUE)) {
                    Button(
                        onClick = onReturn,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(localizedText("Kembalikan", "Return"), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
