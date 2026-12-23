package com.example.ui.components.documents

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import com.example.data.model.reporting.ReportVerificationRecord
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.TealDark
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

enum class DeliveryActionKind {
    SHARE,
    EXTERNAL_OPEN
}

data class PendingDeliveryPrompt(
    val kind: DeliveryActionKind,
    val targetPackage: String,
    val targetLabel: String,
    val verificationCode: String = "",
    val requestTag: String = ""
)

/**
 * Tracks the external app chosen from Android's system chooser (via [Intent.EXTRA_CHOSEN_COMPONENT])
 * or launched directly so the UI can ask the user to confirm delivery/opening upon returning.
 */
object ChosenComponentTracker {
    const val EXTRA_KIND = "extra_simlab_delivery_kind"
    const val EXTRA_VERIFICATION_CODE = "extra_simlab_verification_code"
    const val EXTRA_REQUEST_TAG = "extra_simlab_request_tag"

    private val requestCodeGen = AtomicInteger(4100)
    private val _pendingPrompt = MutableStateFlow<PendingDeliveryPrompt?>(null)
    val pendingPrompt: StateFlow<PendingDeliveryPrompt?> = _pendingPrompt.asStateFlow()

    fun createIntentSender(
        context: Context,
        kind: DeliveryActionKind,
        verificationCode: String = "",
        requestTag: String = ""
    ): IntentSender {
        val callbackIntent = Intent(context, ChosenComponentReceiver::class.java).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_KIND, kind.name)
            putExtra(EXTRA_VERIFICATION_CODE, verificationCode.trim().uppercase())
            putExtra(EXTRA_REQUEST_TAG, requestTag)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(
            context.applicationContext,
            requestCodeGen.incrementAndGet(),
            callbackIntent,
            flags
        )
        return pi.intentSender
    }

    fun recordDirectLaunch(
        context: Context,
        kind: DeliveryActionKind,
        targetPackage: String,
        targetLabel: String? = null,
        verificationCode: String = "",
        requestTag: String = ""
    ) {
        val cleanPkg = targetPackage.trim()
        val label = targetLabel?.trim().takeUnless { it.isNullOrBlank() }
            ?: resolveAppLabel(context, cleanPkg)
        _pendingPrompt.value = PendingDeliveryPrompt(
            kind = kind,
            targetPackage = cleanPkg,
            targetLabel = label,
            verificationCode = verificationCode.trim().uppercase(),
            requestTag = requestTag
        )
    }

    internal fun onComponentChosen(prompt: PendingDeliveryPrompt) {
        _pendingPrompt.value = prompt
    }

    fun clearPrompt() {
        _pendingPrompt.value = null
    }

    fun resolveAppLabel(context: Context, packageName: String): String {
        if (packageName.isBlank()) return "Aplikasi Lain"
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString().trim().ifBlank { packageName }
        }.getOrDefault(packageName)
    }

    fun formatDeliveryTargetForStorage(targetLabel: String, targetPackage: String): String {
        val cleanLabel = targetLabel.trim()
        val cleanPkg = targetPackage.trim()
        return when {
            cleanLabel.isNotBlank() && cleanPkg.isNotBlank() && !cleanLabel.equals(cleanPkg, ignoreCase = true) ->
                "$cleanLabel ($cleanPkg)"
            cleanLabel.isNotBlank() -> cleanLabel
            cleanPkg.isNotBlank() -> cleanPkg
            else -> ReportVerificationRecord.TARGET_DEVICE_STORAGE
        }.take(120)
    }
}

class ChosenComponentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val component = IntentCompat.getParcelableExtra(
            intent,
            Intent.EXTRA_CHOSEN_COMPONENT,
            ComponentName::class.java
        ) ?: return
        val pkg = component.packageName.trim()
        if (pkg.isBlank() || pkg == context.packageName) return
        val kindRaw = intent.getStringExtra(ChosenComponentTracker.EXTRA_KIND).orEmpty()
        val kind = DeliveryActionKind.entries.firstOrNull { it.name == kindRaw } ?: DeliveryActionKind.SHARE
        val code = intent.getStringExtra(ChosenComponentTracker.EXTRA_VERIFICATION_CODE).orEmpty().trim().uppercase()
        val tag = intent.getStringExtra(ChosenComponentTracker.EXTRA_REQUEST_TAG).orEmpty()
        val label = ChosenComponentTracker.resolveAppLabel(context, pkg)
        ChosenComponentTracker.onComponentChosen(
            PendingDeliveryPrompt(
                kind = kind,
                targetPackage = pkg,
                targetLabel = label,
                verificationCode = code,
                requestTag = tag
            )
        )
    }
}

