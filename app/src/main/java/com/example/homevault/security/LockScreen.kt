package com.example.homevault.security

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Fingerprint/face if set up, always with the phone's PIN, pattern or password as the fallback. */
private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/** Whether the phone has a screen lock HomeVault can ask for. */
fun screenLockAvailable(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

fun openScreenLockSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Shows the phone's own unlock prompt. [onSuccess] runs only after the owner proves who they are. */
fun askScreenLock(activity: FragmentActivity, lock: AppLock, title: String, subtitle: String? = null, onSuccess: () -> Unit) {
    lock.promptShowing = true
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                lock.promptShowing = false
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                lock.promptShowing = false
            }
        },
    )
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build(),
    )
}

/** Drawn over the app while it is locked. Swallows all touches beneath it. */
@Composable
fun LockScreen(lock: AppLock) {
    val activity = LocalContext.current as FragmentActivity
    // Re-checked on return, e.g. from setting up a screen lock in Android settings.
    var available by remember { mutableStateOf(screenLockAvailable(activity)) }
    LifecycleResumeEffect(Unit) {
        available = screenLockAvailable(activity)
        onPauseOrDispose {}
    }

    fun ask() = askScreenLock(activity, lock, "Unlock HomeVault") { lock.unlock() }

    LaunchedEffect(available) {
        when {
            // The phone's screen lock was removed: nothing left to check against.
            !available -> {}
            !lock.autoPrompted -> {
                lock.autoPrompted = true
                ask()
            }
        }
    }
    // Back leaves the app rather than revealing what's underneath.
    BackHandler { activity.moveTaskToBack(true) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(16.dp))
            Text("HomeVault is locked", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            if (available) {
                Text(
                    "Use your phone's screen lock to open it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = { ask() }) { Text("Unlock") }
            } else {
                Text(
                    "Your phone no longer has a screen lock, so HomeVault can't check it's you. " +
                        "Set one up again, or open HomeVault without the lock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = { openScreenLockSettings(activity) }) { Text("Set up screen lock") }
                androidx.compose.material3.TextButton(onClick = { lock.setEnabled(false) }) { Text("Turn off app lock") }
            }
        }
    }
}
