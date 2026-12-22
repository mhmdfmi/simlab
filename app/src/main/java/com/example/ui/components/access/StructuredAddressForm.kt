package com.example.ui.components.access

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.access.AddressDetail
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.IndonesiaRegionRepository
import com.example.data.repository.shared.RegionItem
import com.example.domain.access.ProfileValidation
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings

@Composable
fun StructuredAddressForm(
    value: AddressDetail,
    onValueChange: (AddressDetail) -> Unit,
    errors: ProfileValidation.AddressFieldErrors = ProfileValidation.AddressFieldErrors(),
    legacyAddressReference: String = "",
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val isEnglish = lang == AppLanguage.ENGLISH

    var provinces by remember { mutableStateOf<List<RegionItem>>(emptyList()) }
    var regencies by remember { mutableStateOf<List<RegionItem>>(emptyList()) }
    var districts by remember { mutableStateOf<List<RegionItem>>(emptyList()) }
    var villages by remember { mutableStateOf<List<RegionItem>>(emptyList()) }

    var loadingProvinces by remember { mutableStateOf(false) }
    var loadingRegencies by remember { mutableStateOf(false) }
    var loadingDistricts by remember { mutableStateOf(false) }
    var loadingVillages by remember { mutableStateOf(false) }

    var regionError by remember { mutableStateOf<String?>(null) }
    var retryToken by remember { mutableIntStateOf(0) }
    var postalHint by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(retryToken) {
        loadingProvinces = true
        regionError = null
        IndonesiaRegionRepository.getProvinces(forceRefresh = retryToken > 0)
            .onSuccess { provinces = it }
            .onFailure {
                regionError = SimlabStrings.pick(
                    lang,
                    "Gagal memuat daftar provinsi. Periksa koneksi internet Anda.",
                    "Failed to load provinces. Please check your internet connection."
                )
            }
        loadingProvinces = false
    }

    LaunchedEffect(value.provinceId, retryToken) {
        if (value.provinceId.isBlank()) {
            regencies = emptyList()
            loadingRegencies = false
            return@LaunchedEffect
        }
        loadingRegencies = true
        regionError = null
        IndonesiaRegionRepository.getRegencies(value.provinceId, forceRefresh = retryToken > 0)
            .onSuccess { regencies = it }
            .onFailure {
                regencies = emptyList()
                regionError = SimlabStrings.pick(
                    lang,
                    "Gagal memuat daftar kabupaten/kota.",
                    "Failed to load regencies/cities."
                )
            }
        loadingRegencies = false
    }

    LaunchedEffect(value.regencyId, retryToken) {
        if (value.regencyId.isBlank()) {
            districts = emptyList()
            loadingDistricts = false
            return@LaunchedEffect
        }
        loadingDistricts = true
        regionError = null
        IndonesiaRegionRepository.getDistricts(value.regencyId, forceRefresh = retryToken > 0)
            .onSuccess { districts = it }
            .onFailure {
                districts = emptyList()
                regionError = SimlabStrings.pick(
                    lang,
                    "Gagal memuat daftar kecamatan.",
                    "Failed to load districts."
                )
            }
        loadingDistricts = false
    }

    LaunchedEffect(value.districtId, retryToken) {
        if (value.districtId.isBlank()) {
            villages = emptyList()
            loadingVillages = false
            return@LaunchedEffect
        }
        loadingVillages = true
        regionError = null
        IndonesiaRegionRepository.getVillages(value.districtId, forceRefresh = retryToken > 0)
            .onSuccess { villages = it }
            .onFailure {
                villages = emptyList()
                regionError = SimlabStrings.pick(
                    lang,
                    "Gagal memuat daftar kelurahan/desa.",
                    "Failed to load villages."
                )
            }
        loadingVillages = false
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = SimlabStrings.pick(
                    lang,
                    "Alamat Lengkap (Wajib • Data Kemendagri)",
                    "Full Address (Required • Kemendagri Data)"
                ),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            if (legacyAddressReference.isNotBlank() && !value.isComplete) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Alamat lama: $legacyAddressReference — mohon lengkapi dalam format wilayah di bawah.",
                            "Legacy address: $legacyAddressReference — please complete the structured fields below."
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            regionError?.let { errText ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = errText,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { retryToken += 1 },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_retry_regions")
                        ) {
                            Text(
                                text = SimlabStrings.pick(lang, "Coba Lagi", "Retry"),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            RegionDropdownField(
                label = SimlabStrings.pick(lang, "Provinsi *", "Province *"),
                selectedName = value.provinceName,
                selectedId = value.provinceId,
                items = provinces,
                isLoading = loadingProvinces,
                enabled = !loadingProvinces && provinces.isNotEmpty(),
                placeholder = if (loadingProvinces) {
                    SimlabStrings.pick(lang, "Memuat provinsi...", "Loading provinces...")
                } else {
                    SimlabStrings.pick(lang, "Pilih Provinsi", "Select Province")
                },
                errorMessage = errors.provinceError,
                testTag = "dropdown_address_province",
                onSelect = { item ->
                    postalHint = null
                    onValueChange(
                        value.copy(
                            provinceId = item.id,
                            provinceName = item.name,
                            regencyId = "",
                            regencyName = "",
                            districtId = "",
                            districtName = "",
                            villageId = "",
                            villageName = "",
                            postalCode = ""
                        )
                    )
                }
            )

            RegionDropdownField(
                label = SimlabStrings.pick(lang, "Kabupaten / Kota *", "Regency / City *"),
                selectedName = value.regencyName,
                selectedId = value.regencyId,
                items = regencies,
                isLoading = loadingRegencies,
                enabled = value.provinceId.isNotBlank() && !loadingRegencies && regencies.isNotEmpty(),
                placeholder = when {
                    value.provinceId.isBlank() -> SimlabStrings.pick(lang, "Pilih provinsi dahulu", "Select province first")
                    loadingRegencies -> SimlabStrings.pick(lang, "Memuat kabupaten/kota...", "Loading regencies...")
                    else -> SimlabStrings.pick(lang, "Pilih Kabupaten / Kota", "Select Regency / City")
                },
                errorMessage = errors.regencyError,
                testTag = "dropdown_address_regency",
                onSelect = { item ->
                    postalHint = null
                    onValueChange(
                        value.copy(
                            regencyId = item.id,
                            regencyName = item.name,
                            districtId = "",
                            districtName = "",
                            villageId = "",
                            villageName = "",
                            postalCode = ""
                        )
                    )
                }
            )

            RegionDropdownField(
                label = SimlabStrings.pick(lang, "Kecamatan *", "District *"),
                selectedName = value.districtName,
                selectedId = value.districtId,
                items = districts,
                isLoading = loadingDistricts,
                enabled = value.regencyId.isNotBlank() && !loadingDistricts && districts.isNotEmpty(),
                placeholder = when {
                    value.regencyId.isBlank() -> SimlabStrings.pick(lang, "Pilih kabupaten/kota dahulu", "Select regency first")
                    loadingDistricts -> SimlabStrings.pick(lang, "Memuat kecamatan...", "Loading districts...")
                    else -> SimlabStrings.pick(lang, "Pilih Kecamatan", "Select District")
                },
                errorMessage = errors.districtError,
                testTag = "dropdown_address_district",
                onSelect = { item ->
                    postalHint = null
                    onValueChange(
                        value.copy(
                            districtId = item.id,
                            districtName = item.name,
                            villageId = "",
                            villageName = "",
                            postalCode = ""
                        )
                    )
                }
            )

            RegionDropdownField(
                label = SimlabStrings.pick(lang, "Kelurahan / Desa *", "Village *"),
                selectedName = value.villageName,
                selectedId = value.villageId,
                items = villages,
                isLoading = loadingVillages,
                enabled = value.districtId.isNotBlank() && !loadingVillages && villages.isNotEmpty(),
                placeholder = when {
                    value.districtId.isBlank() -> SimlabStrings.pick(lang, "Pilih kecamatan dahulu", "Select district first")
                    loadingVillages -> SimlabStrings.pick(lang, "Memuat kelurahan/desa...", "Loading villages...")
                    else -> SimlabStrings.pick(lang, "Pilih Kelurahan / Desa", "Select Village")
                },
                errorMessage = errors.villageError,
                testTag = "dropdown_address_village",
                onSelect = { item ->
                    val autoPostal = item.postalCode.takeIf { it.matches(Regex("^[0-9]{5}$")) }
                    postalHint = if (autoPostal != null) {
                        if (isEnglish) {
                            "Auto-filled from village ($autoPostal), editable (5 digits)."
                        } else {
                            "Terisi otomatis dari kelurahan ($autoPostal), tetap dapat diubah (5 digit)."
                        }
                    } else {
                        if (isEnglish) {
                            "Postal code unavailable from API — enter manually (5 digits)."
                        } else {
                            "Kode pos tidak tersedia di API — silakan isi manual (5 digit)."
                        }
                    }
                    onValueChange(
                        value.copy(
                            villageId = item.id,
                            villageName = item.name,
                            postalCode = autoPostal ?: value.postalCode
                        )
                    )
                }
            )

            OutlinedTextField(
                value = value.postalCode,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(5)
                    onValueChange(value.copy(postalCode = digits))
                },
                label = { Text(SimlabStrings.pick(lang, "Kode Pos *", "Postal Code *")) },
                placeholder = { Text(SimlabStrings.pick(lang, "Otomatis / 5 digit", "Auto / 5 digits")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = errors.postalCodeError != null,
                supportingText = {
                    val text = errors.postalCodeError ?: postalHint ?: SimlabStrings.pick(
                        lang,
                        "Terisi otomatis jika tersedia, tetap bisa diubah manual (5 digit).",
                        "Auto-filled when available; editable (5 digits)."
                    )
                    Text(
                        text = text,
                        color = if (errors.postalCodeError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_address_postal_code")
            )

            OutlinedTextField(
                value = value.street,
                onValueChange = { onValueChange(value.copy(street = it.take(ProfileValidation.MAX_STREET_LENGTH))) },
                label = { Text(SimlabStrings.pick(lang, "Nama Jalan / Perumahan / Kampung *", "Street / Housing / Area *")) },
                placeholder = { Text(SimlabStrings.pick(lang, "mis. Jl. Raya Cileungsi - Jonggol", "e.g. Jl. Raya Cileungsi")) },
                singleLine = true,
                isError = errors.streetError != null,
                supportingText = errors.streetError?.let { err ->
                    { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_address_street")
            )

            OutlinedTextField(
                value = value.houseNumber,
                onValueChange = { onValueChange(value.copy(houseNumber = it.take(ProfileValidation.MAX_HOUSE_NUMBER_LENGTH))) },
                label = { Text(SimlabStrings.pick(lang, "Nomor Rumah / Blok (Opsional)", "House No. / Block (Optional)")) },
                placeholder = { Text(SimlabStrings.pick(lang, "mis. No. 12 / Blok B4", "e.g. No. 12 / Block B4")) },
                singleLine = true,
                isError = errors.houseNumberError != null,
                supportingText = errors.houseNumberError?.let { err ->
                    { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_address_house_number")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = value.rt,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        onValueChange(value.copy(rt = digits))
                    },
                    label = { Text("RT *") },
                    placeholder = { Text("004") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = errors.rtError != null,
                    supportingText = errors.rtError?.let { err ->
                        { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 10.5.sp) }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_address_rt")
                )
                OutlinedTextField(
                    value = value.rw,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        onValueChange(value.copy(rw = digits))
                    },
                    label = { Text("RW *") },
                    placeholder = { Text("012") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = errors.rwError != null,
                    supportingText = errors.rwError?.let { err ->
                        { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 10.5.sp) }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_address_rw")
                )
            }

            OutlinedTextField(
                value = value.notes,
                onValueChange = { onValueChange(value.copy(notes = it.take(ProfileValidation.MAX_ADDRESS_NOTES_LENGTH))) },
                label = { Text(SimlabStrings.pick(lang, "Catatan / Patokan (Opsional)", "Notes / Landmark (Optional)")) },
                placeholder = { Text(SimlabStrings.pick(lang, "mis. Depan gerbang utama", "e.g. Near main gate")) },
                isError = errors.notesError != null,
                supportingText = errors.notesError?.let { err ->
                    { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_address_notes")
            )

            val preview = value.toFormattedAddress(ProfileValidation.MAX_ADDRESS_LENGTH)
            if (preview.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_address_preview")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = SimlabStrings.pick(lang, "PRATINJAU ALAMAT", "ADDRESS PREVIEW"),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = preview,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegionDropdownField(
    label: String,
    selectedName: String,
    selectedId: String,
    items: List<RegionItem>,
    isLoading: Boolean,
    enabled: Boolean,
    placeholder: String,
    errorMessage: String?,
    testTag: String,
    onSelect: (RegionItem) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled)
                }
            },
            isError = errorMessage != null,
            supportingText = errorMessage?.let { err ->
                { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = enabled)
                .testTag(testTag)
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false }
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = item.name,
                            fontWeight = if (item.id == selectedId) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(item)
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}
