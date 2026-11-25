package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.repository.SimlabRepositories
import com.example.ui.navigation.SimlabAppShell
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.SimlabTheme
import com.example.worker.LabReminderNotificationDispatcher
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

data class NotificationTapRoute(
    val openNotifications: Boolean = false,
    val notificationId: String = "",
    val entityType: String = ""
)

class MainActivity : ComponentActivity() {
    private var notificationTapRoute by mutableStateOf(NotificationTapRoute())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        notificationTapRoute = extractNotificationRoute(intent)

        val repositories = SimlabRepositories(this)

        setContent {
            SimlabTheme {
                SimlabApp(
                    repositories = repositories,
                    notificationTapRoute = notificationTapRoute,
                    onConsumedNotificationRoute = { notificationTapRoute = NotificationTapRoute() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val parsed = extractNotificationRoute(intent)
        if (parsed.openNotifications) {
            notificationTapRoute = parsed
        }
    }

    private fun extractNotificationRoute(intent: Intent?): NotificationTapRoute {
        if (intent == null) return NotificationTapRoute()
        val navDest = intent.getStringExtra(LabReminderNotificationDispatcher.EXTRA_NAVIGATE_DESTINATION).orEmpty()
        val notifId = intent.getStringExtra(LabReminderNotificationDispatcher.EXTRA_NOTIFICATION_ID).orEmpty()
        val entityType = intent.getStringExtra(LabReminderNotificationDispatcher.EXTRA_ENTITY_TYPE).orEmpty()
        val isFromNotification = navDest == LabReminderNotificationDispatcher.NAV_DEST_NOTIFICATIONS ||
            notifId.isNotBlank() ||
            intent.hasExtra("google.message_id")
        return if (isFromNotification) {
            NotificationTapRoute(
                openNotifications = true,
                notificationId = notifId,
                entityType = entityType
            )
        } else {
            NotificationTapRoute()
        }
    }
}

@Composable
fun SimlabApp(
    repositories: SimlabRepositories,
    notificationTapRoute: NotificationTapRoute = NotificationTapRoute(),
    onConsumedNotificationRoute: () -> Unit = {}
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var justSignedIn by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val nextUser = auth.currentUser
            if (currentUser == null && nextUser != null) {
                justSignedIn = true
            }
            currentUser = nextUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    AnimatedContent(
        targetState = currentUser?.uid,
        transitionSpec = {
            (fadeIn(tween(260)) + scaleIn(initialScale = 0.98f, animationSpec = tween(260))) togetherWith
                fadeOut(tween(180))
        },
        label = "auth_shell_transition"
    ) { uid ->
        if (uid == null) {
            AuthScreen(
                authRepository = repositories.authRepository,
                systemConfigRepository = repositories.systemConfigRepository,
                onAuthSuccess = {
                    justSignedIn = true
                    currentUser = Firebase.auth.currentUser
                }
            )
        } else {
            key(uid) {
                SimlabAppShell(
                    userId = uid,
                    justSignedIn = justSignedIn,
                    initialNotificationRoute = notificationTapRoute,
                    onConsumedInitialNotificationRoute = onConsumedNotificationRoute,
                    onLoginLogged = { justSignedIn = false },
                    repositories = repositories,
                    onSignOutComplete = {
                        justSignedIn = false
                        currentUser = null
                    }
                )
            }
        }
    }
}
