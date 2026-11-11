package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.DamageReportRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LabRepository
import com.example.data.repository.LoanRepository
import com.example.data.repository.UserRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.navigation.SimlabBottomNavBar
import com.example.ui.navigation.SimlabNavDestination
import com.example.ui.screens.AuditTrailScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DamageReportScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DocumentsScreen
import com.example.ui.screens.EquipmentLoanScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.LabBookingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RoomsManagementScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.UserManagementScreen
import com.example.ui.theme.SimlabTheme
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = FirestoreProvider.getFirestore(this)
        val authRepository = AuthRepository(db)
        val labRepository = LabRepository(db)
        val inventoryRepository = InventoryRepository(db)
        val bookingRepository = BookingRepository(db)
        val loanRepository = LoanRepository(db)
        val damageReportRepository = DamageReportRepository(db)
        val auditRepository = AuditRepository(db)
        val userRepository = UserRepository(db)
        val documentRepository = DocumentRepository(db)

        setContent {
            SimlabTheme {
                SimlabApp(
                    authRepository = authRepository,
                    labRepository = labRepository,
                    inventoryRepository = inventoryRepository,
                    bookingRepository = bookingRepository,
                    loanRepository = loanRepository,
                    damageReportRepository = damageReportRepository,
                    auditRepository = auditRepository,
                    userRepository = userRepository,
                    documentRepository = documentRepository
                )
            }
        }
    }
}

@Composable
fun SimlabApp(
    authRepository: AuthRepository,
    labRepository: LabRepository,
    inventoryRepository: InventoryRepository,
    bookingRepository: BookingRepository,
    loanRepository: LoanRepository,
    damageReportRepository: DamageReportRepository,
    auditRepository: AuditRepository,
    userRepository: UserRepository,
    documentRepository: DocumentRepository
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    if (currentUser == null) {
        AuthScreen(
            authRepository = authRepository,
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            MainFeatureContainer(
                userId = uid,
                authRepository = authRepository,
                labRepository = labRepository,
                inventoryRepository = inventoryRepository,
                bookingRepository = bookingRepository,
                loanRepository = loanRepository,
                damageReportRepository = damageReportRepository,
                auditRepository = auditRepository,
                userRepository = userRepository,
                documentRepository = documentRepository,
                onSignOutComplete = {
                    currentUser = null
                }
            )
        }
    }
}

