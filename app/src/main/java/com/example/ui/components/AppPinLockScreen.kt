package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.data.repository.PinVerificationResult
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import com.example.util.BiometricLockHelper
import kotlinx.coroutines.delay

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AppPinLockScreen(
    userEmail: String,
    appTitle: String = "SIMLAB",
    biometricUnlockEnabled: Boolean = false,
    pinLockedUntilMs: Long = 0L,
    onVerifyPin: suspend (String) -> Boolean,
    onVerifyPinDetailed: (suspend (String) -> PinVerificationResult)? = null,
    onUnlocked: () -> Unit,
    onSignOutRequested: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val performHaptic = rememberAppHaptic()
    val fragmentActivity = remember(context) { context.findFragmentActivity() }
    val activityWindow = remember(context) { context.findActivity()?.window }

    DisposableEffect(activityWindow) {
        val window = activityWindow
        val hadFlagSecure = if (window != null) {
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        } else {
            true
        }
        if (window != null && !hadFlagSecure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (window != null && !hadFlagSecure) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    val biometricReady = remember(context, biometricUnlockEnabled, fragmentActivity) {
        biometricUnlockEnabled && fragmentActivity != null && BiometricLockHelper.canUseBiometric(context)
    }

    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var autoBiometricLaunched by remember { mutableStateOf(false) }
    var activeLockedUntilMs by remember(pinLockedUntilMs) { mutableLongStateOf(pinLockedUntilMs) }
    var remainingLockoutSec by remember { mutableLongStateOf(0L) }

    LaunchedEffect(activeLockedUntilMs) {
        while (true) {
            val remainingMs = activeLockedUntilMs - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                remainingLockoutSec = 0L
                break
            }
            remainingLockoutSec = (remainingMs + 999L) / 1000L
            delay(500L)
        }
    }

    val isLockedOut = remainingLockoutSec > 0L

    val launchBiometricPrompt = {
        val activity = fragmentActivity
        if (activity != null && biometricReady && !isLockedOut) {
            BiometricLockHelper.showPrompt(
                activity = activity,
                language = lang,
                onSuccess = {
                    performHaptic(HapticFeedbackType.LongPress)
                    errorMessage = null
                    onUnlocked()
                },
                onUsePinFallback = { /* User stays on PIN keypad */ },
                onError = { msg -> errorMessage = msg }
            )
        }
    }

    LaunchedEffect(biometricReady, isLockedOut) {
        if (biometricReady && !isLockedOut && !autoBiometricLaunched) {
            autoBiometricLaunched = true
            launchBiometricPrompt()
        }
    }

    BackHandler(enabled = true) { /* Consume back press while app is locked */ }

    LaunchedEffect(enteredPin, lang, isLockedOut) {
        if (enteredPin.length == 6 && !isVerifying && !isLockedOut) {
            isVerifying = true
            val result = if (onVerifyPinDetailed != null) {
                onVerifyPinDetailed(enteredPin)
            } else {
                if (onVerifyPin(enteredPin)) {
                    PinVerificationResult.Success
                } else {
                    PinVerificationResult.Failed(failedAttempts = 1, lockedUntilMs = 0L)
                }
            }
            isVerifying = false
            when (result) {
                PinVerificationResult.Success -> {
                    errorMessage = null
                    performHaptic(HapticFeedbackType.LongPress)
                    onUnlocked()
                }
                is PinVerificationResult.LockedOut -> {
                    performHaptic(HapticFeedbackType.LongPress)
                    activeLockedUntilMs = result.lockedUntilMs
                    val secs = ((result.remainingMs + 999L) / 1000L).coerceAtLeast(1L)
                    errorMessage = SimlabStrings.pick(
                        lang,
                        "Terlalu banyak percobaan gagal. Coba lagi dalam $secs dtk.",
                        "Too many failed attempts. Try again in ${secs}s."
                    )
                    enteredPin = ""
                }
                is PinVerificationResult.Failed -> {
                    performHaptic(HapticFeedbackType.LongPress)
                    if (result.lockedUntilMs > System.currentTimeMillis()) {
                        activeLockedUntilMs = result.lockedUntilMs
                        val secs = ((result.lockedUntilMs - System.currentTimeMillis() + 999L) / 1000L).coerceAtLeast(1L)
                        errorMessage = SimlabStrings.pick(
                            lang,
                            "PIN salah ${result.failedAttempts}x. Kunci sementara $secs dtk.",
                            "Incorrect PIN ${result.failedAttempts}x. Temporarily locked for ${secs}s."
                        )
                    } else {
                        errorMessage = SimlabStrings.pick(
                            lang,
                            "PIN salah. Silakan coba lagi.",
                            "Incorrect PIN. Please try again."
                        )
                    }
                    enteredPin = ""
                }
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_pin_lock_overlay"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(primary.copy(alpha = 0.14f))
                        .border(1.5.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = localizedText("Kunci Aplikasi", "App Lock"),
                        tint = primary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Text(
                    text = localizedText("Masukkan PIN $appTitle", "Enter $appTitle PIN"),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                if (userEmail.isNotBlank()) {
                    Text(
                        text = userEmail,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(6) { index ->
                        val filled = index < enteredPin.length
                        val dotColor by animateColorAsState(
                            targetValue = if (filled) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            animationSpec = tween(140),
                            label = "pin_dot_$index"
                        )
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (filled) dotColor else MaterialTheme.colorScheme.surface)
                                .border(2.dp, dotColor, CircleShape)
                        )
                    }
                }

                if (isLockedOut) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Terlalu banyak percobaan gagal. Coba lagi dalam ${remainingLockoutSec} dtk.",
                            "Too many failed attempts. Try again in ${remainingLockoutSec}s."
                        ),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("text_pin_lockout_timer")
                    )
                } else if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Column(
                modifier = Modifier.widthIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        rowDigits.forEach { digit ->
                            PinDigitButton(
                                digit = digit,
                                enabled = !isVerifying && !isLockedOut && enteredPin.length < 6,
                                onClick = {
                                    performHaptic(HapticFeedbackType.TextHandleMove)
                                    errorMessage = null
                                    enteredPin += digit
                                }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (biometricReady) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(primary.copy(alpha = 0.12f))
                                .border(1.dp, primary.copy(alpha = 0.45f), CircleShape)
                                .clickable(enabled = !isVerifying && !isLockedOut) {
                                    performHaptic(HapticFeedbackType.TextHandleMove)
                                    launchBiometricPrompt()
                                }
                                .testTag("pin_key_biometric"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = localizedText("Buka dengan Biometrik", "Unlock with Biometrics"),
                                tint = primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(64.dp))
                    }
                    PinDigitButton(
                        digit = "0",
                        enabled = !isVerifying && !isLockedOut && enteredPin.length < 6,
                        onClick = {
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            errorMessage = null
                            enteredPin += "0"
                        }
                    )
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isVerifying && !isLockedOut && enteredPin.isNotEmpty()) {
                                performHaptic(HapticFeedbackType.TextHandleMove)
                                enteredPin = enteredPin.dropLast(1)
                            }
                            .testTag("pin_key_backspace"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = localizedText("Hapus Digit", "Delete Digit"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            TextButton(
                onClick = onSignOutRequested,
                modifier = Modifier.testTag("btn_pin_sign_out")
            ) {
                Text(
                    text = localizedText("Lupa PIN? Keluar Akun", "Forgot PIN? Sign Out"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun PinDigitButton(
    digit: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("pin_key_$digit"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = digit,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
