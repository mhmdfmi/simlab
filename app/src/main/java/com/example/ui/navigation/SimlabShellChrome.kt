package com.example.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.domain.shared.AccessPolicy
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.LogoutConfirmDialog
import com.example.ui.components.shared.SchoolLogoImage
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.effectiveMajorLabelFor
import com.example.ui.theme.effectiveRoleShortLabelFor

@Composable
fun SimlabTopBar(
    currentDestination: SimlabNavDestination,
    userProfile: UserProfile?,
    unreadNotificationCount: Int = 0,
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenSettings: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val accentColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = !currentDestination.inDrawer,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "topbar_nav_icon"
                ) { showBack ->
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = SimlabStrings.back(lang),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = SimlabStrings.openMenu(lang),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Column {
                    AnimatedContent(
                        targetState = currentDestination.localizedTitle(lang),
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 4 }) togetherWith
                                fadeOut(tween(120))
                        },
                        label = "topbar_title"
                    ) { titleText ->
                        Text(
                            text = titleText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val majorText = userProfile?.effectiveMajorLabelFor(lang)
                    if (!majorText.isNullOrBlank()) {
                        Text(
                            text = majorText,
                            fontSize = 10.sp,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_topbar_notifications")
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadNotificationCount > 0) {
                                Badge(
                                    containerColor = Color(0xFFEF4444),
                                    contentColor = Color.White
                                ) {
                                    Text(
                                        text = if (unreadNotificationCount > 9) "9+" else unreadNotificationCount.toString(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = SimlabStrings.notifications(lang),
                            tint = accentColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_topbar_settings")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = SimlabStrings.settings(lang),
                        tint = if (currentDestination == SimlabNavDestination.SETTINGS) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SimlabDrawerContent(
    userProfile: UserProfile?,
    schoolLogoBase64: String,
    drawerItems: List<SimlabNavDestination>,
    currentDestination: SimlabNavDestination,
    generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    onSelectDestination: (SimlabNavDestination) -> Unit
) {
    val lang = LocalAppLanguage.current
    val activeColor = MaterialTheme.colorScheme.primary

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.width(300.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(activeColor),
                    contentAlignment = Alignment.Center
                ) {
                    SchoolLogoImage(
                        logoBase64 = schoolLogoBase64,
                        contentDescription = SimlabStrings.pick(lang, "Logo Sekolah", "School Logo"),
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(9.dp))
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = generalInfo.appTitle.ifBlank { SystemGeneralInfo.DEFAULT_APP_TITLE },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = generalInfo.schoolName,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(activeColor.copy(alpha = 0.10f))
                    .border(1.dp, activeColor.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = userProfile?.name?.ifBlank {
                            SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager")
                        } ?: SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager"),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SimlabStatusBadge(
                            text = userProfile?.effectiveRoleShortLabelFor(lang)
                                ?: SimlabStrings.pick(lang, "Staf Lab", "Lab Staff"),
                            variant = BadgeVariant.PURPLE
                        )
                        SimlabStatusBadge(
                            text = userProfile?.effectiveMajorLabelFor(lang)
                                ?: SimlabStrings.pick(lang, "Jurusan", "Major"),
                            variant = BadgeVariant.INFO
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = SimlabStrings.pick(lang, "Menu Navigasi", "Navigation Menu"),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = activeColor,
                letterSpacing = 0.4.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(items = drawerItems, key = { it.route }) { dest ->
                    val isSelected = dest == currentDestination || (
                        dest == SimlabNavDestination.SETTINGS &&
                            !currentDestination.inDrawer &&
                            currentDestination != SimlabNavDestination.NOTIFICATIONS
                        )
                    val isRestricted = !AccessPolicy.canSee(dest, userProfile)

                    if (!isRestricted) {
                        val rowBg by animateColorAsState(
                            targetValue = if (isSelected) activeColor.copy(alpha = 0.15f) else Color.Transparent,
                            animationSpec = tween(durationMillis = 170),
                            label = "drawer_row_bg"
                        )
                        val iconTint by animateColorAsState(
                            targetValue = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(durationMillis = 170),
                            label = "drawer_icon_tint"
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurface,
                            animationSpec = tween(durationMillis = 170),
                            label = "drawer_text_color"
                        )
                        val label = if (dest == SimlabNavDestination.AUDIT && AccessPolicy.isPersonalAuditOnly(userProfile)) {
                            SimlabStrings.pick(lang, "Aktivitas Saya", "My Activity")
                        } else {
                            dest.localizedTitle(lang)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(rowBg)
                                .clickable { onSelectDestination(dest) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("drawer_item_${dest.route}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = label,
                                tint = iconTint,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = label,
                                fontSize = 13.5.sp,
                                color = textColor,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BannedAccountScreen(
    userProfile: UserProfile,
    showLogoutConfirm: Boolean,
    isSigningOut: Boolean = false,
    onShowLogoutConfirm: (Boolean) -> Unit,
    onConfirmLogout: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val cloudSyncStatus by CloudSyncMonitor.status.collectAsStateWithLifecycle()
    val title = SimlabStrings.pick(lang, "Akun Dinonaktifkan", "Account Disabled")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Block,
                contentDescription = title,
                tint = Color(0xFFEF4444),
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = SimlabStrings.pick(
                    lang,
                    "Akun ${userProfile.email} saat ini dinonaktifkan oleh Creator Web. Hubungi administrator sistem untuk mengaktifkan kembali akses Anda.",
                    "Account ${userProfile.email} is currently disabled by Creator Web. Please contact the system administrator to restore access."
                ),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { if (!isSigningOut) onShowLogoutConfirm(true) },
                enabled = !isSigningOut,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = SimlabStrings.pick(lang, "Keluar dari Akun", "Sign Out"),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
    if (showLogoutConfirm) {
        LogoutConfirmDialog(
            userEmail = userProfile.email,
            hasPendingWrites = cloudSyncStatus.isPendingUpload,
            pendingWriteCount = cloudSyncStatus.pendingWriteCountEstimate,
            isSigningOut = isSigningOut,
            onDismiss = {
                if (!isSigningOut) onShowLogoutConfirm(false)
            },
            onConfirmLogout = {
                if (!isSigningOut) onConfirmLogout()
            }
        )
    }
}
