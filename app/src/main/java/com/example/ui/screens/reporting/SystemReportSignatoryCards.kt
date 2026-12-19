package com.example.ui.screens.reporting

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.repository.governance.ReportSignatoryPerson
import com.example.data.repository.governance.ReportTypeSignatoryConfig
import com.example.data.repository.shared.AppLanguage
import com.example.report.shared.ReportType
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText

@Composable
internal fun LabManagersSignatoryCard(
    activeLabs: List<Lab>,
    labDrafts: Map<String, Lab>,
    activeUsers: List<UserProfile>,
    hasUserRepository: Boolean,
    onLabDraftChange: (Lab) -> Unit,
    onPickLabStaff: (Lab) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = localizedText("Pengelola Lab per Ruang (Peran Staf Lab)", "Lab Managers per Room (Lab Staff Role)"),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = localizedText(
                "Wajib tertaut ke pengguna aktif dengan peran Staf Lab yang ditugaskan di masing-masing lab.",
                "Must link to an active Lab Staff user assigned to each respective lab room."
            ),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        activeLabs.forEachIndexed { idx, originalLab ->
            if (idx > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }
            val draftLab = labDrafts[originalLab.code] ?: originalLab
            val linkedStaff = activeUsers.firstOrNull {
                it.id == draftLab.picUserId && it.userRole == UserRole.STAF_LAB
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${draftLab.code} • ${draftLab.name}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = primary,
                        modifier = Modifier.weight(1f)
                    )
                    SimlabStatusBadge(
                        text = if (linkedStaff != null) localizedText("Staf Lab Tertaut", "Staff Linked") else localizedText("Belum Tertaut", "Unlinked"),
                        variant = if (linkedStaff != null) BadgeVariant.SUCCESS else BadgeVariant.WARNING,
                        fontSize = 10.sp
                    )
                }
                if (linkedStaff != null) {
                    Text(
                        text = localizedText(
                            "Akun tertaut: ${linkedStaff.name.ifBlank { linkedStaff.email }}",
                            "Linked account: ${linkedStaff.name.ifBlank { linkedStaff.email }}"
                        ),
                        fontSize = 11.sp,
                        color = primary
                    )
                }
                OutlinedTextField(
                    value = draftLab.picName,
                    onValueChange = { v -> onLabDraftChange(draftLab.copy(picName = v.take(120))) },
                    label = { Text(localizedText("Nama Pengelola Lab (${draftLab.code})", "Lab Manager Name (${draftLab.code})")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_lab_pic_name_${draftLab.code}")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftLab.picNip,
                        onValueChange = { v -> onLabDraftChange(draftLab.copy(picNip = v.take(50))) },
                        label = { Text(localizedText("NIP / NBM", "NIP / NBM")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draftLab.picPosition,
                        onValueChange = { v -> onLabDraftChange(draftLab.copy(picPosition = v.take(80))) },
                        label = { Text(localizedText("Jabatan", "Position")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (hasUserRepository) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onPickLabStaff(draftLab) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_pick_lab_staff_${draftLab.code}")
                        ) {
                            Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = localizedText("Pilih Staf Lab ${draftLab.code}", "Select ${draftLab.code} Lab Staff"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (draftLab.picUserId.isNotBlank()) {
                            TextButton(
                                onClick = { onLabDraftChange(draftLab.copy(picUserId = "")) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(localizedText("Lepas", "Unlink"), fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HeadOfLabSignatoryCard(
    includeInPdf: Boolean,
    headTitle: String,
    headName: String,
    headNip: String,
    headUid: String,
    signCity: String,
    activeUsers: List<UserProfile>,
    hasUserRepository: Boolean,
    onIncludeInPdfChange: (Boolean) -> Unit,
    onHeadTitleChange: (String) -> Unit,
    onHeadNameChange: (String) -> Unit,
    onHeadNipChange: (String) -> Unit,
    onSignCityChange: (String) -> Unit,
    onPickHeadUser: () -> Unit,
    onUnlinkHeadUser: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = localizedText("Sertakan Blok Tanda Tangan di PDF", "Include Signature Block in PDFs"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = localizedText(
                        "Otomatis tampil pada halaman terakhir hasil cetak PDF",
                        "Automatically appears on the bottom of the final printed PDF page"
                    ),
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = includeInPdf,
                onCheckedChange = onIncludeInPdfChange,
                colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                modifier = Modifier.testTag("switch_include_signatory_pdf")
            )
        }

        OutlinedTextField(
            value = headTitle,
            onValueChange = { onHeadTitleChange(it.take(80)) },
            label = { Text(localizedText("Jabatan Kepala Lab", "Head of Lab Title")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_signatory_title")
        )

        OutlinedTextField(
            value = headName,
            onValueChange = { onHeadNameChange(it.take(120)) },
            label = { Text(localizedText("Nama Lengkap & Gelar Kepala Lab", "Full Name & Academic Titles")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_signatory_name")
        )

        OutlinedTextField(
            value = headNip,
            onValueChange = { onHeadNipChange(it.take(50)) },
            label = { Text(localizedText("NIP / NBM / NIY", "Employee ID / NIP / NBM")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_signatory_nip")
        )

        if (hasUserRepository) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPickHeadUser,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_pick_head_of_lab_user")
                ) {
                    Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = localizedText("Pilih Akun Kepala Lab", "Select Head of Lab Account"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (headUid.isNotBlank()) {
                    TextButton(
                        onClick = onUnlinkHeadUser,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_unlink_head_of_lab")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(localizedText("Lepas Akun", "Unlink"), fontSize = 11.5.sp)
                    }
                }
            }
            if (headUid.isNotBlank()) {
                val linkedUser = activeUsers.firstOrNull { it.id == headUid }
                Text(
                    text = localizedText(
                        "Akun Kepala Lab tertaut: ${linkedUser?.name?.ifBlank { headUid } ?: headUid}",
                        "Linked Head of Lab account: ${linkedUser?.name?.ifBlank { headUid } ?: headUid}"
                    ),
                    fontSize = 11.sp,
                    color = primary
                )
            }
        }

        OutlinedTextField(
            value = signCity,
            onValueChange = { onSignCityChange(it.take(80)) },
            label = { Text(localizedText("Kota / Lokasi Pengesahan", "Signing City / Location")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_signatory_city")
        )
    }
}

@Composable
internal fun KaprogSignatoriesCard(
    majors: List<SchoolMajor>,
    kaprogMap: Map<String, ReportSignatoryPerson>,
    activeUsers: List<UserProfile>,
    hasUserRepository: Boolean,
    onKaprogChange: (String, ReportSignatoryPerson) -> Unit,
    onPickKaprog: (SchoolMajor) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = localizedText("Kaprog per Jurusan (Wajib Peran Kaprog)", "Head of Program per Major (Kaprog Role Required)"),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = localizedText(
                "Setiap jurusan otomatis ditautkan dengan pengguna aktif berrole Kaprog pada jurusan tersebut.",
                "Each major automatically links to an active Kaprog user assigned to that major."
            ),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (majors.isEmpty()) {
            Text(
                text = localizedText("Belum ada data jurusan aktif.", "No active majors yet."),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            majors.forEachIndexed { idx, major ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
                val currentPerson = kaprogMap[major.id] ?: ReportSignatoryPerson(
                    position = "Kepala Program Jurusan ${major.code}"
                )
                val linkedKaprog = activeUsers.firstOrNull {
                    it.id == currentPerson.uid && it.userRole == UserRole.KAPROG
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${major.code} • ${major.name}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary
                        )
                        SimlabStatusBadge(
                            text = if (linkedKaprog != null) localizedText("Kaprog Tertaut", "Kaprog Linked") else localizedText("Belum Tertaut", "Unlinked"),
                            variant = if (linkedKaprog != null) BadgeVariant.SUCCESS else BadgeVariant.WARNING,
                            fontSize = 10.sp
                        )
                    }
                    if (linkedKaprog != null) {
                        Text(
                            text = localizedText(
                                "Akun tertaut: ${linkedKaprog.name.ifBlank { linkedKaprog.email }}",
                                "Linked account: ${linkedKaprog.name.ifBlank { linkedKaprog.email }}"
                            ),
                            fontSize = 11.sp,
                            color = primary
                        )
                    }
                    OutlinedTextField(
                        value = currentPerson.name,
                        onValueChange = { v -> onKaprogChange(major.id, currentPerson.copy(name = v.take(120))) },
                        label = { Text(localizedText("Nama Lengkap Kaprog", "Kaprog Full Name")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_kaprog_name_${major.code}")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = currentPerson.nip,
                            onValueChange = { v -> onKaprogChange(major.id, currentPerson.copy(nip = v.take(50))) },
                            label = { Text(localizedText("NIP / NBM", "NIP / NBM")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("input_kaprog_nip_${major.code}")
                        )
                        OutlinedTextField(
                            value = currentPerson.position,
                            onValueChange = { v -> onKaprogChange(major.id, currentPerson.copy(position = v.take(80))) },
                            label = { Text(localizedText("Jabatan Tertulis", "Written Title")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("input_kaprog_position_${major.code}")
                        )
                    }
                    if (hasUserRepository) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onPickKaprog(major) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_pick_kaprog_user_${major.code}")
                            ) {
                                Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = localizedText("Pilih Akun Kaprog ${major.code}", "Select Kaprog ${major.code}"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (currentPerson.uid.isNotBlank()) {
                                TextButton(
                                    onClick = { onKaprogChange(major.id, currentPerson.copy(uid = "")) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(localizedText("Lepas", "Unlink"), fontSize = 11.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PerReportSignatoryCard(
    lang: AppLanguage,
    selectedReportConfigType: ReportType,
    currentReportCfg: ReportTypeSignatoryConfig,
    defaultHeadName: String,
    hasUserRepository: Boolean,
    onSelectReportType: (ReportType) -> Unit,
    onUpdateConfig: ((ReportTypeSignatoryConfig) -> ReportTypeSignatoryConfig) -> Unit,
    onPickCustomHead: (ReportType) -> Unit,
    onPickCustomKaprog: (ReportType) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = localizedText(
                "Pengaturan Penandatangan Per Jenis Laporan",
                "Per-Report Signatory Settings"
            ),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = localizedText(
                "Atur pejabat penandatangan bawaan (Aktif/Nonaktif dan akun pengganti opsional) untuk setiap laporan resmi baru, bulanan, maupun gabungan.",
                "Configure default signer visibility and optional custom accounts per report type."
            ),
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ReportType.entries.forEach { rType ->
                FilterChip(
                    selected = selectedReportConfigType == rType,
                    onClick = { onSelectReportType(rType) },
                    label = {
                        Text(
                            text = if (lang == AppLanguage.ENGLISH) rType.titleEn() else rType.titleId(),
                            fontSize = 11.5.sp
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chip_per_report_${rType.code.lowercase()}")
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Gunakan Default Sekolah", "Use School Default"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = localizedText(
                            "Aktifkan semua slot sesuai penandatangan utama sekolah.",
                            "Enable all three signer roles using global defaults."
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = currentReportCfg.useDefault,
                    onCheckedChange = { useDef -> onUpdateConfig { it.copy(useDefault = useDef) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_per_report_use_default")
                )
            }

            if (!currentReportCfg.useDefault) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = localizedText("Sertakan Pengelola Lab / Staf", "Include Lab Staff"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = currentReportCfg.enablePengelola,
                        onCheckedChange = { checked -> onUpdateConfig { it.copy(enablePengelola = checked) } },
                        modifier = Modifier.testTag("switch_per_report_pengelola")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = localizedText("Sertakan Kepala Lab", "Include Head of Lab"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = currentReportCfg.enableKepalaLab,
                        onCheckedChange = { checked -> onUpdateConfig { it.copy(enableKepalaLab = checked) } },
                        modifier = Modifier.testTag("switch_per_report_kepala")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = localizedText("Sertakan Kaprog", "Include Kaprog"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = currentReportCfg.enableKaprog,
                        onCheckedChange = { checked -> onUpdateConfig { it.copy(enableKaprog = checked) } },
                        modifier = Modifier.testTag("switch_per_report_kaprog")
                    )
                }

                if (hasUserRepository) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    if (currentReportCfg.enableKepalaLab) {
                        Text(
                            text = localizedText(
                                "Kepala Lab Khusus: ${currentReportCfg.headOfLabName.ifBlank { "Ikuti Default (${defaultHeadName.ifBlank { "-" }})" }}",
                                "Custom Head of Lab: ${currentReportCfg.headOfLabName.ifBlank { "Follow Default (${defaultHeadName.ifBlank { "-" }})" }}"
                            ),
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPickCustomHead(selectedReportConfigType) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_pick_per_report_head")
                            ) {
                                Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(localizedText("Pilih Kepala Lab Khusus", "Pick Custom Head"), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            if (currentReportCfg.headOfLabUid.isNotBlank() || currentReportCfg.headOfLabName.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        onUpdateConfig {
                                            it.copy(headOfLabUid = "", headOfLabName = "", headOfLabNip = "", headOfLabTitle = "")
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(SimlabStrings.reset(lang), fontSize = 11.5.sp)
                                }
                            }
                        }
                    }

                    if (currentReportCfg.enableKaprog) {
                        Text(
                            text = localizedText(
                                "Kaprog Khusus: ${currentReportCfg.kaprogName.ifBlank { "Ikuti Kaprog Jurusan Lab" }}",
                                "Custom Kaprog: ${currentReportCfg.kaprogName.ifBlank { "Follow Lab Major Kaprog" }}"
                            ),
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPickCustomKaprog(selectedReportConfigType) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_pick_per_report_kaprog")
                            ) {
                                Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(localizedText("Pilih Kaprog Khusus", "Pick Custom Kaprog"), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            if (currentReportCfg.kaprogUid.isNotBlank() || currentReportCfg.kaprogName.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        onUpdateConfig {
                                            it.copy(kaprogUid = "", kaprogName = "", kaprogNip = "", kaprogPosition = "")
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(SimlabStrings.reset(lang), fontSize = 11.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SchoolStampUploadCard(
    lang: AppLanguage,
    stampBitmap: ImageBitmap?,
    stampBase64: String,
    isProcessingStamp: Boolean,
    isSaving: Boolean,
    onUploadClick: () -> Unit,
    onClearClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = localizedText("Gambar Stempel Resmi Sekolah", "Official School Stamp Image"),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (stampBitmap != null) {
                    Image(
                        bitmap = stampBitmap,
                        contentDescription = localizedText("Pratinjau Stempel", "Stamp Preview"),
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text(
                        text = localizedText("Kosong", "Empty"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = localizedText(
                    "Pilih PNG transparan atau foto stempel sekolah yang bersih untuk disematkan di footer PDF.",
                    "Pick a transparent PNG or clean school stamp image to render on PDF footers."
                ),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onUploadClick,
                enabled = !isProcessingStamp && !isSaving,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_pick_stamp_image")
            ) {
                if (isProcessingStamp) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = primary, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Upload, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(localizedText("Unggah Stempel", "Upload Stamp"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primary)
                }
            }

            if (stampBase64.isNotBlank()) {
                OutlinedButton(
                    onClick = onClearClick,
                    enabled = !isProcessingStamp && !isSaving,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_clear_stamp_image")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(SimlabStrings.reset(lang), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
