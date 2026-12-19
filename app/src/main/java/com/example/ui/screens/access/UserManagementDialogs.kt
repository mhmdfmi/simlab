package com.example.ui.screens.access

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.application.MultiMajorUserAssignmentService
import com.example.data.model.access.AccessRequest
import com.example.data.model.access.UserInvitation
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.repository.access.AccessBackendClient
import com.example.data.repository.access.UserRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.FirestoreProvider
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.access.ApproveAccessRequestDialog
import com.example.ui.components.access.AssignMajorAndLabsDialog
import com.example.ui.components.access.EditUserDetailsDialog
import com.example.ui.components.access.InviteUserDialog
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.shortLabelFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun UserManagementDialogsHost(
    context: Context,
    lang: AppLanguage,
    coroutineScope: CoroutineScope,
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    vercelBaseUrl: String,
    userRepository: UserRepository,
    auditRepository: AuditRepository,
    assignmentService: MultiMajorUserAssignmentService,
    showInviteDialog: Boolean,
    isSubmittingInvite: Boolean,
    inviteDialogError: String?,
    inviteActionErrorDetail: Pair<String, String>?,
    isProcessingQueueAction: Boolean,
    requestForApproval: AccessRequest?,
    requestForRejectConfirm: AccessRequest?,
    inviteForRevokeConfirm: UserInvitation?,
    userForEditDetails: UserProfile?,
    userForDeleteConfirm: UserProfile?,
    userForLabAssignment: UserProfile?,
    pendingRoleChange: Pair<UserProfile, String>?,
    pendingBanAction: Pair<UserProfile, Boolean>?,
    onSetSubmittingInvite: (Boolean) -> Unit,
    onSetInviteDialogError: (String?) -> Unit,
    onCloseInviteDialog: (Boolean) -> Unit,
    onSetInviteActionErrorDetail: (Pair<String, String>?) -> Unit,
    onSetProcessingQueueAction: (Boolean) -> Unit,
    onSetProcessingInviteAction: (Boolean) -> Unit,
    onClearRequestForApproval: () -> Unit,
    onClearRequestForReject: () -> Unit,
    onClearInviteForRevoke: () -> Unit,
    onClearUserForEditDetails: () -> Unit,
    onClearUserForDeleteConfirm: () -> Unit,
    onClearUserForLabAssignment: () -> Unit,
    onClearPendingRoleChange: () -> Unit,
    onClearPendingBanAction: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary

    if (showInviteDialog) {
        InviteUserDialog(
            labs = labs,
            majors = majors,
            vercelBaseUrl = vercelBaseUrl,
            isSubmitting = isSubmittingInvite,
            errorMessage = inviteDialogError,
            onDismiss = {
                if (!isSubmittingInvite) {
                    onSetInviteDialogError(null)
                    onCloseInviteDialog(false)
                }
            },
            onSubmit = { email, role, majorId, majorCode, assignedLabs, positionHint ->
                coroutineScope.launch {
                    onSetInviteDialogError(null)
                    onSetSubmittingInvite(true)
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
                    onSetSubmittingInvite(false)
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
                        onSetInviteDialogError(null)
                        onCloseInviteDialog(true)
                    } else {
                        onSetInviteDialogError(
                            SimlabStrings.localizeMessage(
                                res.exceptionOrNull()?.message,
                                lang,
                                "Gagal mengirim undangan",
                                "Failed to send invitation"
                            )
                        )
                    }
                }
            }
        )
    }

    inviteActionErrorDetail?.let { (errorTitle, errorBody) ->
        AlertDialog(
            onDismissRequest = { onSetInviteActionErrorDetail(null) },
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
                    onClick = { onSetInviteActionErrorDetail(null) },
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
            onDismiss = { if (!isProcessingQueueAction) onClearRequestForApproval() },
            onConfirm = { role, majorId, majorCode, assignedLabs ->
                coroutineScope.launch {
                    onSetProcessingQueueAction(true)
                    val res = AccessBackendClient.approveAccessRequest(
                        context = context,
                        db = FirestoreProvider.getFirestore(context),
                        targetUid = req.uid,
                        role = role,
                        majorId = majorId,
                        majorCode = majorCode,
                        assignedLabIds = assignedLabs
                    )
                    onSetProcessingQueueAction(false)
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
                        onClearRequestForApproval()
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
                onClearRequestForReject()
                coroutineScope.launch {
                    onSetProcessingQueueAction(true)
                    val res = AccessBackendClient.rejectAccessRequest(
                        context = context,
                        db = FirestoreProvider.getFirestore(context),
                        targetUid = target.uid,
                        reason = "Ditolak oleh Creator Web"
                    )
                    onSetProcessingQueueAction(false)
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
            onDismiss = onClearRequestForReject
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
                onClearInviteForRevoke()
                coroutineScope.launch {
                    val hasBackendUrl = vercelBaseUrl.startsWith("https://", ignoreCase = true)
                    if (!hasBackendUrl) {
                        onSetInviteActionErrorDetail(
                            SimlabStrings.pick(lang, "Gagal Mencabut Undangan", "Failed to Revoke Invitation") to
                                SimlabStrings.pick(
                                    lang,
                                    "URL server Vercel belum dikonfigurasi. Pencabutan dibatalkan agar tidak meninggalkan akun Firebase Auth yatim.",
                                    "Vercel backend URL is not configured. Revocation was cancelled to avoid leaving an orphaned Firebase Auth account."
                                )
                        )
                        return@launch
                    }
                    onSetProcessingInviteAction(true)
                    val res = AccessBackendClient.revokeInvitation(
                        context = context,
                        db = FirestoreProvider.getFirestore(context),
                        inviteId = target.id,
                        email = target.email
                    )
                    onSetProcessingInviteAction(false)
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
                        onSetInviteActionErrorDetail(
                            SimlabStrings.pick(lang, "Gagal Mencabut Undangan", "Failed to Revoke Invitation") to
                                SimlabStrings.localizeMessage(
                                    res.exceptionOrNull()?.message,
                                    lang,
                                    "Server gagal menghapus akun Firebase Auth dan tiket undangan.",
                                    "Server failed to delete the Firebase Auth account and invitation."
                                )
                        )
                    }
                }
            },
            onDismiss = onClearInviteForRevoke
        )
    }

    userForEditDetails?.let { targetUser ->
        EditUserDetailsDialog(
            user = targetUser,
            onDismiss = onClearUserForEditDetails,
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
                        onClearUserForEditDetails()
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
            onDismissRequest = { if (!isDeletingUser) onClearUserForDeleteConfirm() },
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
                                onClearUserForDeleteConfirm()
                            } else {
                                onClearUserForDeleteConfirm()
                                onSetInviteActionErrorDetail(
                                    SimlabStrings.pick(lang, "Gagal Menghapus Akun Permanen", "Failed to Permanently Delete Account") to
                                        SimlabStrings.localizeMessage(
                                            res.exceptionOrNull()?.message,
                                            lang,
                                            "Gagal menghapus akun dari server",
                                            "Failed to delete account from server"
                                        )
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
                    onClick = onClearUserForDeleteConfirm,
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
            onDismiss = onClearUserForLabAssignment,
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
                        onClearUserForLabAssignment()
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
                onClearPendingRoleChange()
                coroutineScope.launch {
                    val defaultLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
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
            onDismiss = onClearPendingRoleChange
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
                onClearPendingBanAction()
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
            onDismiss = onClearPendingBanAction
        )
    }
}
