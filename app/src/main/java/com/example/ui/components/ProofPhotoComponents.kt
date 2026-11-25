package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.ui.theme.TealDark
import com.example.util.ProofPhotoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProofPhotoPickerCard(
    proofPhotoBase64: String,
    proofPhotoCapturedAt: String,
    isRequired: Boolean = true,
    isEditMode: Boolean = false,
    onPhotoSelected: (base64: String, capturedAt: String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val bitmap = rememberAsyncBase64ImageBitmap(proofPhotoBase64)
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showZoomPreview by remember { mutableStateOf(false) }
    var isCompressing by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isCompressing = true
            coroutineScope.launch {
                val res = withContext(Dispatchers.IO) {
                    ProofPhotoUtils.compressUriToBase64(context, uri)
                }
                isCompressing = false
                res.onSuccess { (b64, ts) ->
                    onPhotoSelected(b64, ts)
                    Toast.makeText(context, "Foto bukti peminjam berhasil dilampirkan.", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Gagal memproses foto: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            isCompressing = true
            coroutineScope.launch {
                val res = withContext(Dispatchers.IO) {
                    ProofPhotoUtils.compressUriToBase64(context, uri)
                }
                isCompressing = false
                res.onSuccess { (b64, ts) ->
                    onPhotoSelected(b64, ts)
                    Toast.makeText(context, "Foto bukti kamera berhasil disimpan.", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Gagal memproses foto kamera: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        if (granted) {
            val uri = ProofPhotoUtils.createCameraTempImageUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(
                context,
                "Izin kamera ditolak. Anda tetap dapat memilih foto bukti dari Galeri.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (bitmap != null) Color(0x1210B981)
                else if (isRequired) Color(0x12D97706)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            )
            .border(
                width = 1.dp,
                color = if (bitmap != null) Color(0xFF10B981).copy(alpha = 0.6f)
                else if (isRequired) Color(0xFFD97706).copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (bitmap != null) Icons.Default.VerifiedUser else Icons.Default.CameraAlt,
                contentDescription = null,
                tint = if (bitmap != null) Color(0xFF059669) else Color(0xFFD97706),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isRequired && bitmap == null) {
                    "Foto Bukti Peminjam (Wajib)"
                } else {
                    "Foto Bukti Peminjam (Permanen)"
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (bitmap != null) Color(0xFF059669) else MaterialTheme.colorScheme.onSurface
            )
        }

        AnimatedVisibility(visible = isCompressing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                Text("Mengoptimalkan foto bukti...", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (bitmap != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showZoomPreview = true }
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Pratinjau foto bukti peminjam",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(140.dp)
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Perbesar", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Text(
                text = if (proofPhotoCapturedAt.isNotBlank()) {
                    "Tersimpan permanen ($proofPhotoCapturedAt) • Tidak terhapus kecuali data dihapus"
                } else {
                    "Foto bukti tersimpan permanen di Firestore & ikut terekspor ke Excel"
                },
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = if (isEditMode) {
                    "Belum ada foto bukti pada data ini. Unggah foto peminjam agar tersimpan permanen."
                } else {
                    "Ambil foto peminjam / kartu identitas. Foto tersimpan permanen di cloud & terlampir di Excel."
                },
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val hasCamPerm = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasCamPerm) {
                        val uri = ProofPhotoUtils.createCameraTempImageUri(context)
                        pendingCameraUri = uri
                        cameraLauncher.launch(uri)
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                enabled = !isCompressing,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_proof_camera"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "Ambil Foto Kamera", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (bitmap != null) "Foto Ulang" else "Kamera", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            Button(
                onClick = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                enabled = !isCompressing,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_proof_gallery"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = "Pilih Foto Galeri", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (bitmap != null) "Ganti Galeri" else "Galeri", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showZoomPreview && bitmap != null) {
        Dialog(onDismissRequest = { showZoomPreview = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Bukti Foto Peminjam", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Image(
                    bitmap = bitmap,
                    contentDescription = "Foto bukti peminjam ukuran penuh",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 380.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                if (proofPhotoCapturedAt.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Diunggah: $proofPhotoCapturedAt", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { showZoomPreview = false }) {
                    Text("Tutup")
                }
            }
        }
    }
}

@Composable
fun ProofPhotoViewerCard(
    proofPhotoBase64: String,
    proofPhotoCapturedAt: String
) {
    val bitmap = rememberAsyncBase64ImageBitmap(proofPhotoBase64)
    var showZoom by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (bitmap != null) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (bitmap != null) Color(0xFF059669) else Color(0xFFD97706),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = if (bitmap != null) "Bukti Foto Peminjam (Permanen)" else "Belum Ada Foto Bukti",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (bitmap != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showZoom = true }
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Foto bukti peminjam",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(150.dp)
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Perbesar", color = Color.White, fontSize = 9.sp)
                }
            }
            if (proofPhotoCapturedAt.isNotBlank()) {
                Text(
                    text = "Diunggah: $proofPhotoCapturedAt",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Text(
                text = "Data ini dibuat sebelum fitur wajib foto bukti atau belum dilampiri foto.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showZoom && bitmap != null) {
        Dialog(onDismissRequest = { showZoom = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Bukti Foto Peminjam", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Image(
                    bitmap = bitmap,
                    contentDescription = "Foto bukti peminjam ukuran penuh",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 380.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                if (proofPhotoCapturedAt.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Diunggah: $proofPhotoCapturedAt", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { showZoom = false }) {
                    Text("Tutup")
                }
            }
        }
    }
}

@Composable
fun ProofPhotoBadge(hasPhoto: Boolean) {
    Row(
        modifier = Modifier
            .background(
                color = if (hasPhoto) Color(0x1810B981) else Color(0x1894A3B8),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CameraAlt,
            contentDescription = null,
            tint = if (hasPhoto) Color(0xFF059669) else Color(0xFF64748B),
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = if (hasPhoto) "Foto Bukti" else "No Foto",
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (hasPhoto) Color(0xFF059669) else Color(0xFF64748B)
        )
    }
}