/**
 * Unified 4-state exit confirmation dialog for both [UniversalDocumentViewerDialog]
 * and post-generation [PrintReportDialog].
 */
@Composable
fun DocumentExitConfirmationDialog(
    isDirty: Boolean,
    needsDeviceSave: Boolean,
    hasPendingVerification: Boolean,
    isOfficialVerifiedReport: Boolean = false,
    isBusy: Boolean = false,
    onCancel: () -> Unit,
    onSaveAction: () -> Unit,
    onConfirmExit: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val title = when {
        isDirty && needsDeviceSave -> SimlabStrings.pick(
            lang,
            "Perubahan & Berkas Belum Disimpan",
            "Unsaved Changes & File Not Saved"
        )
        isDirty -> SimlabStrings.pick(
            lang,
            "Perubahan Belum Disimpan",
            "Unsaved Changes"
        )
        needsDeviceSave -> SimlabStrings.pick(
            lang,
            "Dokumen Belum Disimpan ke Perangkat",
            "Document Not Saved to Device"
        )
        else -> SimlabStrings.pick(
            lang,
            "Keluar dari Dokumen?",
            "Exit Document?"
        )
    }

    val bodyText = when {
        isDirty && needsDeviceSave -> buildString {
            append(
                SimlabStrings.pick(
                    lang,
                    "Anda memiliki perubahan edit yang belum disimpan dan berkas ini belum disimpan ke penyimpanan perangkat.",
                    "You have unsaved edits and this file has not been saved to device storage yet."
                )
            )
            if (hasPendingVerification) {
                append("\n\n")
                append(
                    SimlabStrings.pick(
                        lang,
                        "Jika keluar tanpa menyimpan atau mengonfirmasi pengiriman, kode verifikasi sementara (PENDING) akan dihapus dari database.",
                        "Exiting without saving or confirming delivery will delete its pending verification code from the database."
                    )
                )
            }
            if (isOfficialVerifiedReport) {
                append("\n\n")
                append(
                    SimlabStrings.pick(
                        lang,
                        "Catatan: Menyimpan hasil edit akan mengubah isi berkas sehingga hash SHA-256 tidak lagi cocok dengan laporan resmi asli.",
                        "Note: Saving edits changes file bytes so its SHA-256 hash will no longer match the original official report."
                    )
                )
            }
        }
        isDirty -> buildString {
            append(
                SimlabStrings.pick(
                    lang,
                    "Anda memiliki perubahan yang belum disimpan. Simpan terlebih dahulu sebelum keluar?",
                    "You have unsaved changes. Would you like to save before exiting?"
                )
            )
            if (isOfficialVerifiedReport) {
                append("\n\n")
                append(
                    SimlabStrings.pick(
                        lang,
                        "Catatan: Menyimpan hasil edit pada laporan resmi akan menghasilkan salinan yang SHA-256-nya berbeda dari dokumen asli.",
                        "Note: Saving edits to an official report produces a copy whose SHA-256 differs from the original document."
                    )
                )
            }
        }
        needsDeviceSave -> buildString {
            append(
                SimlabStrings.pick(
                    lang,
                    "Dokumen ini belum disimpan ke penyimpanan perangkat atau dikonfirmasi terkirim/terbuka di aplikasi lain.",
                    "This document has not been saved to device storage or confirmed sent/opened in another app yet."
                )
            )
            if (hasPendingVerification) {
                append("\n\n")
                append(
                    SimlabStrings.pick(
                        lang,
                        "Jika Anda keluar sekarang, kode verifikasi sementara (PENDING) akan dihapus dari database agar tidak menumpuk data kosong.",
                        "If you exit now, its pending verification code will be deleted from the database."
                    )
                )
            }
        }
        else -> SimlabStrings.pick(
            lang,
            "Apakah Anda yakin ingin keluar dari tampilan dokumen ini?",
            "Are you sure you want to close this document?"
        )
    }

    val saveButtonLabel = when {
        isDirty && needsDeviceSave -> SimlabStrings.pick(lang, "Simpan Perubahan & File", "Save Changes & File")
        isDirty -> SimlabStrings.save(lang)
        needsDeviceSave -> SimlabStrings.pick(lang, "Simpan ke Perangkat", "Save to Device")
        else -> ""
    }

    val exitButtonLabel = when {
        hasPendingVerification && needsDeviceSave -> SimlabStrings.pick(lang, "Hapus Verifikasi & Keluar", "Delete Code & Exit")
        isDirty || needsDeviceSave -> SimlabStrings.pick(lang, "Buang & Keluar", "Discard & Exit")
        else -> SimlabStrings.pick(lang, "Keluar", "Exit")
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onCancel() },
        icon = {
            Icon(
                imageVector = if (isDirty || needsDeviceSave) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (isDirty || needsDeviceSave) StatusAmberText else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Text(
                text = bodyText,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isDirty || needsDeviceSave) {
                    Button(
                        enabled = !isBusy,
                        onClick = onSaveAction,
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_exit_dialog_save")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(saveButtonLabel, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_exit_dialog_cancel")
                        ) {
                            Text(SimlabStrings.cancel(lang))
                        }
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = onConfirmExit,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_exit_dialog_discard")
                        ) {
                            if (hasPendingVerification && needsDeviceSave) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = exitButtonLabel,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_exit_dialog_cancel")
                        ) {
                            Text(SimlabStrings.cancel(lang))
                        }
                        Button(
                            enabled = !isBusy,
                            onClick = onConfirmExit,
                            colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_exit_dialog_confirm")
                        ) {
                            Text(exitButtonLabel, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        dismissButton = {}
    )
}

@Composable
fun DeliveryConfirmationDialog(
    prompt: PendingDeliveryPrompt,
    isBusy: Boolean = false,
    onNotYet: () -> Unit,
    onConfirm: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val actionVerbId = if (prompt.kind == DeliveryActionKind.SHARE) {
        "benar-benar terkirim"
    } else {
        "berhasil terbuka"
    }
    val actionVerbEn = if (prompt.kind == DeliveryActionKind.SHARE) {
        "actually sent"
    } else {
        "successfully opened"
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onNotYet() },
        icon = {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = TealDark
            )
        },
        title = {
            Text(
                text = SimlabStrings.pick(
                    lang,
                    if (prompt.kind == DeliveryActionKind.SHARE) "Konfirmasi Pengiriman Dokumen"
                    else "Konfirmasi Buka di Aplikasi Lain",
                    if (prompt.kind == DeliveryActionKind.SHARE) "Confirm Document Sent"
                    else "Confirm External App Open"
                ),
                fontWeight = FontWeight.Bold,
                fontSize = 16.5.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Anda memilih aplikasi \"${prompt.targetLabel}\". Apakah dokumen sudah $actionVerbId di aplikasi tersebut?",
                        "You selected \"${prompt.targetLabel}\". Was the document $actionVerbEn in that app?"
                    ),
                    fontSize = 13.sp
                )
                if (prompt.verificationCode.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Jika Anda memilih Ya, kode verifikasi ${prompt.verificationCode} akan diaktifkan menjadi ACTIVE.",
                                "Selecting Yes activates verification code ${prompt.verificationCode} as ACTIVE."
                            ),
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_confirm_delivery_yes")
            ) {
                Text(SimlabStrings.pick(lang, "Ya, Konfirmasi", "Yes, Confirm"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                onClick = onNotYet,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_confirm_delivery_no")
            ) {
                Text(SimlabStrings.pick(lang, "Belum / Batal", "Not Yet / Cancel"))
            }
        }
    )
}
