package com.example.ui.screens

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
import androidx.compose.runtime.collectAsState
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
import com.example.data.model.AccessRequest
import com.example.data.model.Lab
import com.example.data.model.SchoolMajor
import com.example.data.model.UserInvitation
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.AccessBackendClient
import com.example.data.repository.AuditRepository
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.PushDispatcherConfig
import com.example.data.repository.SystemConfigRepository
import com.example.data.repository.UserRepository
import com.example.ui.components.AccessRequestCard
import com.example.ui.components.ApproveAccessRequestDialog
import com.example.ui.components.AssignMajorAndLabsDialog
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.EditUserDetailsDialog
import com.example.ui.components.InviteUserDialog
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.UserCardItem
import com.example.ui.components.UserInvitationCard
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class UserManagementTab(val label: String) {
    USERS("Pengguna"),
    QUEUE("Antrean"),
    INVITATIONS("Undangan")
}

@Composable
fun UserManagementScreen(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    userRepository: UserRepository,
    auditRepository: AuditRepository,
    majors: List<SchoolMajor> = emptyList(),
    systemConfigRepository: SystemConfigRepository? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val allUsersRaw by userRepository.observeAllUsers().collectAsState(initial = emptyList())
    val invitations by userRepository.observeUserInvitations().collectAsStateWithLifecycle(initialValue = emptyList())
    val accessRequests by userRepository.observeAccessRequests().collectAsStateWithLifecycle(initialValue = emptyList())

    val fallbackUrl = remember { PushDispatcherConfig.resolveWithBuildDefault("") }
    val pushConfig by remember(systemConfigRepository, context) {
        systemConfigRepository?.observePushDispatcherConfig(context)
            ?: flowOf(PushDispatcherConfig(endpointUrl = fallbackUrl))
    }.collectAsStateWithLifecycle(
        initialValue = systemConfigRepository?.getCachedPushDispatcherConfig(context)
            ?: PushDispatcherConfig(endpointUrl = fallbackUrl)
    )
    val vercelBaseUrl = remember(pushConfig) {
        pushConfig.normalizedBaseUrl.ifBlank { PushDispatcherConfig.resolveWithBuildDefault("") }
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
            inv.status != UserInvitation.STATUS_COMPLETED && (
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
            title = "Manajemen Pengguna",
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
                        Text("Undang", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                    text = "Menu ini khusus Creator Web Permanen.",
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
                    label = UserManagementTab.USERS.label,
                    count = allUsers.size,
                    isSelected = selectedTab == UserManagementTab.USERS,
                    onClick = { selectedTab = UserManagementTab.USERS },
                    modifier = Modifier.testTag("tab_users_list")
                )
                ConditionFilterChip(
                    label = UserManagementTab.QUEUE.label,
                    count = accessRequests.size,
                    isSelected = selectedTab == UserManagementTab.QUEUE,
                    onClick = { selectedTab = UserManagementTab.QUEUE },
                    modifier = Modifier.testTag("tab_users_queue")
                )
                ConditionFilterChip(
                    label = UserManagementTab.INVITATIONS.label,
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
                    UserManagementTab.USERS -> "Cari nama, email, jurusan, NIP..."
                    UserManagementTab.QUEUE -> "Cari nama atau email pemohon..."
                    UserManagementTab.INVITATIONS -> "Cari email atau jurusan undangan..."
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
                                    label = "Semua",
                                    count = allUsers.size,
                                    isSelected = selectedRoleFilter == "ALL",
                                    onClick = { selectedRoleFilter = "ALL" }
                                )
                                UserRole.entries.forEach { roleEnum ->
                                    val count = roleCounts[roleEnum.code.lowercase()] ?: 0
                                    ConditionFilterChip(
                                        label = roleEnum.shortName,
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
                                                title = "Pengguna Tidak Ditemukan",
                                                subtitle = if (allUsers.isEmpty()) {
                                                    "Belum ada pengguna aktif."
                                                } else {
                                                    "Tidak ada akun yang cocok."
                                                },
                                                actionLabel = if (searchQuery.isNotBlank() || selectedRoleFilter != "ALL") "Reset Filter" else null,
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
                                            title = "Antrean Persetujuan Kosong",
                                            subtitle = "Akun Google asing yang mencoba masuk tanpa undangan akan muncul di sini dengan batas waktu 24 jam."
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
                                    ) { req, _ ->
                                        AccessRequestCard(
                                            request = req,
                                            nowMs = nowMs,
                                            isProcessing = isProcessingQueueAction,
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
                                            title = "Belum Ada Undangan",
                                            subtitle = "Gunakan tombol Undang di kanan atas untuk mengirim tautan aktivasi ke pengelola lab baru.",
                                            actionLabel = "Undang Pengguna",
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
                                                            "Tautan undangan dikirim ulang ke ${inv.email}.",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    } else {
                                                        inviteActionErrorDetail =
                                                            "Gagal Mengirim Ulang Undangan" to
                                                                (res.exceptionOrNull()?.message ?: "Gagal mengirim ulang tautan")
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
                            "Tautan undangan terkirim ke ${email.trim().lowercase()}!",
                            Toast.LENGTH_LONG
                        ).show()
                        inviteDialogError = null
                        showInviteDialog = false
                        selectedTab = UserManagementTab.INVITATIONS
                    } else {
                        inviteDialogError = res.exceptionOrNull()?.message ?: "Gagal mengirim undangan"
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
                    contentDescription = "Kesalahan pengiriman",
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
                    Text("Tutup")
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
                        Toast.makeText(context, "Akses ${req.email} telah disetujui!", Toast.LENGTH_LONG).show()
                        requestForApproval = null
                    } else {
                        Toast.makeText(
                            context,
                            "Gagal menyetujui: ${res.exceptionOrNull()?.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    requestForRejectConfirm?.let { req ->
        SimlabConfirmDialog(
            title = "Tolak & Hapus Akun?",
            message = "Tolak permintaan '${req.displayName}' (${req.email})? Akun Firebase Auth dan datanya akan langsung dihapus permanen.",
            confirmText = "Ya, Tolak & Hapus",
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
                        Toast.makeText(context, "Permintaan ${target.email} ditolak & dihapus.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Gagal menolak: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { requestForRejectConfirm = null }
        )
    }

    inviteForRevokeConfirm?.let { inv ->
        SimlabConfirmDialog(
            title = "Cabut Undangan?",
            message = "Cabut tautan undangan untuk ${inv.email}? Penerima tidak akan bisa memakai tautan tersebut.",
            confirmText = "Ya, Cabut",
            icon = Icons.Default.Block,
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_revoke_invite",
            onConfirm = {
                val target = inv
                inviteForRevokeConfirm = null
                coroutineScope.launch {
                    isProcessingInviteAction = true
                    val res = userRepository.revokeInvitation(currentUserProfile?.id ?: "", target.id)
                    isProcessingInviteAction = false
                    if (res.isSuccess) {
                        Toast.makeText(context, "Undangan ${target.email} dicabut.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal mencabut", Toast.LENGTH_LONG).show()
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
                        Toast.makeText(context, "Data ${targetUser.name} diperbarui!", Toast.LENGTH_SHORT).show()
                        userForEditDetails = null
                    } else {
                        Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    userForDeleteConfirm?.let { targetUser ->
        var isDeletingUser by remember(targetUser.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!isDeletingUser) userForDeleteConfirm = null },
            title = { Text("Konfirmasi Hapus Pengguna", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Apakah Anda yakin ingin menghapus akun ${targetUser.name} (${targetUser.email}) secara permanen beserta sesi Firebase Auth dan riwayat undangannya?",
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
                                Toast.makeText(context, "Akun ${targetUser.name} telah dihapus permanen", Toast.LENGTH_SHORT).show()
                                userForDeleteConfirm = null
                            } else {
                                userForDeleteConfirm = null
                                inviteActionErrorDetail =
                                    "Gagal Menghapus Akun Permanen" to
                                        (res.exceptionOrNull()?.message ?: "Gagal menghapus akun dari server")
                            }
                        }
                    },
                    enabled = !isDeletingUser,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) { Text(if (isDeletingUser) "Menghapus..." else "Hapus Akun") }
            },
            dismissButton = {
                TextButton(
                    onClick = { userForDeleteConfirm = null },
                    enabled = !isDeletingUser
                ) { Text("Batal") }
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
                        Toast.makeText(context, "Jurusan & lab ${targetUser.name} disimpan!", Toast.LENGTH_SHORT).show()
                        userForLabAssignment = null
                    } else {
                        Toast.makeText(context, "Gagal update: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    pendingRoleChange?.let { (targetUser, newRole) ->
        val nextRoleEnum = UserRole.fromCode(newRole)
        SimlabConfirmDialog(
            title = "Konfirmasi Ubah Role",
            message = "Ubah role '${targetUser.name}' (${targetUser.email}) menjadi ${nextRoleEnum.shortName}?",
            confirmText = "Ya, Ubah Role",
            accentColor = primary,
            confirmButtonTag = "btn_confirm_role_change",
            onConfirm = {
                pendingRoleChange = null
                coroutineScope.launch {
                    val defaultLabs = com.example.domain.MultiMajorScopePolicy.defaultLabCodesForRole(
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
                        Toast.makeText(context, "Role diperbarui ke ${nextRoleEnum.shortName}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal ubah role", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { pendingRoleChange = null }
        )
    }

    pendingBanAction?.let { (targetUser, banned) ->
        SimlabConfirmDialog(
            title = if (banned) "Nonaktifkan Akun Pengguna?" else "Aktifkan Kembali Akun?",
            message = if (banned) {
                "Nonaktifkan akun '${targetUser.name}' (${targetUser.email})?"
            } else {
                "Aktifkan kembali akun '${targetUser.name}' (${targetUser.email})?"
            },
            confirmText = if (banned) "Ya, Nonaktifkan" else "Ya, Aktifkan",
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
                        Toast.makeText(context, if (banned) "Pengguna dinonaktifkan" else "Pengguna diaktifkan", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { pendingBanAction = null }
        )
    }
}
