package com.constancia.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.constancia.app.ui.components.LocalReduceMotion
import com.constancia.app.ui.components.isReduceMotionEnabled
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.ui.navigation.ConstanciaRoot
import com.constancia.app.ui.settings.SettingsViewModel
import com.constancia.app.ui.theme.ConstanciaTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val settingsViewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Pantalla de arranque hasta leer las preferencias (evita parpadeo de tema).
        installSplashScreen().setKeepOnScreenCondition { settingsViewModel.preferences.value == null }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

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

                // Iconos de barras del sistema acordes al tema elegido en la app.
                DisposableEffect(darkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                        navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { darkTheme },
                    )
                    onDispose { }
                }

                val reduceMotion = remember { isReduceMotionEnabled(this) }
                ConstanciaTheme(darkTheme = darkTheme, dynamicColor = prefs.dynamicColor) {
                    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                        ConstanciaRoot()
                    }
                }
            }
        }
    }

    private companion object {
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
