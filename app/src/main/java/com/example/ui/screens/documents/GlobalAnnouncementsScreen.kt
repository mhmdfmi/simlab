package com.example.ui.screens.documents

import android.widget.Toast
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.AnnouncementPriority
import com.example.data.model.inventory.AnnouncementScope
import com.example.data.model.inventory.GlobalAnnouncement
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.documents.GlobalAnnouncementRepository
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.screens.governance.CreatorOnlyAccessGuard

@Composable
fun GlobalAnnouncementsScreen(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    announcements: List<GlobalAnnouncement>,
    globalAnnouncementRepository: GlobalAnnouncementRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    if (currentUserProfile?.isPermanentCreatorWeb != true) {
        CreatorOnlyAccessGuard()
        return
    }

    var showCreate by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<GlobalAnnouncement?>(null) }
    var deletingItem by remember { mutableStateOf<GlobalAnnouncement?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val dateFormatter = remember(lang) {
        val locale = if (lang == com.example.data.repository.shared.AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
        SimpleDateFormat("dd MMM yyyy", locale)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreate = true },
                containerColor = TealDark,
                contentColor = Color.White,
                modifier = Modifier.testTag("fab_add_announcement")
            ) {
                Icon(Icons.Default.Add, contentDescription = localizedText("Buat Pengumuman", "New Announcement"))
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                SimlabPageHeader(
                    title = SimlabStrings.globalAnnouncements(lang),
                    subtitle = localizedText(
                        "Publikasikan pengumuman penting di Dashboard untuk seluruh pengguna atau jurusan/Ruang Lab tertentu.",
                        "Broadcast Dashboard banners to all users or specific Majors/Lab Rooms."
                    ),
                    leadingIcon = Icons.Default.Campaign,
                    trailingContent = {
                        SimlabStatusBadge(text = "${announcements.count { it.isActive }} ${localizedText("Aktif", "Active")}", variant = BadgeVariant.SUCCESS)
                    }
                )
            }

            if (announcements.isEmpty()) {
                item(key = "empty") {
                    SimlabEmptyState(
                        icon = Icons.Default.Campaign,
                        title = localizedText("Belum Ada Pengumuman Global", "No Global Announcements Yet"),
                        subtitle = localizedText(
                            "Tekan tombol + untuk membuat pengumuman pemeliharaan, libur lab, atau info penting lainnya.",
                            "Tap + to publish maintenance alerts, lab closures, or operational updates."
                        )
                    )
                }
            } else {
                items(announcements, key = { it.id }) { ann ->
                    val priorityVariant = when (ann.priorityEnum) {
                        AnnouncementPriority.URGENT -> BadgeVariant.DANGER
                        AnnouncementPriority.WARNING -> BadgeVariant.WARNING
                        AnnouncementPriority.INFO -> BadgeVariant.INFO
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
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (ann.isPinned) {
                                    Icon(Icons.Default.PushPin, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = ann.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            SimlabStatusBadge(text = ann.priorityEnum.labelFor(lang), variant = priorityVariant)
                        }
                        Text(
                            text = ann.message,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val scopeText = if (ann.scopeEnum == AnnouncementScope.ALL) {
                                ann.scopeEnum.labelFor(lang)
                            } else {
                                "${ann.scopeEnum.labelFor(lang)}: ${ann.targetLabel.ifBlank { ann.targetId }}"
                            }
                            val expText = if (ann.expiresAtMs > 0L) " • Exp ${dateFormatter.format(Date(ann.expiresAtMs))}" else ""
                            Text(
                                text = "$scopeText$expText",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = ann.isActive,
                                    onCheckedChange = { active ->
                                        scope.launch {
                                            val res = globalAnnouncementRepository.toggleActive(ann.id, active)
                                            res.onFailure { err ->
                                                Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                )
                                IconButton(onClick = { editingItem = ann }) {
                                    Icon(Icons.Default.Edit, contentDescription = SimlabStrings.edit(lang), tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { deletingItem = ann }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = SimlabStrings.delete(lang), tint = Color(0xFFEF4444))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate || editingItem != null) {
        AnnouncementFormDialog(
            initial = editingItem,
            labs = labs,
            majors = majors,
            isSubmitting = isBusy,
            onDismiss = {
                showCreate = false
                editingItem = null
            },
            onSave = { draft ->
                isBusy = true
                scope.launch {
                    val actorName = currentUserProfile.name.ifBlank { currentUserProfile.email }
                    val res = globalAnnouncementRepository.saveAnnouncement(
                        draft.copy(
                            createdBy = draft.createdBy.ifBlank { currentUserProfile.id },
                            createdByName = draft.createdByName.ifBlank { actorName.ifBlank { "Creator Web" } }
                        )
                    )
                    isBusy = false
                    res.onSuccess { docId ->
                        auditRepository.logActivity(
                            actorId = currentUserProfile.id,
                            actorName = actorName.ifBlank { "Creator Web" },
                            actorRole = currentUserProfile.role,
                            action = if (editingItem == null) "CREATE_ANNOUNCEMENT" else "UPDATE_ANNOUNCEMENT",
                            entityType = "GLOBAL_ANNOUNCEMENT",
                            entityId = docId,
                            labId = if (draft.scopeEnum == AnnouncementScope.LAB) draft.targetId else "ALL",
                            details = "Pengumuman: ${draft.title} (${draft.priority}, scope ${draft.targetScope})"
                        )
                        showCreate = false
                        editingItem = null
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    deletingItem?.let { target ->
        SimlabConfirmDialog(
            title = localizedText("Hapus Pengumuman?", "Delete Announcement?"),
            message = localizedText(
                "Pengumuman \"${target.title}\" akan dihapus permanen.",
                "Announcement \"${target.title}\" will be permanently deleted."
            ),
            confirmText = SimlabStrings.delete(lang),
            dismissText = SimlabStrings.cancel(lang),
            accentColor = Color(0xFFDC2626),
            onDismiss = { deletingItem = null },
            onConfirm = {
                deletingItem = null
                scope.launch {
                    val res = globalAnnouncementRepository.deleteAnnouncement(target.id)
                    res.onSuccess {
                        auditRepository.logActivity(
                            actorId = currentUserProfile.id,
                            actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                            actorRole = currentUserProfile.role,
                            action = "DELETE_ANNOUNCEMENT",
                            entityType = "GLOBAL_ANNOUNCEMENT",
                            entityId = target.id,
                            labId = "ALL",
                            details = "Menghapus pengumuman: ${target.title}"
                        )
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AnnouncementFormDialog(
    initial: GlobalAnnouncement?,
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (GlobalAnnouncement) -> Unit
) {
    val lang = LocalAppLanguage.current
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var message by remember(initial) { mutableStateOf(initial?.message.orEmpty()) }
    var priority by remember(initial) { mutableStateOf(initial?.priorityEnum ?: AnnouncementPriority.INFO) }
    var targetScope by remember(initial) { mutableStateOf(initial?.scopeEnum ?: AnnouncementScope.ALL) }
    var targetId by remember(initial) { mutableStateOf(initial?.targetId.orEmpty()) }
    var targetLabel by remember(initial) { mutableStateOf(initial?.targetLabel.orEmpty()) }
    var isPinned by remember(initial) { mutableStateOf(initial?.isPinned ?: false) }
    var validDaysText by remember(initial) {
        val remainDays = if (initial != null && initial.expiresAtMs > System.currentTimeMillis()) {
            (((initial.expiresAtMs - System.currentTimeMillis()) / 86_400_000L) + 1L).toString()
        } else ""
        mutableStateOf(remainDays)
    }
    var targetMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (initial == null) localizedText("Buat Pengumuman Global", "Create Global Announcement")
                else localizedText("Edit Pengumuman", "Edit Announcement"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(localizedText("Judul Pengumuman", "Announcement Title")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text(localizedText("Isi Pesan", "Message Content")) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(localizedText("Prioritas", "Priority"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnnouncementPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.labelFor(lang), fontSize = 11.sp) }
                        )
                    }
                }
                Text(localizedText("Target Sasaran", "Target Scope"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnnouncementScope.entries.forEach { s ->
                        FilterChip(
                            selected = targetScope == s,
                            onClick = {
                                targetScope = s
                                if (s == AnnouncementScope.ALL) {
                                    targetId = ""
                                    targetLabel = ""
                                } else if (s == AnnouncementScope.MAJOR && majors.isNotEmpty()) {
                                    targetId = majors.first().code
                                    targetLabel = majors.first().name
                                } else if (s == AnnouncementScope.LAB && labs.isNotEmpty()) {
                                    targetId = labs.first().code
                                    targetLabel = labs.first().name
                                }
                            },
                            label = { Text(s.labelFor(lang), fontSize = 11.sp) }
                        )
                    }
                }
                if (targetScope != AnnouncementScope.ALL) {
                    ExposedDropdownMenuBox(
                        expanded = targetMenuExpanded,
                        onExpandedChange = { targetMenuExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = targetLabel.ifBlank { targetId },
                            onValueChange = {},
                            readOnly = true,
                            label = {
                                Text(if (targetScope == AnnouncementScope.MAJOR) localizedText("Pilih Jurusan", "Select Major") else SimlabStrings.labRoom(lang))
                            },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = targetMenuExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = targetMenuExpanded,
                            onDismissRequest = { targetMenuExpanded = false }
                        ) {
                            if (targetScope == AnnouncementScope.MAJOR) {
                                majors.forEach { major ->
                                    DropdownMenuItem(
                                        text = { Text("${major.code} - ${major.name}") },
                                        onClick = {
                                            targetMenuExpanded = false
                                            targetId = major.code
                                            targetLabel = "${major.code} - ${major.name}"
                                        }
                                    )
                                }
                            } else {
                                labs.forEach { lab ->
                                    DropdownMenuItem(
                                        text = { Text("${lab.code} - ${lab.name}") },
                                        onClick = {
                                            targetMenuExpanded = false
                                            targetId = lab.code
                                            targetLabel = lab.name.ifBlank { lab.code }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (targetId.isBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = localizedText("Pilih sasaran terlebih dahulu.", "Please select a target first."),
                            fontSize = 11.sp,
                            color = Color(0xFFEF4444)
                        )
                    }
                }
                OutlinedTextField(
                    value = validDaysText,
                    onValueChange = { validDaysText = it.filter { c -> c.isDigit() } },
                    label = { Text(localizedText("Masa Aktif (Hari, kosong = permanen)", "Active Days (blank = permanent)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(localizedText("Sematkan di Paling Atas (Pin)", "Pin to Top"), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Switch(checked = isPinned, onCheckedChange = { isPinned = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val days = validDaysText.toLongOrNull() ?: 0L
                    val expiresAtMs = if (days > 0L) System.currentTimeMillis() + days * 86_400_000L else 0L
                    val base = initial ?: GlobalAnnouncement()
                    onSave(
                        base.copy(
                            title = title.trim(),
                            message = message.trim(),
                            priority = priority.code,
                            targetScope = targetScope.code,
                            targetId = targetId,
                            targetLabel = targetLabel,
                            isPinned = isPinned,
                            expiresAtMs = expiresAtMs
                        )
                    )
                },
                enabled = !isSubmitting &&
                    title.isNotBlank() &&
                    message.isNotBlank() &&
                    (targetScope == AnnouncementScope.ALL || targetId.isNotBlank()),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                com.example.ui.components.shared.SimlabButtonContent(
                    isLoading = isSubmitting,
                    indicatorColor = Color.White
                ) {
                    Text(SimlabStrings.save(lang))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}
