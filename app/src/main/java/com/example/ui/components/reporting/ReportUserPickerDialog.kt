package com.example.ui.components.reporting

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.access.UserProfile
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.effectiveRoleShortLabelFor
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge

@Composable
fun ReportUserPickerDialog(
    title: String,
    primaryUsers: List<UserProfile>,
    fallbackUsers: List<UserProfile> = emptyList(),
    emptyPrimaryHint: String,
    strictRoleOnly: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (UserProfile) -> Unit
) {
    val lang = LocalAppLanguage.current
    var showAllActive by remember(primaryUsers, strictRoleOnly) {
        mutableStateOf(!strictRoleOnly && primaryUsers.isEmpty())
    }
    var searchQuery by remember { mutableStateOf("") }

    val activeSource = remember(showAllActive, strictRoleOnly, primaryUsers, fallbackUsers) {
        if (!strictRoleOnly && showAllActive) fallbackUsers else primaryUsers
    }
    val filtered = remember(activeSource, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) {
            activeSource
        } else {
            activeSource.filter {
                it.name.lowercase().contains(q) ||
                    it.email.lowercase().contains(q) ||
                    it.nipNim.lowercase().contains(q) ||
                    it.position.lowercase().contains(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = {
                        Text(SimlabStrings.pick(lang, "Cari nama, NIP, atau email...", "Search name, NIP, or email..."))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!strictRoleOnly && (fallbackUsers.size > primaryUsers.size || primaryUsers.isEmpty())) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = !showAllActive,
                            onClick = { showAllActive = false },
                            label = {
                                Text(
                                    SimlabStrings.pick(lang, "Sesuai Peran (${primaryUsers.size})", "Role Match (${primaryUsers.size})"),
                                    fontSize = 11.sp
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = showAllActive,
                            onClick = { showAllActive = true },
                            label = {
                                Text(
                                    SimlabStrings.pick(lang, "Semua Peran (${fallbackUsers.size})", "All Roles (${fallbackUsers.size})"),
                                    fontSize = 11.sp
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                if ((strictRoleOnly || !showAllActive) && primaryUsers.isEmpty()) {
                    Text(
                        text = emptyPrimaryHint,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = SimlabStrings.pick(lang, "Tidak ada pengguna yang cocok.", "No matching users found."),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.id }) { user ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.background)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelect(user) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("picker_user_${user.id}"),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = user.name.ifBlank { user.email },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    SimlabStatusBadge(
                                        text = user.effectiveRoleShortLabelFor(lang),
                                        variant = BadgeVariant.INFO,
                                        fontSize = 10.sp
                                    )
                                }
                                val metaParts = buildList {
                                    if (user.nipNim.isNotBlank()) add("NIP: ${user.nipNim}")
                                    if (user.position.isNotBlank()) add(user.position)
                                    if (user.assignedMajorCode.isNotBlank()) add(user.assignedMajorCode)
                                }
                                if (metaParts.isNotEmpty()) {
                                    Text(
                                        text = metaParts.joinToString(" • "),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (user.email.isNotBlank()) {
                                    Text(
                                        text = user.email,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(SimlabStrings.close(lang))
            }
        }
    )
}
