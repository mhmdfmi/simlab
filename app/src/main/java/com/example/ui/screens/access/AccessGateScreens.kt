package com.example.ui.screens.access

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.shared.SchoolLogoImage
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.localizedText
import com.example.util.AppIntegrityStatus
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

private fun gateBackgroundBrush(): Brush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF0F2A2E),
        Color(0xFF0B1C21),
        Color(0xFF09151A)
    )
)

fun formatCountdownHms(remainingMs: Long): String {
    val safeSec = (remainingMs.coerceAtLeast(0L) / 1000L)
    val hours = safeSec / 3600L
    val minutes = (safeSec % 3600L) / 60L
    val seconds = safeSec % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

@Composable
fun AuthSyncLoadingScreen(
    email: String = "",
    schoolLogoBase64: String = "",
    schoolName: String = "",
    reduceMotionEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val infiniteTransition = rememberInfiniteTransition(label = "logo_3d_loading")

    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "logo_3d_phase"
    )
    val tiltY by infiniteTransition.animateFloat(
        initialValue = -18f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_3d_tilt_y"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_3d_pulse"
    )
    val sheenProgress by infiniteTransition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "logo_3d_sheen"
    )

    val effTiltY = if (reduceMotionEnabled) 0f else tiltY
    val effTiltX = if (reduceMotionEnabled) 0f else (sin(Math.toRadians(phase.toDouble())).toFloat() * 7f)
    val effScale = if (reduceMotionEnabled) 1f else pulse
    val effOrbit = if (reduceMotionEnabled) 0f else phase
    val glowAlpha = if (reduceMotionEnabled) 0.25f else (0.18f + 0.14f * (1f - abs(tiltY) / 18f))

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0A1013)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gateBackgroundBrush())
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF101C21))
                    .border(1.dp, Color(0xFF1E3740), RoundedCornerShape(24.dp))
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Lightweight GPU-accelerated 3D school logo emblem + rotating orbit ring
                Box(
                    modifier = Modifier.size(136.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    TealLight.copy(alpha = glowAlpha),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = radius
                            ),
                            radius = radius
                        )
                        val strokeWidth = 2.5.dp.toPx()
                        val ringInset = 6.dp.toPx()
                        drawCircle(
                            color = TealLight.copy(alpha = 0.16f),
                            radius = radius - ringInset,
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawArc(
                            color = TealLight.copy(alpha = 0.85f),
                            startAngle = effOrbit,
                            sweepAngle = 72f,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                            topLeft = Offset(ringInset, ringInset),
                            size = androidx.compose.ui.geometry.Size(
                                size.width - ringInset * 2f,
                                size.height - ringInset * 2f
                            )
                        )
                        drawArc(
                            color = Color(0xFF38BDF8).copy(alpha = 0.55f),
                            startAngle = effOrbit + 180f,
                            sweepAngle = 44f,
                            useCenter = false,
                            style = Stroke(width = strokeWidth * 0.8f, cap = StrokeCap.Round),
                            topLeft = Offset(ringInset, ringInset),
                            size = androidx.compose.ui.geometry.Size(
                                size.width - ringInset * 2f,
                                size.height - ringInset * 2f
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .graphicsLayer {
                                rotationY = effTiltY
                                rotationX = effTiltX
                                scaleX = effScale
                                scaleY = effScale
                                cameraDistance = 12f * density
                                shadowElevation = 18f * density
                                shape = RoundedCornerShape(24.dp)
                                clip = true
                            }
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF134E4A), Color(0xFF0C2E33))
                                )
                            )
                            .border(1.5.dp, TealLight.copy(alpha = 0.45f), RoundedCornerShape(24.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        SchoolLogoImage(
                            logoBase64 = schoolLogoBase64,
                            contentDescription = if (schoolName.isNotBlank()) "Logo $schoolName" else "Logo SIMLAB",
                            modifier = Modifier
                                .size(82.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                        if (!reduceMotionEnabled) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.linearGradient(
                                            colorStops = arrayOf(
                                                (sheenProgress - 0.25f).coerceIn(0f, 1f) to Color.Transparent,
                                                sheenProgress.coerceIn(0f, 1f) to Color.White.copy(alpha = 0.20f),
                                                (sheenProgress + 0.25f).coerceIn(0f, 1f) to Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = localizedText("Memeriksa Izin Akses", "Checking Access Permissions"),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    if (schoolName.isNotBlank()) {
                        Text(
                            text = schoolName,
                            color = TealLight.copy(alpha = 0.9f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (email.isNotBlank()) {
                    Text(
                        text = email,
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0A1418))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                LinearProgressIndicator(
                    color = TealLight,
                    trackColor = Color(0xFF1E333C),
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(999.dp))
                )

                Text(
                    text = localizedText(
                        "Menyiapkan ruang kerja & memverifikasi izin akun Anda...",
                        "Preparing workspace & verifying your account permissions..."
                    ),
                    color = Color(0xFF94A3B8),
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun PendingApprovalScreen(
    userEmail: String,
    userName: String,
    expiresAtMs: Long,
    isRefreshing: Boolean,
    isExpiring: Boolean,
    isSigningOut: Boolean = false,
    statusMessage: String? = null,
    onRefreshStatus: () -> Unit,
    onExpiredAutoCleanup: () -> Unit,
    onSignOut: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var expiredTriggered by remember(expiresAtMs) { mutableStateOf(false) }

    LaunchedEffect(Unit) { visible = true }

    LaunchedEffect(expiresAtMs) {
        while (true) {
            val current = System.currentTimeMillis()
            nowMs = current
            if (expiresAtMs > 0L && current >= expiresAtMs && !expiredTriggered) {
                expiredTriggered = true
                onExpiredAutoCleanup()
                break
            }
            delay(1000L)
        }
    }

    val remainingMs = if (expiresAtMs > 0L) (expiresAtMs - nowMs).coerceAtLeast(0L) else 0L
    val countdownText = if (expiresAtMs > 0L) formatCountdownHms(remainingMs) else "--:--:--"

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A1013)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gateBackgroundBrush())
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.96f, animationSpec = tween(260))
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF111D22))
                        .border(1.dp, Color(0xFF1E333C), RoundedCornerShape(22.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color(0x26F59E0B))
                            .border(1.dp, Color(0x55F59E0B), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.HourglassTop,
                            contentDescription = localizedText("Menunggu Persetujuan", "Pending Approval"),
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Text(
                        text = localizedText("Menunggu Persetujuan Akses", "Pending Access Approval"),
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (userName.isNotBlank()) {
                            Text(
                                text = userName,
                                color = Color(0xFFE2E8F0),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                        Text(
                            text = userEmail,
                            color = TealLight,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }

                    Text(
                        text = localizedText(
                            "Akun Anda belum terdaftar pada undangan resmi dan saat ini berada di antrean persetujuan Creator Web SIMLAB.",
                            "Your account is not listed in official invitations yet and is currently in the SIMLAB Creator Web approval queue."
                        ),
                        color = Color(0xFF94A3B8),
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0D171C))
                            .border(1.dp, Color(0xFF233A45), RoundedCornerShape(14.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = localizedText("Batas Waktu Persetujuan (24 Jam)", "Approval Time Limit (24 Hours)"),
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = if (isExpiring) localizedText("Membersihkan...", "Cleaning up...") else countdownText,
                                color = if (remainingMs <= 3_600_000L) Color(0xFFEF4444) else Color(0xFFF59E0B),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.5.sp,
                                modifier = Modifier.testTag("txt_pending_countdown")
                            )
                            Text(
                                text = localizedText(
                                    "Jika tidak disetujui dalam 24 jam, permintaan otomatis dibatalkan dan akun ini akan dihapus.",
                                    "If not approved within 24 hours, the request will be automatically cancelled and this account will be removed."
                                ),
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x2014B8A6))
                                .border(1.dp, Color(0x4014B8A6), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = statusMessage,
                                color = TealLight,
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Button(
                        onClick = onRefreshStatus,
                        enabled = !isRefreshing && !isExpiring,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TealDark,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_refresh_approval_status")
                    ) {
                        if (isRefreshing || isExpiring) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isExpiring) {
                                    localizedText("Memproses Pembatalan...", "Processing Cancellation...")
                                } else {
                                    localizedText("Memeriksa Status...", "Checking Status...")
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = localizedText("Segarkan Status", "Refresh Status"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        enabled = !isExpiring && !isSigningOut,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_pending_sign_out")
                    ) {
                        if (isSigningOut) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color(0xFFCBD5E1),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = localizedText("Sedang keluar...", "Signing out..."),
                                color = Color(0xFFE2E8F0),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = Color(0xFFCBD5E1),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = localizedText("Keluar dari Akun", "Sign Out"),
                                color = Color(0xFFE2E8F0),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RejectedAccountScreen(
    userEmail: String,
    reason: String? = null,
    isSigningOut: Boolean = false,
    onSignOut: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A1013)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gateBackgroundBrush())
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF111D22))
                    .border(1.dp, Color(0x55EF4444), RoundedCornerShape(22.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(Color(0x26EF4444)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GppBad,
                        contentDescription = localizedText("Akses Ditolak", "Access Denied"),
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = localizedText("Permintaan Akses Dibatalkan", "Access Request Cancelled"),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                if (userEmail.isNotBlank()) {
                    Text(
                        text = userEmail,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = reason?.takeIf { it.isNotBlank() }
                        ?: localizedText(
                            "Permintaan akses ditolak atau telah melewati batas waktu 24 jam sehingga akun dibersihkan dari sistem.",
                            "The access request was rejected or exceeded the 24-hour limit, so the account was removed from the system."
                        ),
                    color = Color(0xFF94A3B8),
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onSignOut,
                    enabled = !isSigningOut,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_rejected_sign_out")
                ) {
                    if (isSigningOut) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(localizedText("Sedang keluar...", "Signing out..."), fontWeight = FontWeight.Bold)
                    } else {
                        Text(localizedText("Kembali ke Halaman Masuk", "Back to Sign In"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun TamperedAppScreen(
    reason: String
) {
    TamperedAppScreen(
        integrityStatus = AppIntegrityStatus(
            isTrusted = false,
            reason = reason
        )
    )
}

@Composable
fun TamperedAppScreen(
    integrityStatus: AppIntegrityStatus
) {
    val context = LocalContext.current
    val lang = com.example.ui.theme.LocalAppLanguage.current
    val headlineText = when (integrityStatus.failureReason) {
        com.example.util.AppIntegrityFailureReason.MISSING_BUILD_CERTIFICATE ->
            com.example.ui.theme.SimlabStrings.pick(
                lang,
                "Sertifikat rilis tidak dikonfigurasi saat build",
                "Release certificate not configured at build time"
            )
        com.example.util.AppIntegrityFailureReason.SIGNATURE_MISMATCH ->
            com.example.ui.theme.SimlabStrings.pick(
                lang,
                "Tanda tangan tidak cocok",
                "Signing certificate mismatch"
            )
        com.example.util.AppIntegrityFailureReason.MISSING_PACKAGE_SIGNATURE ->
            com.example.ui.theme.SimlabStrings.pick(
                lang,
                "Tanda tangan paket APK tidak ditemukan",
                "APK package signature not found"
            )
        com.example.util.AppIntegrityFailureReason.NONE ->
            localizedText("Integritas Aplikasi Tidak Valid", "Invalid App Integrity")
    }
    val detailText = when (integrityStatus.failureReason) {
        com.example.util.AppIntegrityFailureReason.MISSING_BUILD_CERTIFICATE ->
            com.example.ui.theme.SimlabStrings.pick(
                lang,
                "Variabel RELEASE_CERT_SHA256 kosong saat build rilis dijalankan. Aplikasi rilis harus dibangun melalui CI dengan sertifikat resmi.",
                "RELEASE_CERT_SHA256 was empty during the release build. Release builds must be compiled through CI with the official signing certificate."
            )
        com.example.util.AppIntegrityFailureReason.SIGNATURE_MISMATCH ->
            com.example.ui.theme.SimlabStrings.pick(
                lang,
                "Tanda tangan APK terpasang tidak sesuai dengan sertifikat rilis resmi SIMLAB atau ditandatangani dengan keystore berbeda.",
                "The installed APK signature does not match the official SIMLAB release certificate or was signed with a different keystore."
            )
        else -> integrityStatus.reason.ifBlank {
            localizedText(
                "Paket aplikasi ini tidak sesuai dengan tanda tangan rilis resmi SIMLAB.",
                "This application package does not match the official SIMLAB release signature."
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A1013)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gateBackgroundBrush())
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF111D22))
                    .border(1.dp, Color(0x55EF4444), RoundedCornerShape(22.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(Color(0x26EF4444)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = localizedText("Integritas Aplikasi", "App Integrity"),
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = localizedText("Integritas Aplikasi Tidak Valid", "Invalid App Integrity"),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x26EF4444))
                        .border(1.dp, Color(0x55EF4444), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = headlineText,
                        color = Color(0xFFFCA5A5),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("txt_integrity_headline")
                    )
                }
                Text(
                    text = detailText,
                    color = Color(0xFF94A3B8),
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                if (integrityStatus.expectedSha256Prefix.isNotBlank() || integrityStatus.installedSha256Prefix.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0D171C))
                            .border(1.dp, Color(0xFF233A45), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${com.example.ui.theme.SimlabStrings.pick(lang, "SHA-256 diharapkan (12 awal)", "Expected SHA-256 (first 12)")}: ${integrityStatus.expectedSha256Prefix.ifBlank { "-" }}",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.5.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            modifier = Modifier.testTag("txt_integrity_expected_prefix")
                        )
                        Text(
                            text = "${com.example.ui.theme.SimlabStrings.pick(lang, "SHA-256 terpasang (12 awal)", "Installed SHA-256 (first 12)")}: ${integrityStatus.installedSha256Prefix.ifBlank { "-" }}",
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.5.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            modifier = Modifier.testTag("txt_integrity_installed_prefix")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        runCatching {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("${com.example.BuildConfig.GITHUB_REPO_URL}/releases")
                            )
                            context.startActivity(intent)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TealDark,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_open_official_release")
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(localizedText("Unduh APK Resmi SIMLAB", "Download Official SIMLAB APK"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