@Composable
fun MainFeatureContainer(
    userId: String,
    authRepository: AuthRepository,
    labRepository: LabRepository,
    inventoryRepository: InventoryRepository,
    bookingRepository: BookingRepository,
    loanRepository: LoanRepository,
    damageReportRepository: DamageReportRepository,
    auditRepository: AuditRepository,
    userRepository: UserRepository,
    documentRepository: DocumentRepository,
    onSignOutComplete: () -> Unit
) {
    var userProfile by remember { mutableStateOf<UserProfile?>(null) }
    var currentDestination by remember { mutableStateOf(SimlabNavDestination.DASHBOARD) }
    var selectedLabId by remember { mutableStateOf("ALL") }

    val labs by labRepository.observeLabs().collectAsState(initial = emptyList())
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(userId) {
        val profile = authRepository.syncUserProfile()
        userProfile = profile

        // Inisialisasi awal seluruh data fasilitas, aset, peminjaman, audit & dokumen
        labRepository.seedInitialLabsIfEmpty()
        inventoryRepository.seedInitialAssetsIfEmpty()
        bookingRepository.seedInitialBookingsIfEmpty()
        loanRepository.seedInitialLoansIfEmpty()
        damageReportRepository.seedInitialReportsIfEmpty()
        auditRepository.seedInitialAuditIfEmpty()
        documentRepository.seedInitialDocsIfEmpty()
    }

    if (currentDestination != SimlabNavDestination.DASHBOARD) {
        BackHandler {
            currentDestination = SimlabNavDestination.DASHBOARD
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.width(300.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(TealDark),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Science, contentDescription = null, tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "SIMLAB TKJ",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "SMK Muhammadiyah 2 Cileungsi",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // User banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x150F766E))
                            .padding(10.dp)
                    ) {
                        Column {
                            Text(
                                text = userProfile?.name ?: "Pengelola Lab",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            SimlabStatusBadge(
                                text = userProfile?.userRole?.displayName ?: "Staf Lab",
                                variant = BadgeVariant.PURPLE
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "MENU UTAMA SISTEM",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(SimlabNavDestination.entries) { dest ->
                            val isSelected = dest == currentDestination
                            val isRestricted = dest.requiresCreatorWeb && userProfile?.canManageRooms != true

                            if (!isRestricted) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) TealDark.copy(alpha = 0.15f) else Color.Transparent)
                                        .clickable {
                                            currentDestination = dest
                                            coroutineScope.launch { drawerState.close() }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = dest.title,
                                        tint = if (isSelected) TealDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = dest.title,
                                        fontSize = 13.sp,
                                        color = if (isSelected) TealDark else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                currentDestination = SimlabNavDestination.PROFILE
                                coroutineScope.launch { drawerState.close() }
                            }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pengaturan Akun & Keluar", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { coroutineScope.launch { drawerState.open() } }) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "Buka Menu",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column {
                                Text(
                                    text = currentDestination.title,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "SIMLAB TKJ",
                                    fontSize = 10.sp,
                                    color = TealDark,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        IconButton(onClick = { currentDestination = SimlabNavDestination.PROFILE }) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Profil",
                                tint = TealDark,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            },
            bottomBar = {
                SimlabBottomNavBar(
                    currentDestination = currentDestination,
                    onNavigate = { dest -> currentDestination = dest }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentDestination) {
                    SimlabNavDestination.DASHBOARD -> DashboardScreen(
                        userProfile = userProfile,
                        labs = labs,
                        selectedLabId = selectedLabId,
                        onLabSelected = { selectedLabId = it },
                        inventoryRepository = inventoryRepository,
                        bookingRepository = bookingRepository,
                        loanRepository = loanRepository,
                        damageReportRepository = damageReportRepository,
                        onNavigate = { dest -> currentDestination = dest }
                    )
                    SimlabNavDestination.INVENTORY -> InventoryScreen(
                        userProfile = userProfile,
                        labs = labs,
                        selectedLabId = selectedLabId,
                        inventoryRepository = inventoryRepository
                    )
                    SimlabNavDestination.BOOKING -> LabBookingScreen(
                        userProfile = userProfile,
                        labs = labs,
                        selectedLabId = selectedLabId,
                        bookingRepository = bookingRepository
                    )
                    SimlabNavDestination.SCHEDULE -> ScheduleScreen(
                        userProfile = userProfile,
                        labs = labs,
                        selectedLabId = selectedLabId,
                        bookingRepository = bookingRepository
                    )
                    SimlabNavDestination.LOAN -> EquipmentLoanScreen(
                        userProfile = userProfile,
                        labs = labs,
                        selectedLabId = selectedLabId,
                        loanRepository = loanRepository,
                        inventoryRepository = inventoryRepository
                    )
                    SimlabNavDestination.DOCUMENTS -> DocumentsScreen(
                        userProfile = userProfile,
                        labs = labs,
                        selectedLabId = selectedLabId,
                        documentRepository = documentRepository
                    )
                    SimlabNavDestination.REPORTS -> DamageReportScreen(
                        userProfile = userProfile,
                        labs = labs,
                        selectedLabId = selectedLabId,
                        damageReportRepository = damageReportRepository
                    )
                    SimlabNavDestination.AUDIT -> AuditTrailScreen(
                        selectedLabId = selectedLabId,
                        auditRepository = auditRepository,
                        userProfile = userProfile
                    )
                    SimlabNavDestination.ROOMS -> RoomsManagementScreen(
                        currentUserProfile = userProfile,
                        labs = labs,
                        labRepository = labRepository
                    )
                    SimlabNavDestination.USERS -> UserManagementScreen(
                        currentUserProfile = userProfile,
                        labs = labs,
                        userRepository = userRepository
                    )
                    SimlabNavDestination.PROFILE -> ProfileScreen(
                        userProfile = userProfile,
                        authRepository = authRepository,
                        onSignOutComplete = onSignOutComplete
                    )
                }
            }
        }
    }
}
