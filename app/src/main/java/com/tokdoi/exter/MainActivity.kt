package com.tokdoi.exter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import com.google.firebase.auth.FirebaseAuth
import com.tokdoi.exter.data.AppDatabase
import com.tokdoi.exter.ui.LoginScreen
import com.tokdoi.exter.ui.MainScreen
import com.tokdoi.exter.viewmodel.AppViewModel
import com.tokdoi.exter.viewmodel.AppViewModelFactory

val AmoledDarkColorScheme = darkColorScheme(
    primary = Color(0xFF90CAF9),
    secondary = Color(0xFF03DAC6),
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF121212),
    primaryContainer = Color(0xFF1A1A1A),
    secondaryContainer = Color(0xFF1A1A1A),
    tertiaryContainer = Color(0xFF1A1A1A),
    onBackground = Color.White,
    onSurface = Color.White,
    onPrimaryContainer = Color.White,
    onSecondaryContainer = Color.White,
    onTertiaryContainer = Color.White,
    onSurfaceVariant = Color(0xFFE0E0E0),
    error = Color(0xFFCF6679)
)

class MainActivity : FragmentActivity() {

    private lateinit var viewModel: AppViewModel
    private var isAppLocked by mutableStateOf(true)

    // Biometric Grace Period (5 minutes so switching apps briefly doesn't lock you out)
    private var lastBackgroundTime = 0L
    private val GRACE_PERIOD_MS = 300_000L

    // Runtime Permission Launcher
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val smsGranted = permissions[Manifest.permission.RECEIVE_SMS] ?: false
        if (!smsGranted) {
            Toast.makeText(this, "SMS permission needed to detect expenses", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Allow screenshots
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)

        // Request only missing SMS and Notification permissions on startup
        val permissionsToRequest = mutableListOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_SMS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missingPermissions = permissionsToRequest.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missingPermissions.isNotEmpty()) {
            permissionLauncher.launch(missingPermissions.toTypedArray())
        }

        val database = AppDatabase.getDatabase(this)
        val factory = AppViewModelFactory(database.appDao())
        viewModel = ViewModelProvider(this, factory)[AppViewModel::class.java]

        setContent {
            MaterialTheme(colorScheme = AmoledDarkColorScheme) {
                var currentUser by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser) }
                var isLoggingOut by remember { mutableStateOf(false) }
                var logoutBackupError by remember { mutableStateOf<String?>(null) }

                fun completeSignOut() {
                    FirebaseAuth.getInstance().signOut()
                    currentUser = null
                    isAppLocked = true
                    lastBackgroundTime = 0L
                    isLoggingOut = false
                    logoutBackupError = null
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (currentUser == null) {
                        LoginScreen(
                            onLoginSuccess = {
                                currentUser = FirebaseAuth.getInstance().currentUser
                                viewModel.restoreFromCloud { msg ->
                                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                                }
                                promptBiometricUnlock()
                            }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // MainScreen stays mounted so unlocking returns to your exact screen
                            MainScreen(
                                viewModel = viewModel,
                                onLogout = {
                                    if (!isLoggingOut) {
                                        isLoggingOut = true
                                        viewModel.logoutAndWipeLocalData(
                                            forceWipe = false,
                                            onComplete = { completeSignOut() },
                                            onBackupFailed = { err ->
                                                isLoggingOut = false
                                                logoutBackupError = err
                                            }
                                        )
                                    }
                                }
                            )

                            // Biometric Lock Overlay (blocks touch pass-through while locked)
                            if (isAppLocked) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.background)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {},
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "App Locked",
                                            modifier = Modifier.size(64.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            "Exter is Locked",
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Authenticate to access your financial data",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.Gray
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(onClick = { promptBiometricUnlock() }) {
                                            Text("Unlock with Biometrics")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Verifying Cloud Backup Before Logout
                    if (isLoggingOut) {
                        AlertDialog(
                            onDismissRequest = {},
                            title = { Text("Securing Your Data") },
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    Text("Verifying cloud backup before signing out...")
                                }
                            },
                            confirmButton = {}
                        )
                    }

                    // Safeguard Dialog if Cloud Backup Fails During Logout
                    if (logoutBackupError != null) {
                        AlertDialog(
                            onDismissRequest = { logoutBackupError = null },
                            title = { Text("Cloud Backup Failed") },
                            text = {
                                Text(
                                    "Could not back up your data to Firebase before logging out:\n\n" +
                                            "${logoutBackupError}\n\n" +
                                            "Logging out now will wipe unsynced local data on this phone."
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        logoutBackupError = null
                                        isLoggingOut = true
                                        viewModel.logoutAndWipeLocalData(
                                            forceWipe = true,
                                            onComplete = { completeSignOut() }
                                        )
                                    }
                                ) {
                                    Text("Force Logout Anyway", color = MaterialTheme.colorScheme.error)
                                }
                            },
                            dismissButton = {
                                Button(onClick = { logoutBackupError = null }) {
                                    Text("Cancel (Keep Data)")
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (FirebaseAuth.getInstance().currentUser != null) {
            if (lastBackgroundTime > 0 && System.currentTimeMillis() - lastBackgroundTime > GRACE_PERIOD_MS) {
                isAppLocked = true
            }
            if (isAppLocked) {
                promptBiometricUnlock()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Record exit timestamp for biometric grace period.
        // Intentionally NO full-database backupToCloud() here — delta sync already handles changes individually.
        lastBackgroundTime = System.currentTimeMillis()
    }

    private fun promptBiometricUnlock() {
        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL

        when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                val executor = ContextCompat.getMainExecutor(this)
                val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        isAppLocked = false
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                            Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                        }
                    }
                })

                val promptInfo = BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Unlock Exter")
                    .setSubtitle("Confirm fingerprint or PIN")
                    .setAllowedAuthenticators(authenticators)
                    .build()

                prompt.authenticate(promptInfo)
            }
            else -> {
                isAppLocked = false
            }
        }
    }
}