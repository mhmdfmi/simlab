package com.example.ui.screens.access

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.application.MultiMajorUserAssignmentService
import com.example.data.model.access.AccessRequest
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserInvitation
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.access.AccessBackendClient
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.access.UserRepository
import com.example.ui.components.access.AccessRequestCard
import com.example.ui.components.access.ApproveAccessRequestDialog
import com.example.ui.components.access.AssignMajorAndLabsDialog
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.access.EditUserDetailsDialog
import com.example.ui.components.access.InviteUserDialog
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.components.access.UserCardItem
import com.example.ui.components.access.UserInvitationCard
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.shortLabelFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class UserManagementTab {
    USERS,
    QUEUE,
    INVITATIONS;

    fun labelFor(lang: com.example.data.repository.shared.AppLanguage): String = when (this) {
        USERS -> SimlabStrings.pick(lang, "Pengguna", "Users")
        QUEUE -> SimlabStrings.pick(lang, "Antrean", "Queue")
        INVITATIONS -> SimlabStrings.pick(lang, "Undangan", "Invitations")
    }
}

@Composable
fun UserManagementScreen(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    userRepository: UserRepository,
    auditRepository: AuditRepository,
    majors: List<SchoolMajor> = emptyList(),
    systemConfigRepository: SystemConfigRepository? = null,
    sharedInvitations: List<UserInvitation>? = null,
    sharedVercelBaseUrl: String? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val allUsersRaw by userRepository.observeAllUsers().collectAsStateWithLifecycle(initialValue = emptyList())
    val invitations by remember(userRepository, sharedInvitations) {
        if (sharedInvitations != null) flowOf(sharedInvitations) else userRepository.observeUserInvitations()
    }.collectAsStateWithLifecycle(initialValue = sharedInvitations ?: emptyList())
    val accessRequests by userRepository.observeAccessRequests().collectAsStateWithLifecycle(initialValue = emptyList())

    val fallbackUrl = remember { PushDispatcherConfig.resolveWithBuildDefault("") }
    val pushConfig by remember(systemConfigRepository, context) {
        systemConfigRepository?.observePushDispatcherConfig(context)
            ?: flowOf(PushDispatcherConfig(endpointUrl = fallbackUrl))
    }.collectAsStateWithLifecycle(
        initialValue = systemConfigRepository?.getCachedPushDispatcherConfig(context)
            ?: PushDispatcherConfig(endpointUrl = fallbackUrl)
    )
    val vercelBaseUrl = remember(pushConfig, sharedVercelBaseUrl) {
        sharedVercelBaseUrl ?: pushConfig.normalizedBaseUrl.ifBlank { PushDispatcherConfig.resolveWithBuildDefault("") }
    }

    val assignmentService = remember(userRepository, auditRepository) {
        MultiMajorUserAssignmentService(userRepository, auditRepository)
    }

    var selectedTab by remember { mutableStateOf(UserManagementTab.USERS) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedRoleFilter by remember { mutableStateOf("ALL") }

    var showInviteDialog by remember { mutableStateOf(false) }
    var isSubmittingInvite by remember { mutableStateOf(false) }
    var inviteDialogError by remember { mutableStateOf<String?>(null) }
    var inviteActionErrorDetail by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isProcessingQueueAction by remember { mutableStateOf(false) }
    var isProcessingInviteAction by remember { mutableStateOf(false) }
    var requestForApproval by remember { mutableStateOf<AccessRequest?>(null) }
    var requestForRejectConfirm by remember { mutableStateOf<AccessRequest?>(null) }
    var inviteForRevokeConfirm by remember { mutableStateOf<UserInvitation?>(null) }

    var userForLabAssignment by remember { mutableStateOf<UserProfile?>(null) }
    var userForEditDetails by remember { mutableStateOf<UserProfile?>(null) }
    var userForDeleteConfirm by remember { mutableStateOf<UserProfile?>(null) }
    var pendingRoleChange by remember { mutableStateOf<Pair<UserProfile, String>?>(null) }
    var pendingBanAction by remember { mutableStateOf<Pair<UserProfile, Boolean>?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val isCreator = currentUserProfile?.canManageUsers == true

    // Hanya tampilkan pengguna non-antrean pada tab Pengguna (pengguna antrean ada di tab Antrean)
    val allUsers = remember(allUsersRaw) {
        allUsersRaw.filter { !it.isPendingApproval && !it.isRejected }
    }
    val pendingInviteCount = remember(invitations) {
        invitations.count { it.status == UserInvitation.STATUS_INVITED && !it.isExpired() }
    }

    LaunchedEffect(selectedTab, isCreator) {
        if (selectedTab == UserManagementTab.QUEUE && isCreator) {
            AccessBackendClient.cleanupExpiredRequests(context, FirestoreProvider.getFirestore(context))
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == UserManagementTab.QUEUE) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(30_000L)
            }
        }
    }

    val roleCounts = remember(allUsers) {
        allUsers.groupingBy { it.role.lowercase() }.eachCount()
    }

    val filteredUsers = remember(allUsers, searchQuery, selectedRoleFilter) {
        allUsers.filter { user ->
            val matchesQuery = searchQuery.isBlank() ||
                user.name.contains(searchQuery, ignoreCase = true) ||
                user.email.contains(searchQuery, ignoreCase = true) ||
                user.assignedMajorCode.contains(searchQuery, ignoreCase = true) ||
                user.position.contains(searchQuery, ignoreCase = true) ||
                user.nipNim.contains(searchQuery, ignoreCase = true) ||
                user.username.contains(searchQuery, ignoreCase = true)
            val matchesRole = selectedRoleFilter == "ALL" || user.role.equals(selectedRoleFilter, ignoreCase = true)
            matchesQuery && matchesRole
        }
    }

    val filteredRequests = remember(accessRequests, searchQuery) {
        accessRequests.filter { req ->
            searchQuery.isBlank() ||
                req.displayName.contains(searchQuery, ignoreCase = true) ||
                req.email.contains(searchQuery, ignoreCase = true)
        }
    }

    val filteredInvitations = remember(invitations, searchQuery) {
        invitations.filter { inv ->
            inv.status != UserInvitation.STATUS_COMPLETED &&
                inv.status != UserInvitation.STATUS_REVOKED && (
                searchQuery.isBlank() ||
                    inv.email.contains(searchQuery, ignoreCase = true) ||
                    inv.assignedMajorCode.contains(searchQuery, ignoreCase = true) ||
                    inv.positionHint.contains(searchQuery, ignoreCase = true)
                )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        SimlabPageHeader(
            title = SimlabStrings.pick(lang, "Manajemen Pengguna", "User Management"),
            leadingIcon = Icons.Default.AdminPanelSettings,
            trailingContent = if (isCreator) {
                {
                    Button(
                        onClick = {
                            inviteDialogError = null
                            showInviteDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_open_invite_dialog")
                    ) {
                        Icon(Icons.Default.Mail, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(SimlabStrings.pick(lang, "Undang", "Invite"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                null
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (!isCreator) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x20EF4444))
                    .border(1.dp, Color(0x40EF4444), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Menu ini khusus Creator Web Permanen.",
                        "This menu is reserved for Permanent Creator Web."
                    ),
                    color = Color(0xFFEF4444),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip(
                    label = UserManagementTab.USERS.labelFor(lang),
                    count = allUsers.size,
                    isSelected = selectedTab == UserManagementTab.USERS,
                    onClick = { selectedTab = UserManagementTab.USERS },
                    modifier = Modifier.testTag("tab_users_list")
                )
                ConditionFilterChip(
                    label = UserManagementTab.QUEUE.labelFor(lang),
                    count = accessRequests.size,
                    isSelected = selectedTab == UserManagementTab.QUEUE,
                    onClick = { selectedTab = UserManagementTab.QUEUE },
                    modifier = Modifier.testTag("tab_users_queue")
                )
                ConditionFilterChip(
                    label = UserManagementTab.INVITATIONS.labelFor(lang),
                    count = pendingInviteCount,
                    isSelected = selectedTab == UserManagementTab.INVITATIONS,
                    onClick = { selectedTab = UserManagementTab.INVITATIONS },
                    modifier = Modifier.testTag("tab_users_invitations")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = when (selectedTab) {
                    UserManagementTab.USERS -> SimlabStrings.pick(lang, "Cari nama, email, jurusan, NIP...", "Search name, email, major, ID...")
                    UserManagementTab.QUEUE -> SimlabStrings.pick(lang, "Cari nama atau email pemohon...", "Search applicant name or email...")
                    UserManagementTab.INVITATIONS -> SimlabStrings.pick(lang, "Cari email atau jurusan undangan...", "Search invited email or major...")
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                modifier = Modifier.weight(1f),
                label = "user_management_tab"
            ) { tab ->
                when (tab) {
                    UserManagementTab.USERS -> {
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
                                    onClick = { selectedRoleFilter = "ALL" }
                                )
                                UserRole.entries.forEach { roleEnum ->
                                    val count = roleCounts[roleEnum.code.lowercase()] ?: 0
                                    ConditionFilterChip(
                                        label = roleEnum.shortLabelFor(lang),
                                        count = count,
                                        isSelected = selectedRoleFilter == roleEnum.code,
                                        onClick = { selectedRoleFilter = roleEnum.code }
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
                                                onActionClick = {
                                                    searchQuery = ""
                                                    selectedRoleFilter = "ALL"
                                                }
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
                                                        pendingRoleChange = user to newRole
                                                    }
                                                },
                                                onOpenLabAssignment = { userForLabAssignment = user },
                                                onEditDetails = { userForEditDetails = user },
                                                onDelete = { userForDeleteConfirm = user },
                                                onToggleBan = { banned -> pendingBanAction = user to banned }
                                            )
                                        }
                                    }
                                    item(key = "users_bottom_spacer") { Spacer(modifier = Modifier.height(60.dp)) }
                                }
                            }
                        }
                    }

                    UserManagementTab.QUEUE -> {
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
                                            onApprove = { requestForApproval = req },
                                            onReject = { requestForRejectConfirm = req }
                                        )
                                    }
                                }
                                item(key = "queue_bottom_spacer") { Spacer(modifier = Modifier.height(60.dp)) }
                            }
                        }
                    }

                    UserManagementTab.INVITATIONS -> {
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
                                            onActionClick = {
                                                inviteDialogError = null
                                                showInviteDialog = true
                                            }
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
                                            onResend = {
                                                coroutineScope.launch {
                                                    isProcessingInviteAction = true
                                                    val res = userRepository.resendInvitationLink(
                                                        operatorUserId = currentUserProfile?.id ?: "",
                                                        invitation = inv
                                                    )
                                                    isProcessingInviteAction = false
                                                    if (res.isSuccess) {
                                                        Toast.makeText(
                                                            context,
                                                            SimlabStrings.pick(
                                                                lang,
                                                                "Tautan undangan dikirim ulang ke ${inv.email}.",
                                                                "Invitation link resent to ${inv.email}."
                                                            ),
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    } else {
                                                        inviteActionErrorDetail =
                                                            SimlabStrings.pick(lang, "Gagal Mengirim Ulang Undangan", "Failed to Resend Invitation") to
                                                                SimlabStrings.localizeMessage(
                                                                    res.exceptionOrNull()?.message,
                                                                    lang,
                                                                    "Gagal mengirim ulang tautan",
                                                                    "Failed to resend link"
                                                                )
                                                    }
                                                }
                                            },
                                            onRevoke = { inviteForRevokeConfirm = inv }
                                        )
                                    }
                                }
                                item(key = "invitations_bottom_spacer") { Spacer(modifier = Modifier.height(60.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInviteDialog) {
        InviteUserDialog(
            labs = labs,
            majors = majors,
            vercelBaseUrl = vercelBaseUrl,
            isSubmitting = isSubmittingInvite,
            errorMessage = inviteDialogError,
            onDismiss = {
                if (!isSubmittingInvite) {
                    inviteDialogError = null
                    showInviteDialog = false
                }
            },
            onSubmit = { email, role, majorId, majorCode, assignedLabs, positionHint ->
                coroutineScope.launch {
                    inviteDialogError = null
                    isSubmittingInvite = true
                    val res = userRepository.createInvitationAndSendLink(
                        email = email,
                        role = role,
                        assignedMajorId = majorId,
                        assignedMajorCode = majorCode,
                        assignedLabIds = assignedLabs,
                        positionHint = positionHint,
                        operatorUserId = currentUserProfile?.id ?: "",
                        operatorName = currentUserProfile?.name ?: "Creator Web",
                        vercelBaseUrl = vercelBaseUrl,
                        sendEmailViaFirebase = true
                    )
                    isSubmittingInvite = false
                    if (res.isSuccess) {
                        val inv = res.getOrNull()
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "INVITE_USER",
                            entityType = "USER_INVITATION",
                            entityId = inv?.id ?: email.trim().lowercase(),
                            labId = "GLOBAL",
                            majorId = majorId,
                            majorCode = majorCode,
                            details = "Mengirim undangan Firebase Auth ke ${email.trim().lowercase()} sebagai $role • Jurusan $majorCode"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Tautan undangan terkirim ke ${email.trim().lowercase()}!",
                                "Invitation link sent to ${email.trim().lowercase()}!"
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                        inviteDialogError = null
                        showInviteDialog = false
                        selectedTab = UserManagementTab.INVITATIONS
                    } else {
                        inviteDialogError = SimlabStrings.localizeMessage(
                            res.exceptionOrNull()?.message,
                            lang,
                            "Gagal mengirim undangan",
                            "Failed to send invitation"
                        )
                    }
                }
            }
        )
    }

    inviteActionErrorDetail?.let { (errorTitle, errorBody) ->
        AlertDialog(
            onDismissRequest = { inviteActionErrorDetail = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = SimlabStrings.pick(lang, "Kesalahan pengiriman", "Delivery error"),
                    tint = Color(0xFFDC2626)
                )
            },
            title = { Text(errorTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    SelectionContainer {
                        Text(
                            text = errorBody,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("dialog_invite_error_detail")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { inviteActionErrorDetail = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_close_invite_error_detail")
                ) {
                    Text(SimlabStrings.close(lang))
                }
            }
        )
    }

    requestForApproval?.let { req ->
        ApproveAccessRequestDialog(
            request = req,
            labs = labs,
            majors = majors,
            isSubmitting = isProcessingQueueAction,
            onDismiss = { if (!isProcessingQueueAction) requestForApproval = null },
            onConfirm = { role, majorId, majorCode, assignedLabs ->
                coroutineScope.launch {
                    isProcessingQueueAction = true
                    val res = AccessBackendClient.approveAccessRequest(
                        context = context,
                        db = FirestoreProvider.getFirestore(context),
                        targetUid = req.uid,
                        role = role,
                        majorId = majorId,
                        majorCode = majorCode,
                        assignedLabIds = assignedLabs
                    )
                    isProcessingQueueAction = false
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "APPROVE_ACCESS_REQUEST",
                            entityType = "ACCESS_REQUEST",
                            entityId = req.uid,
                            labId = "GLOBAL",
                            majorId = majorId,
                            majorCode = majorCode,
                            details = "Menyetujui akses ${req.email} sebagai $role • Jurusan $majorCode"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Akses ${req.email} telah disetujui!", "Access for ${req.email} approved!"),
                            Toast.LENGTH_LONG
                        ).show()
                        requestForApproval = null
                    } else {
                        val msg = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal menyetujui: $msg", "Failed to approve: $msg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    requestForRejectConfirm?.let { req ->
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Tolak & Hapus Akun?", "Reject & Delete Account?"),
            message = SimlabStrings.pick(
                lang,
                "Tolak permintaan '${req.displayName}' (${req.email})? Akun Firebase Auth dan datanya akan langsung dihapus permanen.",
                "Reject request from '${req.displayName}' (${req.email})? Their Firebase Auth account and data will be permanently deleted."
            ),
            confirmText = SimlabStrings.pick(lang, "Ya, Tolak & Hapus", "Yes, Reject & Delete"),
            icon = Icons.Default.Block,
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_reject_request",
            onConfirm = {
                val target = req
                requestForRejectConfirm = null
                coroutineScope.launch {
                    isProcessingQueueAction = true
                    val res = AccessBackendClient.rejectAccessRequest(
                        context = context,
                        db = FirestoreProvider.getFirestore(context),
                        targetUid = target.uid,
                        reason = "Ditolak oleh Creator Web"
                    )
                    isProcessingQueueAction = false
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "REJECT_ACCESS_REQUEST",
                            entityType = "ACCESS_REQUEST",
                            entityId = target.uid,
                            labId = "GLOBAL",
                            details = "Menolak dan menghapus akun antrean ${target.email}"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Permintaan ${target.email} ditolak & dihapus.",
                                "Request from ${target.email} rejected & deleted."
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val msg = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal menolak: $msg", "Failed to reject: $msg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onDismiss = { requestForRejectConfirm = null }
        )
    }

    inviteForRevokeConfirm?.let { inv ->
        val isExpiredTarget = inv.isExpired() || inv.status == UserInvitation.STATUS_EXPIRED
        SimlabConfirmDialog(
            title = if (isExpiredTarget) {
                SimlabStrings.pick(lang, "Hapus Bersih Undangan Kedaluwarsa?", "Clean Up Expired Invitation?")
            } else {
                SimlabStrings.pick(lang, "Cabut Undangan?", "Revoke Invitation?")
            },
            message = if (isExpiredTarget) {
                SimlabStrings.pick(
                    lang,
                    "Hapus bersih undangan kedaluwarsa untuk ${inv.email} beserta akun Firebase Auth dan profil tertunda yang mungkin sudah dibuat?",
                    "Clean up the expired invitation for ${inv.email} along with any Firebase Auth account and pending profile?"
                )
            } else {
                SimlabStrings.pick(
                    lang,
                    "Cabut undangan untuk ${inv.email}? Dokumen undangan, akun Firebase Auth (jika sudah verifikasi email), dan profil tertunda akan dihapus permanen.",
                    "Revoke invitation for ${inv.email}? The invitation, Firebase Auth account (if email was verified), and any pending profile will be permanently deleted."
                )
            },
            confirmText = if (isExpiredTarget) {
                SimlabStrings.pick(lang, "Ya, Hapus Bersih", "Yes, Clean Up")
            } else {
                SimlabStrings.pick(lang, "Ya, Cabut & Hapus", "Yes, Revoke & Delete")
            },
            icon = Icons.Default.Block,
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_revoke_invite",
            onConfirm = {
                val target = inv
                inviteForRevokeConfirm = null
                coroutineScope.launch {
                    val hasBackendUrl = vercelBaseUrl.startsWith("https://", ignoreCase = true)
                    if (!hasBackendUrl) {
                        inviteActionErrorDetail = SimlabStrings.pick(
                            lang,
                            "Gagal Mencabut Undangan",
                            "Failed to Revoke Invitation"
                        ) to SimlabStrings.pick(
                            lang,
                            "URL server Vercel belum dikonfigurasi. Pencabutan dibatalkan agar tidak meninggalkan akun Firebase Auth yatim.",
                            "Vercel backend URL is not configured. Revocation was cancelled to avoid leaving an orphaned Firebase Auth account."
                        )
                        return@launch
                    }
                    isProcessingInviteAction = true
                    val res = AccessBackendClient.revokeInvitation(
                        context = context,
                        db = FirestoreProvider.getFirestore(context),
                        inviteId = target.id,
                        email = target.email
                    )
                    isProcessingInviteAction = false
                    if (res.isSuccess) {
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Undangan & akun terkait ${target.email} dihapus bersih.",
                                "Invitation & related account for ${target.email} permanently removed."
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        inviteActionErrorDetail = SimlabStrings.pick(
                            lang,
                            "Gagal Mencabut Undangan",
                            "Failed to Revoke Invitation"
                        ) to SimlabStrings.localizeMessage(
                            res.exceptionOrNull()?.message,
                            lang,
                            "Server gagal menghapus akun Firebase Auth dan tiket undangan.",
                            "Server failed to delete the Firebase Auth account and invitation."
                        )
                    }
                }
            },
            onDismiss = { inviteForRevokeConfirm = null }
        )
    }

    userForEditDetails?.let { targetUser ->
        EditUserDetailsDialog(
            user = targetUser,
            onDismiss = { userForEditDetails = null },
            onSubmit = { name, phone, position, nipNim, username, address ->
                coroutineScope.launch {
                    val res = userRepository.updateUserDetails(
                        operatorUserId = currentUserProfile?.id ?: "",
                        targetUser = targetUser,
                        name = name,
                        phone = phone,
                        position = position,
                        nipNim = nipNim,
                        username = username,
                        address = address
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "UPDATE_USER_DETAILS",
                            entityType = "USER",
                            entityId = targetUser.id,
                            labId = "GLOBAL",
                            details = "Memperbarui detail pengguna '$name' (${targetUser.email})"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Data ${targetUser.name} diperbarui!", "${targetUser.name}'s profile updated!"),
                            Toast.LENGTH_SHORT
                        ).show()
                        userForEditDetails = null
                    } else {
                        val msg = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal: $msg", "Failed: $msg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    userForDeleteConfirm?.let { targetUser ->
        var isDeletingUser by remember(targetUser.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!isDeletingUser) userForDeleteConfirm = null },
            title = {
                Text(
                    SimlabStrings.pick(lang, "Konfirmasi Hapus Pengguna", "Confirm Delete User"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Apakah Anda yakin ingin menghapus akun ${targetUser.name} (${targetUser.email}) secara permanen beserta sesi Firebase Auth dan riwayat undangannya?",
                        "Are you sure you want to permanently delete ${targetUser.name} (${targetUser.email}) along with their Firebase Auth sessions and invitation history?"
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            isDeletingUser = true
                            val hasBackendUrl = vercelBaseUrl.startsWith("https://", ignoreCase = true)
                            val res = if (hasBackendUrl) {
                                val serverDelete = AccessBackendClient.deleteUserAccount(
                                    context = context,
                                    db = FirestoreProvider.getFirestore(context),
                                    targetUid = targetUser.id
                                )
                                if (serverDelete.isSuccess) {
                                    // Bersihkan sisa lokal/legacy bila ada
                                    runCatching { userRepository.deleteUser(currentUserProfile?.id ?: "", targetUser) }
                                    Result.success(Unit)
                                } else {
                                    serverDelete
                                }
                            } else {
                                userRepository.deleteUser(currentUserProfile?.id ?: "", targetUser)
                            }
                            isDeletingUser = false
                            if (res.isSuccess) {
                                auditRepository.logActivity(
                                    actorId = currentUserProfile?.id ?: "",
                                    actorName = currentUserProfile?.name ?: "Creator Web",
                                    actorRole = currentUserProfile?.role ?: "creator_web",
                                    action = "DELETE_USER",
                                    entityType = "USER",
                                    entityId = targetUser.id,
                                    labId = "GLOBAL",
                                    details = "Menghapus permanen akun '${targetUser.name}' (${targetUser.email})"
                                )
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(
                                        lang,
                                        "Akun ${targetUser.name} telah dihapus permanen",
                                        "Account ${targetUser.name} permanently deleted"
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                                userForDeleteConfirm = null
                            } else {
                                userForDeleteConfirm = null
                                inviteActionErrorDetail =
                                    SimlabStrings.pick(
                                        lang,
                                        "Gagal Menghapus Akun Permanen",
                                        "Failed to Permanently Delete Account"
                                    ) to SimlabStrings.localizeMessage(
                                        res.exceptionOrNull()?.message,
                                        lang,
                                        "Gagal menghapus akun dari server",
                                        "Failed to delete account from server"
                                    )
                            }
                        }
                    },
                    enabled = !isDeletingUser,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(
                        if (isDeletingUser) {
                            SimlabStrings.pick(lang, "Menghapus...", "Deleting...")
                        } else {
                            SimlabStrings.pick(lang, "Hapus Akun", "Delete Account")
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { userForDeleteConfirm = null },
                    enabled = !isDeletingUser
                ) { Text(SimlabStrings.cancel(lang)) }
            }
        )
    }

    userForLabAssignment?.let { targetUser ->
        AssignMajorAndLabsDialog(
            user = targetUser,
            labs = labs,
            majors = majors,
            onDismiss = { userForLabAssignment = null },
            onSubmit = { selectedMajor, updatedAssignedLabs ->
                val operator = currentUserProfile ?: return@AssignMajorAndLabsDialog
                coroutineScope.launch {
                    val res = assignmentService.updateMajorAndLabs(
                        operator = operator,
                        targetUser = targetUser,
                        selectedMajor = selectedMajor,
                        requestedLabCodes = updatedAssignedLabs,
                        allLabs = labs
                    )
                    if (res.isSuccess) {
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Jurusan & Ruang Lab ${targetUser.name} disimpan!",
                                "Major & Lab Rooms for ${targetUser.name} saved!"
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                        userForLabAssignment = null
                    } else {
                        val msg = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal update: $msg", "Update failed: $msg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    pendingRoleChange?.let { (targetUser, newRole) ->
        val nextRoleEnum = UserRole.fromCode(newRole)
        val nextRoleLabel = nextRoleEnum.shortLabelFor(lang)
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Konfirmasi Ubah Role", "Confirm Role Change"),
            message = SimlabStrings.pick(
                lang,
                "Ubah role '${targetUser.name}' (${targetUser.email}) menjadi $nextRoleLabel?",
                "Change role of '${targetUser.name}' (${targetUser.email}) to $nextRoleLabel?"
            ),
            confirmText = SimlabStrings.pick(lang, "Ya, Ubah Role", "Yes, Change Role"),
            accentColor = primary,
            confirmButtonTag = "btn_confirm_role_change",
            onConfirm = {
                pendingRoleChange = null
                coroutineScope.launch {
                    val defaultLabs = com.example.domain.shared.MultiMajorScopePolicy.defaultLabCodesForRole(
                        role = newRole,
                        majorId = targetUser.assignedMajorId,
                        allLabs = labs
                    )
                    val res = userRepository.updateUserRole(
                        operatorUserId = currentUserProfile?.id ?: "",
                        targetUser = targetUser,
                        newRole = newRole,
                        defaultAssignedLabs = defaultLabs
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "UPDATE_USER_ROLE",
                            entityType = "USER",
                            entityId = targetUser.id,
                            labId = "GLOBAL",
                            details = "Mengubah role '${targetUser.name}' menjadi $newRole"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Role diperbarui ke $nextRoleLabel", "Role updated to $nextRoleLabel"),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal ubah role", "Failed to change role"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onDismiss = { pendingRoleChange = null }
        )
    }

    pendingBanAction?.let { (targetUser, banned) ->
        SimlabConfirmDialog(
            title = if (banned) {
                SimlabStrings.pick(lang, "Nonaktifkan Akun Pengguna?", "Deactivate User Account?")
            } else {
                SimlabStrings.pick(lang, "Aktifkan Kembali Akun?", "Reactivate User Account?")
            },
            message = if (banned) {
                SimlabStrings.pick(lang, "Nonaktifkan akun '${targetUser.name}' (${targetUser.email})?", "Deactivate '${targetUser.name}' (${targetUser.email})?")
            } else {
                SimlabStrings.pick(lang, "Aktifkan kembali akun '${targetUser.name}' (${targetUser.email})?", "Reactivate '${targetUser.name}' (${targetUser.email})?")
            },
            confirmText = if (banned) {
                SimlabStrings.pick(lang, "Ya, Nonaktifkan", "Yes, Deactivate")
            } else {
                SimlabStrings.pick(lang, "Ya, Aktifkan", "Yes, Activate")
            },
            icon = if (banned) Icons.Default.Block else Icons.Default.CheckCircle,
            accentColor = if (banned) Color(0xFFDC2626) else Color(0xFF10B981),
            confirmButtonTag = "btn_confirm_ban_toggle",
            onConfirm = {
                pendingBanAction = null
                coroutineScope.launch {
                    val res = userRepository.toggleUserBan(currentUserProfile?.id ?: "", targetUser, banned)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "TOGGLE_USER_BAN",
                            entityType = "USER",
                            entityId = targetUser.id,
                            labId = "GLOBAL",
                            details = "${if (banned) "Menonaktifkan" else "Mengaktifkan"} '${targetUser.name}'"
                        )
                        Toast.makeText(
                            context,
                            if (banned) {
                                SimlabStrings.pick(lang, "Pengguna dinonaktifkan", "User deactivated")
                            } else {
                                SimlabStrings.pick(lang, "Pengguna diaktifkan", "User activated")
                            },
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onDismiss = { pendingBanAction = null }
        )
    }
}
