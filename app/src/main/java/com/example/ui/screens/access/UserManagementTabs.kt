package com.example.ui.screens.access

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.access.AccessRequest
import com.example.data.model.access.UserInvitation
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.model.shared.Lab
import com.example.data.repository.shared.AppLanguage
import com.example.ui.components.access.AccessRequestCard
import com.example.ui.components.access.UserCardItem
import com.example.ui.components.access.UserInvitationCard
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.shortLabelFor

internal enum class UserManagementTab {
    USERS,
    QUEUE,
    INVITATIONS;

    fun labelFor(lang: AppLanguage): String = when (this) {
        USERS -> SimlabStrings.pick(lang, "Pengguna", "Users")
        QUEUE -> SimlabStrings.pick(lang, "Antrean", "Queue")
        INVITATIONS -> SimlabStrings.pick(lang, "Undangan", "Invitations")
    }
}

@Composable
internal fun UsersTabContent(
    lang: AppLanguage,
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    allUsers: List<UserProfile>,
    filteredUsers: List<UserProfile>,
    roleCounts: Map<String, Int>,
    searchQuery: String,
    selectedRoleFilter: String,
    onRoleFilterChange: (String) -> Unit,
    onResetFilters: () -> Unit,
    onRoleChange: (UserProfile, String) -> Unit,
    onOpenLabAssignment: (UserProfile) -> Unit,
    onEditDetails: (UserProfile) -> Unit,
    onDelete: (UserProfile) -> Unit,
    onToggleBan: (UserProfile, Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConditionFilterChip(
                label = SimlabStrings.all(lang),
                count = allUsers.size,
                isSelected = selectedRoleFilter == "ALL",
                onClick = { onRoleFilterChange("ALL") }
            )
            UserRole.entries.forEach { roleEnum ->
                val count = roleCounts[roleEnum.code.lowercase()] ?: 0
                ConditionFilterChip(
                    label = roleEnum.shortLabelFor(lang),
                    count = count,
                    isSelected = selectedRoleFilter == roleEnum.code,
                    onClick = { onRoleFilterChange(roleEnum.code) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
            val isCompact = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredUsers.isEmpty()) {
                    item(key = "users_empty") {
                        SimlabEmptyState(
                            icon = Icons.Default.PersonSearch,
                            title = SimlabStrings.pick(lang, "Pengguna Tidak Ditemukan", "Users Not Found"),
                            subtitle = if (allUsers.isEmpty()) {
                                SimlabStrings.pick(lang, "Belum ada pengguna aktif.", "No active users yet.")
                            } else {
                                SimlabStrings.pick(lang, "Tidak ada akun yang cocok.", "No matching accounts.")
                            },
                            actionLabel = if (searchQuery.isNotBlank() || selectedRoleFilter != "ALL") {
                                SimlabStrings.pick(lang, "Reset Filter", "Reset Filter")
                            } else null,
                            onActionClick = onResetFilters
                        )
                    }
                } else {
                    simlabAdaptiveGridRows(
                        items = filteredUsers,
                        columns = columns,
                        isCompact = isCompact,
                        keyPrefix = "users",
                        keySelector = { it.id },
                        contentType = "user_card"
                    ) { user, cardCompact ->
                        UserCardItem(
                            user = user,
                            currentUser = currentUserProfile,
                            labs = labs,
                            isCompact = cardCompact,
                            onRoleChange = { newRole ->
                                if (!newRole.equals(user.role, ignoreCase = true)) {
                                    onRoleChange(user, newRole)
                                }
                            },
                            onOpenLabAssignment = { onOpenLabAssignment(user) },
                            onEditDetails = { onEditDetails(user) },
                            onDelete = { onDelete(user) },
                            onToggleBan = { banned -> onToggleBan(user, banned) }
                        )
                    }
                }
                item(key = "users_bottom_spacer") { Spacer(modifier = Modifier.height(60.dp)) }
            }
        }
    }
}

@Composable
internal fun QueueTabContent(
    lang: AppLanguage,
    filteredRequests: List<AccessRequest>,
    nowMs: Long,
    isProcessingQueueAction: Boolean,
    onApprove: (AccessRequest) -> Unit,
    onReject: (AccessRequest) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
        val isCompact = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredRequests.isEmpty()) {
                item(key = "queue_empty") {
                    SimlabEmptyState(
                        icon = Icons.Default.HourglassEmpty,
                        title = SimlabStrings.pick(lang, "Antrean Persetujuan Kosong", "Approval Queue Empty"),
                        subtitle = SimlabStrings.pick(
                            lang,
                            "Akun Google asing yang mencoba masuk tanpa undangan akan muncul di sini dengan batas waktu 24 jam.",
                            "Uninvited Google accounts attempting to sign in will appear here with a 24-hour window."
                        )
                    )
                }
            } else {
                simlabAdaptiveGridRows(
                    items = filteredRequests,
                    columns = columns,
                    isCompact = isCompact,
                    keyPrefix = "queue",
                    keySelector = { it.uid },
                    contentType = "access_request_card"
                ) { req, cardCompact ->
                    AccessRequestCard(
                        request = req,
                        nowMs = nowMs,
                        isProcessing = isProcessingQueueAction,
                        isCompact = cardCompact,
                        onApprove = { onApprove(req) },
                        onReject = { onReject(req) }
                    )
                }
            }
            item(key = "queue_bottom_spacer") { Spacer(modifier = Modifier.height(60.dp)) }
        }
    }
}

@Composable
internal fun InvitationsTabContent(
    lang: AppLanguage,
    labs: List<Lab>,
    filteredInvitations: List<UserInvitation>,
    isProcessingInviteAction: Boolean,
    onOpenInviteDialog: () -> Unit,
    onResend: (UserInvitation) -> Unit,
    onRevoke: (UserInvitation) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
        val isCompact = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredInvitations.isEmpty()) {
                item(key = "invitations_empty") {
                    SimlabEmptyState(
                        icon = Icons.Default.MarkEmailRead,
                        title = SimlabStrings.pick(lang, "Belum Ada Undangan", "No Invitations Yet"),
                        subtitle = SimlabStrings.pick(
                            lang,
                            "Gunakan tombol Undang di kanan atas untuk mengirim tautan aktivasi ke pengelola lab baru.",
                            "Use the Invite button in the top right to send an activation link to new lab staff."
                        ),
                        actionLabel = SimlabStrings.pick(lang, "Undang Pengguna", "Invite User"),
                        onActionClick = onOpenInviteDialog
                    )
                }
            } else {
                simlabAdaptiveGridRows(
                    items = filteredInvitations,
                    columns = columns,
                    isCompact = isCompact,
                    keyPrefix = "invitations",
                    keySelector = { it.id },
                    contentType = "invitation_card"
                ) { inv, _ ->
                    UserInvitationCard(
                        invitation = inv,
                        labs = labs,
                        isProcessing = isProcessingInviteAction,
                        onResend = { onResend(inv) },
                        onRevoke = { onRevoke(inv) }
                    )
                }
            }
            item(key = "invitations_bottom_spacer") { Spacer(modifier = Modifier.height(60.dp)) }
        }
    }
}
