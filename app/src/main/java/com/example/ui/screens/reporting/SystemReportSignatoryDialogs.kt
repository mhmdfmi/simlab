package com.example.ui.screens.reporting

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.repository.governance.ReportSignatoryPerson
import com.example.data.repository.governance.ReportTypeSignatoryConfig
import com.example.domain.reporting.ReportSignatoryLinker
import com.example.report.shared.ReportType
import com.example.ui.components.reporting.ReportUserPickerDialog
import com.example.ui.theme.localizedText

@Composable
internal fun SignatoryPickerDialogs(
    activeUsers: List<UserProfile>,
    labForStaffPicker: Lab?,
    showPickHeadDialog: Boolean,
    majorForKaprogPicker: SchoolMajor?,
    reportTypeForHeadPicker: ReportType?,
    reportTypeForKaprogPicker: ReportType?,
    kaprogMap: Map<String, ReportSignatoryPerson>,
    perReportMap: Map<String, ReportTypeSignatoryConfig>,
    onDismissLabStaff: () -> Unit,
    onSelectLabStaff: (Lab, UserProfile) -> Unit,
    onDismissHead: () -> Unit,
    onSelectHead: (UserProfile) -> Unit,
    onDismissMajorKaprog: () -> Unit,
    onSelectMajorKaprog: (SchoolMajor, ReportSignatoryPerson) -> Unit,
    onDismissPerReportHead: () -> Unit,
    onSelectPerReportHead: (ReportType, ReportTypeSignatoryConfig) -> Unit,
    onDismissPerReportKaprog: () -> Unit,
    onSelectPerReportKaprog: (ReportType, ReportTypeSignatoryConfig) -> Unit
) {
    labForStaffPicker?.let { targetLab ->
        val primaryStaff = remember(activeUsers, targetLab.code) {
            ReportSignatoryLinker.staffCandidatesForLab(targetLab.code, activeUsers)
        }
        ReportUserPickerDialog(
            title = localizedText("Pilih Staf Lab ${targetLab.code}", "Select ${targetLab.code} Lab Staff"),
            primaryUsers = primaryStaff,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada akun aktif berrole Staf Lab yang ditugaskan ke lab ${targetLab.code}. Atur penugasan di Manajemen Pengguna terlebih dahulu.",
                "No active Lab Staff user assigned to lab ${targetLab.code} yet. Assign them in User Management first."
            ),
            onDismiss = onDismissLabStaff,
            onSelect = { user -> onSelectLabStaff(targetLab, user) }
        )
    }

    if (showPickHeadDialog) {
        val primaryHeadUsers = remember(activeUsers) {
            ReportSignatoryLinker.kepalaLabCandidates(activeUsers)
        }
        ReportUserPickerDialog(
            title = localizedText("Pilih Akun Kepala Lab", "Select Head of Lab Account"),
            primaryUsers = primaryHeadUsers,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada pengguna aktif dengan peran Kepala Lab. Tetapkan peran Kepala Lab di Manajemen Pengguna terlebih dahulu.",
                "No active users with Head of Lab role yet. Assign the Head of Lab role in User Management first."
            ),
            onDismiss = onDismissHead,
            onSelect = onSelectHead
        )
    }

    majorForKaprogPicker?.let { major ->
        val primaryKaprogUsers = remember(activeUsers, major) {
            ReportSignatoryLinker.kaprogCandidatesForMajor(major, activeUsers)
        }
        ReportUserPickerDialog(
            title = localizedText("Pilih Kaprog ${major.code}", "Select Kaprog ${major.code}"),
            primaryUsers = primaryKaprogUsers,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada pengguna aktif berrole Kaprog pada jurusan ${major.code}. Tetapkan akun Kaprog jurusan ${major.code} di Manajemen Pengguna terlebih dahulu.",
                "No active Kaprog user assigned to ${major.code} yet. Assign a Kaprog account to ${major.code} in User Management first."
            ),
            onDismiss = onDismissMajorKaprog,
            onSelect = { user ->
                val prev = kaprogMap[major.id]
                val nextPerson = ReportSignatoryPerson(
                    uid = user.id,
                    name = user.name.ifBlank { prev?.name.orEmpty() },
                    nip = user.nipNim.ifBlank { prev?.nip.orEmpty() },
                    position = user.position.ifBlank {
                        prev?.position?.ifBlank { "Kepala Program Jurusan ${major.code}" }
                            ?: "Kepala Program Jurusan ${major.code}"
                    }
                )
                onSelectMajorKaprog(major, nextPerson)
            }
        )
    }

    reportTypeForHeadPicker?.let { rType ->
        val primaryHeadUsers = remember(activeUsers) {
            ReportSignatoryLinker.kepalaLabCandidates(activeUsers)
        }
        ReportUserPickerDialog(
            title = localizedText(
                "Kepala Lab Khusus • ${rType.titleId()}",
                "Custom Head of Lab • ${rType.titleEn()}"
            ),
            primaryUsers = primaryHeadUsers,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada akun aktif berrole Kepala Lab.",
                "No active Head of Lab account found."
            ),
            onDismiss = onDismissPerReportHead,
            onSelect = { user ->
                val cur = perReportMap[rType.code] ?: ReportTypeSignatoryConfig(useDefault = false)
                onSelectPerReportHead(
                    rType,
                    cur.copy(
                        useDefault = false,
                        headOfLabUid = user.id,
                        headOfLabName = user.name.ifBlank { user.email },
                        headOfLabNip = user.nipNim,
                        headOfLabTitle = user.position.ifBlank { "Kepala Laboratorium" }
                    )
                )
            }
        )
    }

    reportTypeForKaprogPicker?.let { rType ->
        val allKaprogUsers = remember(activeUsers) {
            activeUsers.filter { it.userRole == UserRole.KAPROG }
        }
        ReportUserPickerDialog(
            title = localizedText(
                "Kaprog Khusus • ${rType.titleId()}",
                "Custom Kaprog • ${rType.titleEn()}"
            ),
            primaryUsers = allKaprogUsers,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada akun aktif berrole Kaprog.",
                "No active Kaprog account found."
            ),
            onDismiss = onDismissPerReportKaprog,
            onSelect = { user ->
                val cur = perReportMap[rType.code] ?: ReportTypeSignatoryConfig(useDefault = false)
                onSelectPerReportKaprog(
                    rType,
                    cur.copy(
                        useDefault = false,
                        kaprogUid = user.id,
                        kaprogName = user.name.ifBlank { user.email },
                        kaprogNip = user.nipNim,
                        kaprogPosition = user.position.ifBlank {
                            "Kepala Program Jurusan ${user.assignedMajorCode.ifBlank { "Lab" }}"
                        }
                    )
                )
            }
        )
    }
}
