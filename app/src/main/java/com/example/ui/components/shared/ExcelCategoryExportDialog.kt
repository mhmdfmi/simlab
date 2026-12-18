package com.example.ui.components.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.localizedText

data class ExcelExportCategoryOption(
    val key: String,
    val label: String,
    val subtitle: String = "",
    val count: Int
)

@Composable
fun ExcelCategoryExportDialog(
    title: String,
    options: List<ExcelExportCategoryOption>,
    onDismiss: () -> Unit,
    onExport: (ExcelExportCategoryOption) -> Unit
) {
    val lang = LocalAppLanguage.current
    var selectedKey by remember(options) {
        mutableStateOf(options.firstOrNull { it.count > 0 }?.key ?: options.firstOrNull()?.key.orEmpty())
    }
    val selectedOption = options.firstOrNull { it.key == selectedKey }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FileDownload,
                    contentDescription = null,
                    tint = TealDark,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = localizedText(
                        "Pilih cakupan kategori data yang ingin diekspor ke berkas Excel (.xlsx):",
                        "Choose the data category scope to export to an Excel (.xlsx) file:"
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                options.forEach { option ->
                    val isSelected = option.key == selectedKey
                    val hasData = option.count > 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    isSelected -> TealDark.copy(alpha = 0.08f)
                                    !hasData -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    else -> MaterialTheme.colorScheme.surface
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) TealDark else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = hasData) { selectedKey = option.key }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("export_cat_${option.key}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RadioButton(
                            selected = isSelected,
                            enabled = hasData,
                            onClick = { if (hasData) selectedKey = option.key },
                            colors = RadioButtonDefaults.colors(selectedColor = TealDark)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (hasData) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (option.subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = option.subtitle,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        SimlabStatusBadge(
                            text = "${option.count} ${localizedText("data", "records")}",
                            variant = if (hasData) BadgeVariant.INFO else BadgeVariant.NEUTRAL
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selectedOption?.let(onExport) },
                enabled = selectedOption != null && selectedOption.count > 0,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_confirm_export_excel")
            ) {
                Text(localizedText("Ekspor (.xlsx)", "Export (.xlsx)"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang), color = Color(0xFF64748B))
            }
        }
    )
}
