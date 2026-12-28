package com.constancia.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.constancia.app.core.color.ColorMath
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.ui.components.LocalReduceMotion
import com.constancia.app.ui.components.isReduceMotionEnabled
import com.constancia.app.ui.lock.AppLock
import com.constancia.app.ui.lock.LockScreen
import com.constancia.app.ui.navigation.ConstanciaRoot
import com.constancia.app.ui.settings.SettingsViewModel
import com.constancia.app.ui.theme.ConstanciaTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val settingsViewModel: SettingsViewModel by viewModels()

    /** Pantalla pedida desde una notificación. */
    private var destination by mutableStateOf<String?>(null)

    /** Desbloqueo del sistema en Android 10 o anterior. */
    private val credentialLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) AppLock.unlock()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Pantalla de arranque hasta leer las preferencias (evita parpadeo de tema).
        installSplashScreen().setKeepOnScreenCondition { settingsViewModel.preferences.value == null }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Al girar la pantalla el intent es el mismo: solo cuenta la primera vez.
        if (savedInstanceState == null) destination = intent.getStringExtra(EXTRA_DESTINATION)

        setContent {
            val preferences by settingsViewModel.preferences.collectAsStateWithLifecycle()
            val prefs = preferences
            // Hasta leer DataStore (milisegundos) se muestra solo el fondo de la ventana.
            if (prefs != null) {
                val darkTheme = when (prefs.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }

                // Los iconos de las barras del sistema dependen del fondo real: un tema oscuro como
                // Inframundo también puede usarse en modo claro.
                val themeColors = prefs.themeColors
                val darkBars = remember(themeColors, darkTheme) {
                    themeColors?.let { ColorMath.isDark(ThemePalette.build(it, darkTheme).background) } ?: darkTheme
                }
                DisposableEffect(darkBars) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkBars },
                        navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { darkBars },
                    )
                    onDispose { }
                }

                // Con bloqueo, el contenido tampoco se ve en la lista de apps recientes.
                DisposableEffect(prefs.appLock) {
                    val secure = WindowManager.LayoutParams.FLAG_SECURE
                    if (prefs.appLock) window.addFlags(secure) else window.clearFlags(secure)
                    onDispose { }
                }

                val reduceMotion = remember { isReduceMotionEnabled(this) }
                ConstanciaTheme(darkTheme = darkTheme, themeColors = themeColors) {
                    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                        // Al bloquear se retira la interfaz, pero no su estado: nada a medio escribir se pierde.
                        val saved = rememberSaveableStateHolder()
                        if (prefs.appLock && !AppLock.unlocked && AppLock.isAvailable(this)) {
                            LaunchedEffect(Unit) { askUnlock() }
                            LockScreen(onUnlock = ::askUnlock)
                        } else {
                            saved.SaveableStateProvider("root") {
                                ConstanciaRoot(destination, onDestinationOpened = { destination = null })
                            }
                        }
                    }
                }
            }
        }
    }

    private fun askUnlock() = AppLock.authenticate(this) { credentialLauncher.launch(it) }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_DESTINATION)?.let { destination = it }
    }

    override fun onStart() {
        super.onStart()
        AppLock.onReturn()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AppLock.onLeave()
    }

    companion object {
        const val EXTRA_DESTINATION = "destination"
        const val DESTINATION_SUMMARY = "summary"
        private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
