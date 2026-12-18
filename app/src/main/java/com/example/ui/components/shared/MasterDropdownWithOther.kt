package com.example.ui.components.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.TealDark
import com.example.ui.theme.localizedText

data class DropdownOptionItem(
    val value: String,
    val label: String = value,
    val subtitle: String? = null
)

fun resolveInitialOtherMode(initialValue: String, options: List<DropdownOptionItem>): Boolean {
    val trimmed = initialValue.trim()
    if (trimmed.isBlank()) return false
    return options.none { it.value.equals(trimmed, ignoreCase = true) }
}

@Composable
fun MasterDropdownWithOther(
    label: String,
    options: List<DropdownOptionItem>,
    selectedValue: String,
    isOtherMode: Boolean,
    onSelectOption: (DropdownOptionItem) -> Unit,
    onSelectOther: () -> Unit,
    onManualValueChange: (String) -> Unit,
    manualInputLabel: String,
    manualInputPlaceholder: String,
    modifier: Modifier = Modifier,
    placeholderText: String? = null,
    emptyListHint: String? = null,
    otherOptionLabel: String? = null,
    dropdownTestTag: String = "dropdown_master",
    manualTestTag: String = "input_master_other"
) {
    var expanded by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { expanded = false }
    }

    val resolvedPlaceholder = placeholderText ?: localizedText("Pilih dari daftar...", "Select from list...")
    val resolvedEmptyHint = emptyListHint ?: localizedText(
        "Daftar kosong — pilih Lainnya untuk input manual",
        "List is empty — select Other for manual input"
    )
    val resolvedOtherLabel = otherOptionLabel ?: localizedText("Lainnya", "Other")

    val matchedOption = remember(options, selectedValue) {
        options.firstOrNull { it.value.equals(selectedValue.trim(), ignoreCase = true) }
    }

    val displayText = when {
        isOtherMode -> "$resolvedOtherLabel (${localizedText("Input Manual", "Manual Input")})"
        matchedOption != null -> matchedOption.label
        selectedValue.isNotBlank() -> selectedValue
        else -> ""
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = displayText,
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
                placeholder = { Text(resolvedPlaceholder) },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = localizedText("Buka pilihan $label", "Open $label options")
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(dropdownTestTag)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { expanded = true }
            )

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .widthIn(min = 250.dp, max = 360.dp)
                    .heightIn(max = 320.dp)
            ) {
                if (options.isEmpty()) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = resolvedEmptyHint,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        enabled = false,
                        onClick = {}
                    )
                } else {
                    options.forEach { option ->
                        val isSelected = !isOtherMode && option.value.equals(selectedValue.trim(), ignoreCase = true)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = option.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) TealDark else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!option.subtitle.isNullOrBlank()) {
                                        Text(
                                            text = option.subtitle,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            },
                            onClick = {
                                expanded = false
                                onSelectOption(option)
                            }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                // Opsi terakhir wajib: Lainnya / Other
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EditNote,
                                contentDescription = null,
                                tint = TealDark,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = resolvedOtherLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TealDark
                                )
                                Text(
                                    text = localizedText("Ketik manual jika tidak ada di daftar", "Enter manually if not listed"),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectOther()
                    }
                )
            }
        }

        if (isOtherMode) {
            OutlinedTextField(
                value = selectedValue,
                onValueChange = onManualValueChange,
                label = { Text(manualInputLabel) },
                placeholder = { Text(manualInputPlaceholder) },
                supportingText = {
                    Text(
                        text = if (selectedValue.isBlank()) {
                            localizedText(
                                "Wajib diketik manual karena memilih opsi $resolvedOtherLabel",
                                "Manual entry required when selecting $resolvedOtherLabel"
                            )
                        } else {
                            localizedText("Input manual aktif", "Manual input active")
                        },
                        fontSize = 10.sp,
                        color = if (selectedValue.isBlank()) Color(0xFFD97706) else TealDark
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TealDark.copy(alpha = 0.04f), RoundedCornerShape(6.dp))
                    .testTag(manualTestTag)
            )
        }
    }
}
