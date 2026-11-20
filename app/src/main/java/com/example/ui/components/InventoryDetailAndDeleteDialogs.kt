package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Asset
import com.example.data.model.EquipmentLoan
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight

@Composable
fun AssetDetailDialog(
    asset: Asset,
    activeLoans: List<EquipmentLoan> = emptyList(),
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = TealLight)
                Text("Detail & Spesifikasi Aset", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.QrCode2, contentDescription = "QR Code", modifier = Modifier.size(80.dp), tint = TealLight)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = asset.code,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                DetailRow(label = "Nama Barang", value = asset.name)
                DetailRow(label = "Laboratorium", value = "Lab ${asset.labId}")
                DetailRow(label = "Kategori", value = asset.categoryName.ifBlank { "Alat Lab" })
                DetailRow(label = "Merk & Tipe", value = "${asset.brand} ${asset.model}".ifBlank { "-" })
                DetailRow(label = "Kondisi Fisik Utama", value = asset.assetCondition.displayName)
                DetailRow(
                    label = "Rincian Kondisi Unit",
                    value = "Baik: ${asset.effectiveGoodCount()}, R.Ringan: ${asset.effectiveMinorDamageCount()}, R.Berat: ${asset.effectiveHeavyDamageCount()}, Hilang: ${asset.effectiveLostCount()}"
                )
                DetailRow(label = "Status Operasional", value = asset.assetStatus.displayName)
                DetailRow(label = "Ketersediaan Stok", value = "${asset.availableStock} tersedia dari total ${asset.totalStock} unit")
                DetailRow(label = "Sedang Dipinjam", value = "${asset.borrowedCount(activeLoans)} unit")

                if (asset.notes.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x20F59E0B))
                            .padding(10.dp)
                    ) {
                        Column {
                            Text("Catatan Pemeliharaan:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                            Text(asset.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (canEdit) {
                Button(onClick = onEdit, colors = ButtonDefaults.buttonColors(containerColor = TealDark)) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ubah Data Ini")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
fun DeleteAssetConfirmDialog(
    asset: Asset,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus Aset Inventaris?", fontWeight = FontWeight.Bold) },
        text = {
            Text("Apakah Anda yakin ingin menghapus aset \"${asset.name}\" (${asset.code}) dari inventaris Lab ${asset.labId}? Tindakan ini akan menghapus data aset dari sistem.")
        },
        confirmButton = {
            Button(onClick = onConfirmDelete, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))) {
                Text("Hapus")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
