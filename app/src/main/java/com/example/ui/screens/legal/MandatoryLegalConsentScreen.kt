package com.example.ui.screens.legal

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.legal.LegalDocumentTab
import com.example.domain.legal.LegalInstitutionInfo
import com.example.domain.legal.SimlabLegalPolicies
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.example.ui.components.shared.SchoolLogoImage
import com.example.ui.components.shared.SimlabButtonContent
import com.example.ui.components.shared.simlabPressScale
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.localizedText

@Composable
fun MandatoryLegalConsentScreen(
    userEmail: String,
    schoolLogoBase64: String,
    institution: LegalInstitutionInfo = LegalInstitutionInfo(),
    isExistingUser: Boolean,
    isSubmitting: Boolean,
    isSigningOut: Boolean,
    errorMessage: String? = null,
    onAccept: () -> Unit,
    onSignOut: () -> Unit
) {
    // Users must explicitly accept or sign out — Back cannot bypass legal consent.
    BackHandler(enabled = true) { /* intentionally blocked */ }

    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val tabs = remember {
        listOf(
            LegalDocumentTab.TERMS,
            LegalDocumentTab.PRIVACY,
            LegalDocumentTab.COPYRIGHT
        )
    }
    var selectedTab by remember { mutableStateOf(LegalDocumentTab.TERMS) }
    var termsChecked by remember { mutableStateOf(false) }
    var privacyChecked by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(selectedTab) {
        scrollState.scrollTo(0)
    }

    val backgroundBrush = remember {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF0E262A), Color(0xFF09181D), Color(0xFF061013))
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF061013)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF101C21))
                    .border(1.dp, Color(0xFF1E3740), RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(TealDark)
                            .border(1.dp, TealLight.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        SchoolLogoImage(
                            logoBase64 = schoolLogoBase64,
                            contentDescription = if (institution.hasInstitutionName) "Logo ${institution.institutionName}" else "Logo ${institution.resolvedAppTitle}",
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = localizedText(
                                "Persetujuan Ketentuan & Privasi",
                                "Terms & Privacy Consent"
                            ),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isExistingUser) {
                                localizedText(
                                    "Pembaruan v${SimlabLegalPolicies.TERMS_VERSION} • Wajib disetujui untuk melanjutkan",
                                    "Policy v${SimlabLegalPolicies.TERMS_VERSION} • Required to continue"
                                )
                            } else {
                                val label = if (institution.hasInstitutionName) institution.institutionName else institution.resolvedAppTitle
                                "$label • v${SimlabLegalPolicies.TERMS_VERSION}"
                            },
                            color = TealLight,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (userEmail.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0A1418))
                            .border(1.dp, Color(0xFF1D343D), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = TealLight,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = userEmail,
                            color = Color(0xFFCBD5E1),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Segmented Tabs
                val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
                ScrollableTabRow(
                    selectedTabIndex = selectedIndex,
                    containerColor = Color(0xFF0B161A),
                    contentColor = TealLight,
                    edgePadding = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)),
                    indicator = { tabPositions ->
                        if (selectedIndex < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                color = TealLight,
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
                            modifier = Modifier.testTag("consent_tab_${tab.name.lowercase()}"),
                            text = {
                                Text(
                                    text = tab.label(lang),
                                    color = if (active) TealLight else Color(0xFF94A3B8),
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                // Scrollable Policy Reader
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0A1418))
                        .border(1.dp, Color(0xFF1A2E36), RoundedCornerShape(14.dp))
                        .verticalScroll(scrollState)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Gavel,
                            contentDescription = null,
                            tint = TealLight,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${selectedTab.label(lang)} • ${localizedText("Berlaku", "Effective")} ${SimlabLegalPolicies.effectiveDate(lang)}",
                            color = Color(0xFFE2E8F0),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    HorizontalDivider(color = Color(0xFF1E333C))

                    SimlabLegalPolicies.sectionsFor(selectedTab, institution).forEach { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${section.number}. ${section.title(lang)}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = section.body(lang),
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }

                    if (selectedTab == LegalDocumentTab.COPYRIGHT) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val githubInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(SimlabLegalPolicies.DEVELOPER_GITHUB_URL))
                                    )
                                }
                            },
                            interactionSource = githubInteraction,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .simlabPressScale(githubInteraction, pressedScale = 0.96f)
                                .testTag("consent_open_github_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = TealLight,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "GitHub: ${SimlabLegalPolicies.DEVELOPER_GITHUB_URL}",
                                color = TealLight,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Required checkboxes
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isSubmitting) { termsChecked = !termsChecked }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("consent_checkbox_terms"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = termsChecked,
                            onCheckedChange = { if (!isSubmitting) termsChecked = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = TealLight,
                                checkmarkColor = Color(0xFF061013),
                                uncheckedColor = Color(0xFF64748B)
                            )
                        )
                        Text(
                            text = if (institution.hasInstitutionName) {
                                localizedText(
                                    "Saya telah membaca dan menyetujui Syarat & Ketentuan penggunaan ${institution.resolvedAppTitle} di ${institution.institutionName}.",
                                    "I have read and agree to the Terms & Conditions for using ${institution.resolvedAppTitle} at ${institution.institutionName}."
                                )
                            } else {
                                localizedText(
                                    "Saya telah membaca dan menyetujui Syarat & Ketentuan penggunaan ${institution.resolvedAppTitle}.",
                                    "I have read and agree to the Terms & Conditions for using ${institution.resolvedAppTitle}."
                                )
                            },
                            color = Color(0xFFE2E8F0),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isSubmitting) { privacyChecked = !privacyChecked }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("consent_checkbox_privacy"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = privacyChecked,
                            onCheckedChange = { if (!isSubmitting) privacyChecked = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = TealLight,
                                checkmarkColor = Color(0xFF061013),
                                uncheckedColor = Color(0xFF64748B)
                            )
                        )
                        Text(
                            text = localizedText(
                                "Saya telah membaca dan menyetujui Kebijakan Privasi sesuai UU PDP No. 27 Tahun 2022.",
                                "I have read and agree to the Privacy Policy under Indonesian PDP Law No. 27 of 2022."
                            ),
                            color = Color(0xFFE2E8F0),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = Color(0xFFF87171),
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x26EF4444))
                            .padding(8.dp)
                    )
                }

                val canAccept = termsChecked && privacyChecked && !isSubmitting && !isSigningOut
                val acceptInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onAccept,
                    enabled = canAccept,
                    interactionSource = acceptInteraction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TealLight,
                        contentColor = Color(0xFF052024),
                        disabledContainerColor = Color(0xFF1E333C),
                        disabledContentColor = Color(0xFF64748B)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .simlabPressScale(acceptInteraction, pressedScale = 0.96f, enabled = canAccept)
                        .testTag("consent_accept_button")
                ) {
                    SimlabButtonContent(
                        isLoading = isSubmitting,
                        loadingText = localizedText("Menyimpan...", "Saving..."),
                        indicatorColor = if (isSubmitting) TealLight else Color(0xFF052024)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = localizedText("Setuju & Lanjutkan", "Agree & Continue"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                    }
                }

                val signOutInteraction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = onSignOut,
                    enabled = !isSubmitting && !isSigningOut,
                    interactionSource = signOutInteraction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .simlabPressScale(signOutInteraction, pressedScale = 0.96f, enabled = !isSubmitting && !isSigningOut)
                        .testTag("consent_sign_out_button")
                ) {
                    SimlabButtonContent(
                        isLoading = isSigningOut,
                        loadingText = localizedText("Keluar...", "Signing out..."),
                        indicatorColor = Color(0xFFF87171)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = localizedText("Keluar dari Akun", "Sign Out"),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }

                Text(
                    text = "${SimlabLegalPolicies.copyrightLine(lang)} • github.com/mhmdfmi",
                    color = Color(0xFF64748B),
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
