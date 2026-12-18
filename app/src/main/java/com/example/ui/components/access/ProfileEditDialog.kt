package com.example.ui.components.access

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.access.UserProfile
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark

@Composable
fun EditFullProfileDialog(
    user: UserProfile,
    onDismiss: () -> Unit,
    onSubmit: (name: String, phone: String, position: String, nipNim: String, username: String, address: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    var name by remember { mutableStateOf(user.name) }
    var username by remember { mutableStateOf(user.username) }
    var nipNim by remember { mutableStateOf(user.nipNim) }
    var position by remember { mutableStateOf(user.position) }
    var phone by remember { mutableStateOf(user.phone) }
    var address by remember { mutableStateOf(user.address) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                SimlabStrings.pick(lang, "Edit Profil Pengelola Lab", "Edit Lab Manager Profile"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(SimlabStrings.pick(lang, "Nama Lengkap", "Full Name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(SimlabStrings.pick(lang, "Username", "Username")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. pengelola_lab", "e.g. lab_manager")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nipNim,
                    onValueChange = { nipNim = it },
                    label = { Text(SimlabStrings.pick(lang, "NIP / NBM / NIM", "Employee / Student ID")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. 19850110 201101 1 002", "e.g. 19850110 201101 1 002")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = position,
                    onValueChange = { position = it },
                    label = { Text(SimlabStrings.pick(lang, "Jabatan / Unit Kerja", "Position / Work Unit")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. Guru Produktif / Teknisi Lab", "e.g. Vocational Teacher / Lab Technician")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(SimlabStrings.pick(lang, "Nomor WhatsApp / Kontak", "WhatsApp / Contact Number")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. 08123456789", "e.g. 08123456789")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(SimlabStrings.pick(lang, "Alamat Lengkap", "Full Address")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. Cileungsi, Bogor", "e.g. Cileungsi, Bogor")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(name, phone, position, nipNim, username, address) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text(SimlabStrings.save(lang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}
