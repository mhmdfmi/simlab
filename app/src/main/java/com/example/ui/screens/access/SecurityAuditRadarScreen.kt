package com.example.ui.screens.access

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.inventory.AuditLog
import com.example.data.model.access.UserInvitation
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.access.UserRepository
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.SimlabUniformStatGrid
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.shortLabelFor
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.ui.screens.governance.CreatorOnlyAccessGuard

private enum class SecurityRadarFilter {
    ALL_HIGH_RISK,
    AUTH_AND_USERS,
    DATA_GOVERNANCE,
    DELETIONS
}

@Composable
fun SecurityAuditRadarScreen(
    currentUserProfile: UserProfile?,
    userRepository: UserRepository,
    auditRepository: AuditRepository
) {
    val lang = LocalAppLanguage.current

    if (currentUserProfile?.isPermanentCreatorWeb != true) {
        CreatorOnlyAccessGuard()
        return
    }

    val allUsers by userRepository.observeAllUsers().collectAsStateWithLifecycle(initialValue = emptyList())
    val invitations by userRepository.observeUserInvitations().collectAsStateWithLifecycle(initialValue = emptyList())
    val accessRequests by userRepository.observeAccessRequests().collectAsStateWithLifecycle(initialValue = emptyList())
    val allLogs by auditRepository.observeAuditLogs(labIdFilter = "ALL").collectAsStateWithLifecycle(initialValue = emptyList())

    var filterMode by remember { mutableStateOf(SecurityRadarFilter.ALL_HIGH_RISK) }
    var searchQuery by remember { mutableStateOf("") }

    val nowMs = System.currentTimeMillis()
    val weekAgoMs = nowMs - 7L * 86_400_000L

    val bannedUsers = remember(allUsers) { allUsers.filter { it.banned } }
    val activeInvites = remember(invitations) { invitations.filter { it.status == UserInvitation.STATUS_INVITED } }
    val expiredInvites = remember(activeInvites) { activeInvites.filter { it.isExpired(nowMs) } }

    val highRiskLogs = remember(allLogs) {
        allLogs.filter { log ->
            val act = log.action.uppercase()
            val ent = log.entityType.uppercase()
            act.contains("DELETE") ||
                act.contains("BAN") ||
                act.contains("ROLE") ||
                act.contains("APPROVE_ACCESS") ||
                act.contains("REJECT_ACCESS") ||
                act.contains("RESTORE") ||
                act.contains("IMPORT") ||
                act.contains("HEALTH") ||
                act.contains("CLEAR_DUMMY") ||
                act.contains("REVOKE") ||
                act.contains("INVITE") ||
                act.contains("PUSH") ||
                ent in setOf("USER", "AUTH", "SYSTEM_CONFIG", "SYSTEM_BACKUP", "SYSTEM_HEALTH")
        }
    }

    val recent7dCritical = remember(highRiskLogs) {
        highRiskLogs.count { (it.createdAt?.toDate()?.time ?: 0L) >= weekAgoMs }
    }

    val filteredLogs = remember(highRiskLogs, filterMode, searchQuery) {
        val q = searchQuery.trim()
        highRiskLogs.filter { log ->
            val act = log.action.uppercase()
            val ent = log.entityType.uppercase()
            val matchesFilter = when (filterMode) {
                SecurityRadarFilter.ALL_HIGH_RISK -> true
                SecurityRadarFilter.AUTH_AND_USERS -> ent in setOf("USER", "AUTH") || act.contains("ROLE") || act.contains("BAN") || act.contains("INVITE") || act.contains("ACCESS")
                SecurityRadarFilter.DATA_GOVERNANCE -> ent in setOf("SYSTEM_CONFIG", "SYSTEM_BACKUP", "SYSTEM_HEALTH", "GLOBAL_ANNOUNCEMENT") || act.contains("IMPORT") || act.contains("RESTORE") || act.contains("HEALTH")
                SecurityRadarFilter.DELETIONS -> act.contains("DELETE") || act.contains("CLEAR") || act.contains("REVOKE")
            }
            val matchesQ = q.isBlank() ||
                log.actorName.contains(q, ignoreCase = true) ||
                log.action.contains(q, ignoreCase = true) ||
                log.details.contains(q, ignoreCase = true)
            matchesFilter && matchesQ
        }
    }

    val dateFormatter = remember(lang) {
        val locale = if (lang == com.example.data.repository.shared.AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
        SimpleDateFormat("dd MMM yyyy, HH:mm", locale)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            SimlabPageHeader(
                title = SimlabStrings.securityAuditRadar(lang),
                subtitle = localizedText(
                    "Pemantauan antrean akses, undangan aktif, akun terblokir, dan log perubahan sensitif.",
                    "Live security overview for access requests, active invites, suspended accounts, and sensitive audit trails."
                ),
                leadingIcon = Icons.Default.Shield,
                trailingContent = {
                    SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
                }
            )
        }

        item(key = "stats") {
            SimlabUniformStatGrid(
                stats = listOf(
                    SimlabMiniStatItem(
                        title = localizedText("Antrean Akses", "Pending Access"),
                        value = accessRequests.size.toString(),
                        subtitle = localizedText("Menunggu ACC", "Awaiting approval"),
                        icon = Icons.Default.HourglassTop,
                        accentColor = Color(0xFFD97706)
                    ),
                    SimlabMiniStatItem(
                        title = localizedText("Undangan Aktif", "Active Invites"),
                        value = activeInvites.size.toString(),
                        subtitle = "${expiredInvites.size} ${localizedText("kedaluwarsa", "expired")}",
                        icon = Icons.Default.MailOutline,
                        accentColor = Color(0xFF0284C7)
                    ),
                    SimlabMiniStatItem(
                        title = localizedText("Akun Terblokir", "Banned Accounts"),
                        value = bannedUsers.size.toString(),
                        subtitle = "${allUsers.size} ${localizedText("total akun", "total accounts")}",
                        icon = Icons.Default.Block,
                        accentColor = Color(0xFFDC2626)
                    ),
                    SimlabMiniStatItem(
                        title = localizedText("Aksi Sensitif 7H", "7d Critical Events"),
                        value = recent7dCritical.toString(),
                        subtitle = "${highRiskLogs.size} ${localizedText("total log", "total logs")}",
                        icon = Icons.Default.AdminPanelSettings,
                        accentColor = Color(0xFF7C3AED)
                    )
                )
            )
        }

        if (accessRequests.isNotEmpty()) {
            item(key = "pending_access_box") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x14F59E0B))
                        .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = localizedText("Permintaan Akses Menunggu Persetujuan", "Pending Access Requests"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    accessRequests.take(5).forEach { req ->
                        Text(
                            text = "• ${req.displayName.ifBlank { req.email }} (${req.email})",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (bannedUsers.isNotEmpty()) {
            item(key = "banned_box") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x12EF4444))
                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = localizedText("Daftar Akun Dinonaktifkan", "Suspended Accounts"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEF4444)
                    )
                    bannedUsers.take(5).forEach { user ->
                        Text(
                            text = "• ${user.name.ifBlank { user.email }} (${user.userRole.shortLabelFor(lang)})",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "search_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SimlabSearchFilterBar(
                    query = searchQuery,
                    onQueryChanged = { searchQuery = it },
                    placeholder = localizedText("Cari aktor, aksi keamanan, atau rincian...", "Search actor, security action, or details...")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConditionFilterChip(
                        label = localizedText("Semua Kritis", "All Critical"),
                        count = highRiskLogs.size,
                        isSelected = filterMode == SecurityRadarFilter.ALL_HIGH_RISK,
                        onClick = { filterMode = SecurityRadarFilter.ALL_HIGH_RISK }
                    )
                    ConditionFilterChip(
                        label = localizedText("Akses & Pengguna", "Auth & Users"),
                        count = highRiskLogs.count { it.entityType in setOf("USER", "AUTH") || it.action.contains("ROLE", true) || it.action.contains("BAN", true) },
                        isSelected = filterMode == SecurityRadarFilter.AUTH_AND_USERS,
                        onClick = { filterMode = SecurityRadarFilter.AUTH_AND_USERS }
                    )
                    ConditionFilterChip(
                        label = localizedText("Tata Kelola Data", "Governance"),
                        count = highRiskLogs.count { it.entityType in setOf("SYSTEM_CONFIG", "SYSTEM_BACKUP", "SYSTEM_HEALTH") || it.action.contains("IMPORT", true) },
                        isSelected = filterMode == SecurityRadarFilter.DATA_GOVERNANCE,
                        onClick = { filterMode = SecurityRadarFilter.DATA_GOVERNANCE }
                    )
                    ConditionFilterChip(
                        label = localizedText("Penghapusan", "Deletions"),
                        count = highRiskLogs.count { it.action.contains("DELETE", true) || it.action.contains("CLEAR", true) },
                        isSelected = filterMode == SecurityRadarFilter.DELETIONS,
                        onClick = { filterMode = SecurityRadarFilter.DELETIONS }
                    )
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item(key = "empty_logs") {
                SimlabEmptyState(
                    icon = Icons.Default.Shield,
                    title = localizedText("Belum Ada Jejak Keamanan", "No Security Events Yet"),
                    subtitle = localizedText(
                        "Perubahan peran, pemblokiran, penghapusan, restore, dan konfigurasi sistem tercatat di sini.",
                        "Role updates, account bans, deletions, restores, and system config changes are audited here."
                    )
                )
            }
        } else {
            items(filteredLogs.take(60), key = { it.id.ifBlank { "${it.actorId}_${it.action}_${it.details.hashCode()}" } }) { log ->
                SecurityAuditFeedCard(log = log, dateFormatter = dateFormatter, lang = lang)
            }
        }
    }
}

@Composable
private fun SecurityAuditFeedCard(
    log: AuditLog,
    dateFormatter: SimpleDateFormat,
    lang: AppLanguage
) {
    val actUpper = log.action.uppercase()
    val variant = when {
        actUpper.contains("DELETE") || actUpper.contains("BAN") || actUpper.contains("REJECT") || actUpper.contains("CLEAR") -> BadgeVariant.DANGER
        actUpper.contains("RESTORE") || actUpper.contains("IMPORT") || actUpper.contains("ROLE") -> BadgeVariant.WARNING
        else -> BadgeVariant.PURPLE
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = log.action,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary
            )
            SimlabStatusBadge(text = log.entityType.ifBlank { "SYSTEM" }, variant = variant)
        }
        Text(
            text = log.details,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 16.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val roleLabel = if (log.actorRole.isBlank()) "-" else UserRole.fromCode(log.actorRole).shortLabelFor(lang)
            Text(
                text = "${log.actorName.ifBlank { "-" }} ($roleLabel)",
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = log.createdAt?.toDate()?.let { dateFormatter.format(it) } ?: "-",
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
