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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.data.model.access.UserInvitation
import com.example.data.model.access.UserProfile
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.repository.access.AccessBackendClient
import com.example.data.repository.access.UserRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.shared.FirestoreProvider
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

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
                    UserManagementTab.USERS -> UsersTabContent(
                        lang = lang,
                        currentUserProfile = currentUserProfile,
                        labs = labs,
                        allUsers = allUsers,
                        filteredUsers = filteredUsers,
                        roleCounts = roleCounts,
                        searchQuery = searchQuery,
                        selectedRoleFilter = selectedRoleFilter,
                        onRoleFilterChange = { selectedRoleFilter = it },
                        onResetFilters = {
                            searchQuery = ""
                            selectedRoleFilter = "ALL"
                        },
                        onRoleChange = { user, newRole -> pendingRoleChange = user to newRole },
                        onOpenLabAssignment = { userForLabAssignment = it },
                        onEditDetails = { userForEditDetails = it },
                        onDelete = { userForDeleteConfirm = it },
                        onToggleBan = { user, banned -> pendingBanAction = user to banned }
                    )

                    UserManagementTab.QUEUE -> QueueTabContent(
                        lang = lang,
                        filteredRequests = filteredRequests,
                        nowMs = nowMs,
                        isProcessingQueueAction = isProcessingQueueAction,
                        onApprove = { requestForApproval = it },
                        onReject = { requestForRejectConfirm = it }
                    )

                    UserManagementTab.INVITATIONS -> InvitationsTabContent(
                        lang = lang,
                        labs = labs,
                        filteredInvitations = filteredInvitations,
                        isProcessingInviteAction = isProcessingInviteAction,
                        onOpenInviteDialog = {
                            inviteDialogError = null
                            showInviteDialog = true
                        },
                        onResend = { inv ->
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
                        onRevoke = { inviteForRevokeConfirm = it }
                    )
                }
            }
        }
    }

    UserManagementDialogsHost(
        context = context,
        lang = lang,
        coroutineScope = coroutineScope,
        currentUserProfile = currentUserProfile,
        labs = labs,
        majors = majors,
        vercelBaseUrl = vercelBaseUrl,
        userRepository = userRepository,
        auditRepository = auditRepository,
        assignmentService = assignmentService,
        showInviteDialog = showInviteDialog,
        isSubmittingInvite = isSubmittingInvite,
        inviteDialogError = inviteDialogError,
        inviteActionErrorDetail = inviteActionErrorDetail,
        isProcessingQueueAction = isProcessingQueueAction,
        requestForApproval = requestForApproval,
        requestForRejectConfirm = requestForRejectConfirm,
        inviteForRevokeConfirm = inviteForRevokeConfirm,
        userForEditDetails = userForEditDetails,
        userForDeleteConfirm = userForDeleteConfirm,
        userForLabAssignment = userForLabAssignment,
        pendingRoleChange = pendingRoleChange,
        pendingBanAction = pendingBanAction,
        onSetSubmittingInvite = { isSubmittingInvite = it },
        onSetInviteDialogError = { inviteDialogError = it },
        onCloseInviteDialog = { switchToInvitations ->
            showInviteDialog = false
            if (switchToInvitations) selectedTab = UserManagementTab.INVITATIONS
        },
        onSetInviteActionErrorDetail = { inviteActionErrorDetail = it },
        onSetProcessingQueueAction = { isProcessingQueueAction = it },
        onSetProcessingInviteAction = { isProcessingInviteAction = it },
        onClearRequestForApproval = { requestForApproval = null },
        onClearRequestForReject = { requestForRejectConfirm = null },
        onClearInviteForRevoke = { inviteForRevokeConfirm = null },
        onClearUserForEditDetails = { userForEditDetails = null },
        onClearUserForDeleteConfirm = { userForDeleteConfirm = null },
        onClearUserForLabAssignment = { userForLabAssignment = null },
        onClearPendingRoleChange = { pendingRoleChange = null },
        onClearPendingBanAction = { pendingBanAction = null }
    )
}
