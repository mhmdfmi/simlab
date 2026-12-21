package com.example.ui.components.access

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import com.example.domain.access.UserPosition
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserPositionDropdown(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false,
    testTag: String = "input_profile_position"
) {
    val lang = LocalAppLanguage.current
    var expanded by remember { mutableStateOf(false) }

    val displayValue = remember(value) {
        val normalized = UserPosition.normalizeOrBlank(value)
        when {
            normalized in UserPosition.ALL_OPTIONS -> normalized
            value.isNotBlank() -> value
            else -> ""
        }
    }

    val effectiveSupporting = supportingText ?: if (!enabled) {
        SimlabStrings.pick(
            lang,
            "Hanya Creator Permanen yang dapat mengubah jabatan.",
            "Only Permanent Creator can change position."
        )
    } else null

    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = displayValue.ifBlank {
                if (enabled) "" else SimlabStrings.pick(lang, "Belum diatur", "Not set")
            },
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            isError = isError,
            label = { Text(label) },
            placeholder = { Text(SimlabStrings.pick(lang, "Pilih Jabatan", "Select Position")) },
            trailingIcon = {
                if (enabled) {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                }
            },
            supportingText = effectiveSupporting?.let { text ->
                {
                    Text(
                        text = text,
                        fontSize = 11.sp,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = enabled)
                .fillMaxWidth()
                .testTag(testTag)
        )
        if (enabled) {
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                UserPosition.ALL_OPTIONS.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onValueChange(option)
                            expanded = false
                        },
                        modifier = Modifier.testTag("option_position_${option.lowercase().replace(" ", "_")}")
                    )
                }
            }
        }
    }
}
