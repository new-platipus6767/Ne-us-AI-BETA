package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.configureAppCheck
import com.example.ui.screens.AuthenticatedNexusApp
import com.example.ui.screens.NexusAuthScreen
import com.example.ui.screens.signOutNexus
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.NexusTheme
import com.example.ui.theme.ThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // STEP 1: Configure App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            NexusRootNavigation()
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun NexusRootNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isDeveloperMode by rememberSaveable { mutableStateOf(false) }

    val user = currentUser
    when {
        user != null -> {
            key(user.uid) {
                AuthenticatedNexusApp(
                    currentUserId = user.uid,
                    displayName = user.displayName ?: "Usuario NE><US",
                    userEmail = user.email ?: user.uid,
                    isCloudAuthenticated = true,
                    onSignOut = {
                        isDeveloperMode = false
                        signOutNexus(credentialManager = credentialManager, scope = scope)
                    }
                )
            }
        }
        isDeveloperMode -> {
            key("dev_local_user") {
                AuthenticatedNexusApp(
                    currentUserId = "dev_local_user",
                    displayName = "Developer",
                    userEmail = "Modo Developer",
                    isCloudAuthenticated = false,
                    onSignOut = { isDeveloperMode = false }
                )
            }
        }
        else -> {
            NexusTheme(themeMode = ThemeMode.LIGHT, accentTheme = AccentTheme.BLUE) {
                NexusAuthScreen(
                    onAuthSuccess = { isDeveloperMode = false },
                    onDeveloperBypass = { isDeveloperMode = true }
                )
            }
        }
    }
}
