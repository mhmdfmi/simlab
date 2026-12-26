package com.example.ui.screens.legal

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Copyright
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.model.access.UserProfile
import com.example.domain.legal.LegalDocumentTab
import com.example.domain.legal.LegalInstitutionInfo
import com.example.domain.legal.SimlabLegalPolicies
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.SchoolLogoImage
import com.example.ui.components.shared.SimlabPageHeader
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.simlabPressScale
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LegalAndPoliciesScreen(
    userProfile: UserProfile?,
    institution: LegalInstitutionInfo = LegalInstitutionInfo(),
    schoolLogoBase64: String,
    initialTab: LegalDocumentTab = LegalDocumentTab.TERMS
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    val scrollState = rememberScrollState()

    val formattedAcceptedDate = remember(userProfile?.legalAcceptedAtMs, lang) {
        val ms = userProfile?.legalAcceptedAtMs ?: 0L
        if (ms <= 0L) {
            SimlabStrings.pick(lang, "Belum tercatat", "Not recorded yet")
        } else {
            val locale = if (lang.code == "en") Locale.ENGLISH else Locale("id", "ID")
            SimpleDateFormat("dd MMM yyyy, HH:mm", locale).format(Date(ms))
        }
    }

    val openGitHub: () -> Unit = {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(SimlabLegalPolicies.DEVELOPER_GITHUB_URL))
            )
        }.onFailure {
            Toast.makeText(
                context,
                SimlabStrings.pick(lang, "Tidak dapat membuka tautan GitHub.", "Unable to open GitHub link."),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SimlabPageHeader(
                    title = localizedText("Hak Cipta, Kebijakan & Legal", "Copyright, Policies & Legal"),
                    subtitle = localizedText(
                        "Syarat & Ketentuan, Kebijakan Privasi (UU PDP), Hak Cipta & tata kelola keamanan",
                        "Terms & Conditions, Privacy Policy (UU PDP), Copyright & security governance"
                    )
                )

                // Developer & Copyright Official Attribution Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(primary.copy(alpha = 0.12f))
                                .border(1.dp, primary.copy(alpha = 0.3f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            SchoolLogoImage(
                                logoBase64 = schoolLogoBase64,
                                contentDescription = if (institution.hasInstitutionName) "Logo ${institution.institutionName}" else "Logo ${institution.resolvedAppTitle}",
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Copyright,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${institution.resolvedAppTitle} v${BuildConfig.VERSION_NAME}",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "${SimlabLegalPolicies.DEVELOPER_NAME} — ${SimlabLegalPolicies.DEVELOPER_ROLE}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primary
                            )
                            if (institution.formattedInstitutionWithCode.isNotBlank()) {
                                Text(
                                    text = institution.formattedInstitutionWithCode,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Text(
                        text = SimlabLegalPolicies.copyrightLine(lang),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val githubInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = openGitHub,
                        interactionSource = githubInteraction,
                        colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .simlabPressScale(githubInteraction, pressedScale = 0.96f)
                            .testTag("btn_legal_open_github")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = localizedText(
                                "Profil GitHub: github.com/mhmdfmi",
                                "GitHub Profile: github.com/mhmdfmi"
                            ),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                // Account Consent Status Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val acceptedCurrent = userProfile?.hasAcceptedCurrentLegal() == true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = localizedText("Status Persetujuan Akun", "Account Consent Status"),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        SimlabStatusBadge(
                            text = if (acceptedCurrent) localizedText("Disetujui", "Accepted") else localizedText("Perlu Review", "Pending"),
                            variant = if (acceptedCurrent) BadgeVariant.SUCCESS else BadgeVariant.WARNING
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    DetailRow(
                        label = localizedText("Versi Syarat & Ketentuan", "Terms Version"),
                        value = "v${userProfile?.acceptedTermsVersion?.ifBlank { SimlabLegalPolicies.TERMS_VERSION } ?: SimlabLegalPolicies.TERMS_VERSION}"
                    )
                    DetailRow(
                        label = localizedText("Versi Kebijakan Privasi", "Privacy Version"),
                        value = "v${userProfile?.acceptedPrivacyVersion?.ifBlank { SimlabLegalPolicies.PRIVACY_VERSION } ?: SimlabLegalPolicies.PRIVACY_VERSION}"
                    )
                    DetailRow(
                        label = localizedText("Waktu Persetujuan", "Accepted At"),
                        value = formattedAcceptedDate
                    )
                    if (institution.formattedFullAddress.isNotBlank()) {
                        DetailRow(
                            label = localizedText("Alamat Institusi", "Institution Address"),
                            value = institution.formattedFullAddress
                        )
                    }
                    val contactText = if (lang.code == "en") institution.formattedContactEn else institution.formattedContactId
                    if (contactText.isNotBlank()) {
                        DetailRow(
                            label = localizedText("Kontak Resmi", "Official Contact"),
                            value = contactText
                        )
                    }
                }

                // Policy Tabs & Clause Reader
                val tabs = LegalDocumentTab.entries
                val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
                ScrollableTabRow(
                    selectedTabIndex = selectedIndex,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = primary,
                    edgePadding = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                    indicator = { tabPositions ->
                        if (selectedIndex < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                color = primary,
                                height = 2.5.dp
                            )
                        }
                    },
                    divider = {}
                ) {
                    tabs.forEach { tab ->
                        val active = tab == selectedTab
                        Tab(
                            selected = active,
                            onClick = { selectedTab = tab },
                            modifier = Modifier.testTag("legal_tab_${tab.name.lowercase()}"),
                            text = {
                                Text(
                                    text = tab.label(lang),
                                    color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val tabIcon = when (selectedTab) {
                        LegalDocumentTab.TERMS -> Icons.Default.Gavel
                        LegalDocumentTab.PRIVACY -> Icons.Default.Policy
                        LegalDocumentTab.COPYRIGHT -> Icons.Default.Copyright
                        LegalDocumentTab.SECURITY -> Icons.Default.Security
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = tabIcon,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = selectedTab.label(lang),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${localizedText("Berlaku efektif", "Effective date")}: ${SimlabLegalPolicies.effectiveDate(lang)} • v${SimlabLegalPolicies.TERMS_VERSION}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SimlabLegalPolicies.sectionsFor(selectedTab, institution).forEach { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${section.number}. ${section.title(lang)}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = section.body(lang),
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun LegalDocumentPreviewDialog(
    initialTab: LegalDocumentTab = LegalDocumentTab.TERMS,
    institution: LegalInstitutionInfo = LegalInstitutionInfo(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    val scrollState = rememberScrollState()

    LaunchedEffect(activeTab) {
        scrollState.scrollTo(0)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = activeTab.label(lang),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                val subtitleLabel = if (institution.hasInstitutionName) institution.institutionName else institution.resolvedAppTitle
                Text(
                    text = "$subtitleLabel • v${SimlabLegalPolicies.TERMS_VERSION}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val tabs = listOf(LegalDocumentTab.TERMS, LegalDocumentTab.PRIVACY, LegalDocumentTab.COPYRIGHT)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.forEach { tab ->
                        val isSelected = tab == activeTab
                        OutlinedButton(
                            onClick = { activeTab = tab },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isSelected) primary.copy(alpha = 0.14f) else Color.Transparent,
                                contentColor = if (isSelected) primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Text(
                                text = when (tab) {
                                    LegalDocumentTab.TERMS -> localizedText("S&K", "Terms")
                                    LegalDocumentTab.PRIVACY -> localizedText("Privasi", "Privacy")
                                    LegalDocumentTab.COPYRIGHT -> localizedText("Cipta", "Legal")
                                    else -> tab.label(lang)
                                },
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SimlabLegalPolicies.sectionsFor(activeTab, institution).forEach { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "${section.number}. ${section.title(lang)}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = section.body(lang),
                                fontSize = 11.5.sp,
                                lineHeight = 16.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (activeTab == LegalDocumentTab.COPYRIGHT) {
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(SimlabLegalPolicies.DEVELOPER_GITHUB_URL))
                                    )
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = SimlabLegalPolicies.DEVELOPER_GITHUB_URL,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(localizedText("Tutup", "Close"), fontWeight = FontWeight.Bold)
            }
        }
    )
}
