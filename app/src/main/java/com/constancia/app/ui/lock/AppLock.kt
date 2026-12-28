package com.constancia.app.ui.lock

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.constancia.app.R

/**
 * Bloqueo de la app con lo que ya protege el móvil: huella, cara, PIN o patrón. La app no guarda
 * ninguna clave. Vive mientras viva el proceso; al cerrarlo se vuelve a pedir.
 */
object AppLock {
    /** Margen para elegir un archivo, compartir o mirar otra app sin tener que desbloquear otra vez. */
    private const val GRACE_MS = 60_000L

    var unlocked by mutableStateOf(false)
        private set
    private var leftAt = 0L

    fun unlock() {
        unlocked = true
    }

    fun onLeave() {
        leftAt = SystemClock.elapsedRealtime()
    }

    fun onReturn() {
        if (leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > GRACE_MS) unlocked = false
        leftAt = 0
    }

    private fun keyguard(context: Context) = context.getSystemService(KeyguardManager::class.java)

    /** Sin PIN ni huella en el móvil no hay con qué bloquear (ni se debe dejar a nadie fuera). */
    fun isAvailable(context: Context): Boolean = keyguard(context).isDeviceSecure

    /** @param legacyLauncher Android 10 o anterior: abre la pantalla de desbloqueo del sistema. */
    fun authenticate(activity: ComponentActivity, legacyLauncher: (Intent) -> Unit) {
        val title = activity.getString(R.string.lock_prompt)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
                .build()
                .authenticate(
                    CancellationSignal(),
                    activity.mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = unlock()
                    },
                )
        } else {
            @Suppress("DEPRECATION")
            val intent = keyguard(activity).createConfirmDeviceCredentialIntent(title, null)
            if (intent == null) unlock() else legacyLauncher(intent)
        }
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
        ) {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Text(stringResource(R.string.lock_title), style = MaterialTheme.typography.headlineSmall)
            Button(onClick = onUnlock) { Text(stringResource(R.string.lock_unlock)) }
        }
    }
}
