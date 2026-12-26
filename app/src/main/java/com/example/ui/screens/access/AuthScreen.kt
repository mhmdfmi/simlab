package com.example.ui.screens.access

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.access.AuthRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.domain.legal.LegalDocumentTab
import com.example.domain.legal.LegalInstitutionInfo
import com.example.domain.legal.SimlabLegalPolicies
import com.example.ui.screens.legal.LegalDocumentPreviewDialog
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.localizedText
import kotlinx.coroutines.flow.flowOf
import androidx.compose.material3.TextButton
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import com.example.ui.components.shared.Interactive3DLogoStage
import com.example.ui.components.shared.SimlabButtonContent
import com.example.ui.components.shared.simlabPressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    authRepository: AuthRepository,
    systemConfigRepository: SystemConfigRepository? = null,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var isSuccess by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var contentVisible by remember { mutableStateOf(false) }
    var legalDialogTab by remember { mutableStateOf<LegalDocumentTab?>(null) }

    LaunchedEffect(Unit) { contentVisible = true }

    val cachedLogo = remember(systemConfigRepository) {
        systemConfigRepository?.getCachedSchoolLogoBase64(context).orEmpty()
    }
    val schoolLogoBase64 by remember(systemConfigRepository) {
        systemConfigRepository?.observeSchoolLogoBase64(context) ?: flowOf(cachedLogo)
    }.collectAsStateWithLifecycle(initialValue = cachedLogo)

    val generalInfo = remember(systemConfigRepository) {
        systemConfigRepository?.getCachedGeneralInfo(context) ?: SystemGeneralInfo()
    }
    val hasSavedGeneralInfo = remember(systemConfigRepository) {
        systemConfigRepository?.hasCachedGeneralInfo(context) == true
    }
    val legalInstitution = remember(hasSavedGeneralInfo, generalInfo) {
        if (hasSavedGeneralInfo) LegalInstitutionInfo.fromGeneralInfo(generalInfo)
        else LegalInstitutionInfo(appTitle = generalInfo.appTitle)
    }

    val backgroundGradient = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0F2A2E),
                Color(0xFF0B1C21),
                Color(0xFF09151A)
            )
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A1013)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundGradient)
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = contentVisible,
                enter = fadeIn(tween(280)) +
                    slideInVertically(initialOffsetY = { it / 12 }, animationSpec = tween(280)) +
                    scaleIn(initialScale = 0.96f, animationSpec = tween(280))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 440.dp)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Interactive 3D App Logo Stage
                    Interactive3DLogoStage(
                        logoBase64 = schoolLogoBase64,
                        contentDescription = if (generalInfo.appTitle.isNotBlank()) {
                            "Logo ${generalInfo.appTitle}"
                        } else {
                            "SIMLAB Logo"
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = generalInfo.appTitle.ifBlank { "SIMLAB" },
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )

                    Text(
                        text = generalInfo.schoolName,
                        color = TealLight,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    // Sign-In Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF111D22))
                            .border(1.dp, Color(0xFF1E333C), RoundedCornerShape(20.dp))
                            .padding(20.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = TealLight,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = localizedText("Masuk Akun Pengelola", "Manager Account Sign-In"),
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = localizedText("Gunakan akun Google terdaftar.", "Use your registered Google account."),
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            AnimatedVisibility(visible = errorMessage != null) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0x26EF4444))
                                            .border(1.dp, Color(0x55EF4444), RoundedCornerShape(10.dp))
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = errorMessage.orEmpty(),
                                            color = Color(0xFFEF4444),
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                }
                            }

                            val signInInteraction = remember { MutableInteractionSource() }
                            Button(
                                onClick = {
                                    val activity = context.findActivity()
                                    if (activity == null) {
                                        isLoading = false
                                        errorMessage = SimlabStrings.pick(
                                            lang,
                                            "Konteks layar tidak siap untuk membuka popup Google Sign-In.",
                                            "Screen context is not ready to open the Google Sign-In prompt."
                                        )
                                        return@Button
                                    }
                                    isLoading = true
                                    errorMessage = null
                                    authRepository.signInWithGoogle(
                                        activity = activity,
                                        credentialManager = credentialManager,
                                        onSuccess = {
                                            isLoading = false
                                            isSuccess = true
                                            coroutineScope.launch {
                                                delay(380L)
                                                onAuthSuccess()
                                            }
                                        },
                                        onError = { err ->
                                            isLoading = false
                                            isSuccess = false
                                            val localizedErr = SimlabStrings.localizeMessage(err, lang)
                                            errorMessage = localizedErr
                                            android.widget.Toast.makeText(
                                                context,
                                                "${SimlabStrings.pick(lang, "Gagal login", "Sign-in failed")}: $localizedErr",
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        },
                                        onCancelled = { detail ->
                                            isLoading = false
                                            isSuccess = false
                                            if (!detail.isNullOrBlank()) {
                                                errorMessage = "${SimlabStrings.pick(lang, "Login Google dibatalkan sistem", "Google Sign-In cancelled by system")}: $detail"
                                            }
                                            android.widget.Toast.makeText(
                                                context,
                                                if (detail.isNullOrBlank()) {
                                                    SimlabStrings.pick(lang, "Pemilihan akun dibatalkan", "Account selection cancelled")
                                                } else {
                                                    "${SimlabStrings.pick(lang, "Login dibatalkan", "Sign-in cancelled")}: $detail"
                                                },
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        },
                                        scope = coroutineScope
                                    )
                                },
                                enabled = !isLoading && !isSuccess,
                                interactionSource = signInInteraction,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TealDark,
                                    contentColor = Color.White,
                                    disabledContainerColor = if (isSuccess) Color(0xFF0F766E) else TealDark.copy(alpha = 0.72f),
                                    disabledContentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .simlabPressScale(signInInteraction, pressedScale = 0.96f, enabled = !isLoading && !isSuccess)
                                    .testTag("btn_google_signin")
                            ) {
                                SimlabButtonContent(
                                    isLoading = isLoading,
                                    isSuccess = isSuccess,
                                    loadingText = localizedText("Memverifikasi...", "Verifying..."),
                                    successText = localizedText("Berhasil Masuk", "Signed In"),
                                    indicatorColor = Color.White
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = localizedText("Masuk dengan Google", "Sign in with Google"),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (legalInstitution.hasInstitutionName) {
                                localizedText(
                                    "Dengan masuk, Anda menyetujui ketentuan operasional ${legalInstitution.institutionName}.",
                                    "By signing in, you agree to the operational policies of ${legalInstitution.institutionName}."
                                )
                            } else {
                                localizedText(
                                    "Dengan masuk, Anda menyetujui Syarat & Ketentuan serta Kebijakan Privasi aplikasi ini.",
                                    "By signing in, you agree to the Terms & Conditions and Privacy Policy of this application."
                                )
                            },
                            color = Color(0xFF64748B),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val termsInteraction = remember { MutableInteractionSource() }
                            TextButton(
                                onClick = { legalDialogTab = LegalDocumentTab.TERMS },
                                interactionSource = termsInteraction,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .simlabPressScale(termsInteraction, pressedScale = 0.94f)
                            ) {
                                Text(
                                    text = localizedText("Syarat & Ketentuan", "Terms"),
                                    color = TealLight,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text("•", color = Color(0xFF475569), fontSize = 11.sp)
                            val privacyInteraction = remember { MutableInteractionSource() }
                            TextButton(
                                onClick = { legalDialogTab = LegalDocumentTab.PRIVACY },
                                interactionSource = privacyInteraction,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .simlabPressScale(privacyInteraction, pressedScale = 0.94f)
                            ) {
                                Text(
                                    text = localizedText("Kebijakan Privasi", "Privacy"),
                                    color = TealLight,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text("•", color = Color(0xFF475569), fontSize = 11.sp)
                            val copyrightInteraction = remember { MutableInteractionSource() }
                            TextButton(
                                onClick = { legalDialogTab = LegalDocumentTab.COPYRIGHT },
                                interactionSource = copyrightInteraction,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .simlabPressScale(copyrightInteraction, pressedScale = 0.94f)
                            ) {
                                Text(
                                    text = localizedText("Hak Cipta", "Copyright"),
                                    color = TealLight,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(
                            text = "© ${SimlabLegalPolicies.COPYRIGHT_YEAR} ${SimlabLegalPolicies.DEVELOPER_NAME}",
                            color = Color(0xFF475569),
                            fontSize = 10.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    legalDialogTab?.let { tab ->
        LegalDocumentPreviewDialog(
            initialTab = tab,
            institution = legalInstitution,
            onDismiss = { legalDialogTab = null }
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
