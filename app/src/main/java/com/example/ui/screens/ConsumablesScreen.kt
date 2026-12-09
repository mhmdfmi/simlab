package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ConsumableItem
import com.example.data.model.ConsumableTransaction
import com.example.data.model.ConsumableTxType
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.repository.AppLanguage
import com.example.data.repository.AuditRepository
import com.example.data.repository.ConsumableRepository
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.ConsumableFormDialog
import com.example.ui.components.ConsumableTransactionDialog
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabMiniStatItem
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.SimlabUniformStatGrid
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConsumablesScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    consumables: List<ConsumableItem>,
    consumableLogs: List<ConsumableTransaction>,
    consumableRepository: ConsumableRepository,
    auditRepository: AuditRepository,
    defaultMinStock: Int = 5,
    isReadOnlyMaintenance: Boolean = false
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    val canOperate = userProfile?.isActiveApproved == true && !isReadOnlyMaintenance
    val scopedLabs = remember(labs, userProfile) {
        MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
    }
    val allowedLabSet = remember(scopedLabs) {
        scopedLabs.map { it.code.uppercase() }.toSet()
    }

    val scopedItems = remember(consumables, selectedLabId, userProfile, allowedLabSet) {
        consumables.filter { item ->
            val inLab = selectedLabId.isBlank() || selectedLabId == "ALL" || item.labId.equals(selectedLabId, ignoreCase = true)
            val inScope = userProfile?.hasGlobalLabAccess == true || item.labId.uppercase() in allowedLabSet
            inLab && inScope
        }
    }
    val scopedLogs = remember(consumableLogs, selectedLabId, userProfile, allowedLabSet) {
        consumableLogs.filter { log ->
            val inLab = selectedLabId.isBlank() || selectedLabId == "ALL" || log.labId.equals(selectedLabId, ignoreCase = true)
            val inScope = userProfile?.hasGlobalLabAccess == true || log.labId.uppercase() in allowedLabSet
            inLab && inScope
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var stockFilter by remember { mutableStateOf<String?>(null) } // null, "LOW", "OUT"
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ConsumableItem?>(null) }
    var txTarget by remember { mutableStateOf<Pair<ConsumableItem, ConsumableTxType>?>(null) }
    var deletingItem by remember { mutableStateOf<ConsumableItem?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val filteredItems = remember(scopedItems, searchQuery, stockFilter) {
        val q = searchQuery.trim()
        scopedItems.filter { item ->
            val matchQ = q.isBlank() ||
                item.name.contains(q, ignoreCase = true) ||
                item.code.contains(q, ignoreCase = true) ||
                item.category.contains(q, ignoreCase = true) ||
                item.labId.contains(q, ignoreCase = true)
            val matchFilter = when (stockFilter) {
                "LOW" -> item.isLowStock
                "OUT" -> item.isOutOfStock
                else -> true
            }
            matchQ && matchFilter
        }
    }

    val filteredLogs = remember(scopedLogs, searchQuery) {
        val q = searchQuery.trim()
        scopedLogs.filter { log ->
            q.isBlank() ||
                log.consumableName.contains(q, ignoreCase = true) ||
                log.purposeOrSource.contains(q, ignoreCase = true) ||
                log.actorName.contains(q, ignoreCase = true) ||
                log.labId.contains(q, ignoreCase = true)
        }
    }

    val lowCount = remember(scopedItems) { scopedItems.count { it.isLowStock && !it.isOutOfStock } }
    val outCount = remember(scopedItems) { scopedItems.count { it.isOutOfStock } }
    val dateFmt = remember(lang) {
        SimpleDateFormat("dd MMM, HH:mm", if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID"))
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canOperate && scopedLabs.isNotEmpty() && selectedTab == 0) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_add_consumable")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Tambah Bahan", "Add Consumable"))
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            SimlabPageHeader(
                title = SimlabStrings.consumables(lang),
                subtitle = localizedText(
                    "Kabel UTP, konektor RJ45, pasta termal & log mutasi stok lab",
                    "UTP cables, RJ45 connectors, thermal paste & immutable stock ledger"
                ),
                leadingIcon = Icons.Default.Cable,
                trailingContent = {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x1810B981))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .clickable {
                                ExcelExportHelper.exportConsumables(
                                    context = context,
                                    items = filteredItems,
                                    labFilter = selectedLabId,
                                    actorName = userProfile?.name ?: "Staf Lab",
                                    language = lang
                                ).onFailure { err ->
                                    Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("btn_export_consumables_xlsx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Share, contentDescription = SimlabStrings.exportExcel(lang), tint = Color(0xFF10B981), modifier = Modifier.size(15.dp))
                            Text("XLSX", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                        }
                    }
                }
            )

            SimlabUniformStatGrid(
                stats = listOf(
                    SimlabMiniStatItem(localizedText("Total Item", "Total Items"), "${scopedItems.size}", localizedText("Terdaftar", "Registered"), Icons.Default.Inventory2, TealDark),
                    SimlabMiniStatItem(localizedText("Stok Menipis", "Low Stock"), "$lowCount", localizedText("Perlu restock", "Restock soon"), Icons.Default.Warning, Color(0xFFF59E0B)),
                    SimlabMiniStatItem(localizedText("Stok Habis", "Out of Stock"), "$outCount", localizedText("Kritis", "Critical"), Icons.Default.RemoveCircleOutline, Color(0xFFEF4444)),
                    SimlabMiniStatItem(localizedText("Mutasi Log", "Ledger Logs"), "${scopedLogs.size}", localizedText("Tercatat", "Recorded"), Icons.Default.History, Color(0xFF0284C7))
                )
            )

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(localizedText("Stok Bahan (${scopedItems.size})", "Stock List (${scopedItems.size})"), fontSize = 12.sp) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(localizedText("Riwayat Mutasi (${scopedLogs.size})", "Transaction Log (${scopedLogs.size})"), fontSize = 12.sp) }
                )
            }

            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = localizedText("Cari nama bahan, kode, kategori, atau keperluan...", "Search item name, code, category, or purpose...")
            )

            if (selectedTab == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConditionFilterChip(label = SimlabStrings.all(lang), count = scopedItems.size, isSelected = stockFilter == null, onClick = { stockFilter = null })
                    ConditionFilterChip(label = localizedText("Stok Menipis", "Low Stock"), count = scopedItems.count { it.isLowStock }, isSelected = stockFilter == "LOW", onClick = { stockFilter = if (stockFilter == "LOW") null else "LOW" })
                    ConditionFilterChip(label = localizedText("Habis", "Out of Stock"), count = outCount, isSelected = stockFilter == "OUT", onClick = { stockFilter = if (stockFilter == "OUT") null else "OUT" })
                }

                if (filteredItems.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SimlabEmptyState(
                            icon = Icons.Default.Cable,
                            title = localizedText("Belum Ada Bahan Habis Pakai", "No Consumables Yet"),
                            subtitle = localizedText(
                                "Tambahkan item seperti Kabel UTP, Konektor RJ45, atau Pasta Termal untuk memantau stok & pemakaian.",
                                "Add items such as UTP cables, RJ45 plugs, or thermal paste to track stock & usage."
                            )
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredItems, key = { it.id.ifBlank { it.code } }) { item ->
                            val badgeVariant = when {
                                item.isOutOfStock -> BadgeVariant.DANGER
                                item.isLowStock -> BadgeVariant.WARNING
                                else -> BadgeVariant.SUCCESS
                            }
                            val badgeText = when {
                                item.isOutOfStock -> localizedText("Habis", "Out of Stock")
                                item.isLowStock -> localizedText("Stok Menipis", "Low Stock")
                                else -> localizedText("Aman", "Sufficient")
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${item.labId} • ${item.code}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0284C7)
                                    )
                                    SimlabStatusBadge(text = badgeText, variant = badgeVariant)
                                }
                                Text(item.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "${item.category} • ${localizedText("Batas min", "Min threshold")}: ${item.minStock} ${item.unit}",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (item.notes.isNotBlank()) {
                                    Text(item.notes, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${item.currentStock} ${item.unit}",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.isLowStock) Color(0xFFEF4444) else Color(0xFF059669)
                                    )
                                    if (canOperate) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(
                                                onClick = { txTarget = item to ConsumableTxType.OUT },
                                                enabled = item.currentStock > 0,
                                                modifier = Modifier.heightIn(min = 40.dp)
                                            ) {
                                                Text(localizedText("- Pakai", "- Use"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Button(
                                                onClick = { txTarget = item to ConsumableTxType.IN },
                                                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                                                modifier = Modifier.heightIn(min = 40.dp)
                                            ) {
                                                Text(localizedText("+ Restock", "+ Restock"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            IconButton(onClick = { editingItem = item }) {
                                                Icon(Icons.Default.Edit, contentDescription = SimlabStrings.edit(lang), modifier = Modifier.size(18.dp))
                                            }
                                            if (com.example.domain.AccessPolicy.canOperateLab(userProfile, item.labId, labs)) {
                                                IconButton(onClick = { deletingItem = item }) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = SimlabStrings.delete(lang), tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(80.dp)) }
                    }
                }
            } else {
                if (filteredLogs.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SimlabEmptyState(
                            icon = Icons.Default.History,
                            title = localizedText("Belum Ada Riwayat Mutasi", "No Stock Transactions Yet"),
                            subtitle = localizedText(
                                "Setiap pemakaian dan penambahan stok bahan habis pakai tercatat permanen di sini.",
                                "Every consumable restock and usage is permanently logged here."
                            )
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredLogs, key = { it.id }) { log ->
                            val isIn = log.typeEnum == ConsumableTxType.IN
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(log.consumableName, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(log.purposeOrSource, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val timeStr = log.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "-"
                                    Text("${log.labId} • ${log.actorName} • $timeStr", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.primary)
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    SimlabStatusBadge(
                                        text = if (isIn) "+${log.quantity}" else "-${log.quantity}",
                                        variant = if (isIn) BadgeVariant.SUCCESS else BadgeVariant.INFO
                                    )
                                    Text(
                                        text = "${log.beforeStock} → ${log.afterStock}",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(40.dp)) }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingItem != null) {
        ConsumableFormDialog(
            labs = scopedLabs,
            defaultLabId = selectedLabId,
            initial = editingItem,
            defaultMinStock = defaultMinStock,
            isSubmitting = isBusy,
            onDismiss = {
                showCreateDialog = false
                editingItem = null
            },
            onSave = { item ->
                isBusy = true
                scope.launch {
                    val res = consumableRepository.saveConsumable(
                        item.copy(createdBy = item.createdBy.ifBlank { userProfile?.id.orEmpty() }),
                        actorName = userProfile?.name ?: "Staf Lab"
                    )
                    isBusy = false
                    res.onSuccess { docId ->
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Staf Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = if (editingItem == null) "CREATE_CONSUMABLE" else "UPDATE_CONSUMABLE",
                            entityType = "CONSUMABLE",
                            entityId = docId,
                            labId = item.labId,
                            details = "${item.code} • ${item.name} (${item.currentStock} ${item.unit})"
                        )
                        showCreateDialog = false
                        editingItem = null
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    txTarget?.let { (item, txType) ->
        ConsumableTransactionDialog(
            item = item,
            txType = txType,
            isSubmitting = isBusy,
            onDismiss = { txTarget = null },
            onConfirm = { qty, purpose ->
                isBusy = true
                scope.launch {
                    val res = consumableRepository.recordTransaction(
                        consumableId = item.id,
                        txType = txType,
                        quantity = qty,
                        purposeOrSource = purpose,
                        actorId = userProfile?.id.orEmpty(),
                        actorName = userProfile?.name ?: "Staf Lab"
                    )
                    isBusy = false
                    res.onSuccess { afterStock ->
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Staf Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = if (txType == ConsumableTxType.IN) "CONSUMABLE_RESTOCK" else "CONSUMABLE_USAGE",
                            entityType = "CONSUMABLE",
                            entityId = item.id,
                            labId = item.labId,
                            details = "${item.name} (${txType.code} $qty ${item.unit} -> sisa $afterStock): $purpose"
                        )
                        txTarget = null
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    deletingItem?.let { item ->
        SimlabConfirmDialog(
            title = localizedText("Hapus ${item.name}?", "Delete ${item.name}?"),
            message = localizedText(
                "Item bahan habis pakai ${item.code} akan dihapus dari daftar stok Lab ${item.labId}.",
                "Consumable item ${item.code} will be removed from Lab ${item.labId}."
            ),
            confirmText = SimlabStrings.delete(lang),
            dismissText = SimlabStrings.cancel(lang),
            accentColor = Color(0xFFDC2626),
            onConfirm = {
                deletingItem = null
                scope.launch {
                    consumableRepository.deleteConsumable(item.id)
                        .onSuccess {
                            auditRepository.logActivity(
                                actorId = userProfile?.id.orEmpty(),
                                actorName = userProfile?.name ?: "Staf Lab",
                                actorRole = userProfile?.role ?: "staf_lab",
                                action = "DELETE_CONSUMABLE",
                                entityType = "CONSUMABLE",
                                entityId = item.id,
                                labId = item.labId,
                                details = "Menghapus BHP ${item.code} • ${item.name} (${item.currentStock} ${item.unit})"
                            )
                        }
                        .onFailure { err ->
                            Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                        }
                }
            },
            onDismiss = { deletingItem = null }
        )
    }
}
