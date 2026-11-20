package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repositories = SimlabRepositories(this)

        setContent {
            SimlabTheme {
                SimlabApp(repositories = repositories)
            }
        }
    }
}

@Composable
fun SimlabApp(repositories: SimlabRepositories) {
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

    if (currentUser == null) {
        AuthScreen(
            authRepository = repositories.authRepository,
            systemConfigRepository = repositories.systemConfigRepository,
            onAuthSuccess = {
                justSignedIn = true
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            SimlabAppShell(
                userId = uid,
                justSignedIn = justSignedIn,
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
