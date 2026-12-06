package ru.releaseradar

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        Notifier.ensureChannels(this)
        Scheduler.scheduleNext(this)

        setContent {
            val prefs = remember { Settings(this) }
            var themeMode by remember { mutableStateOf(prefs.themeMode) }
            var dynamicColor by remember { mutableStateOf(prefs.dynamicColor) }

            val dark = when (themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }

            val context = LocalContext.current
            val scheme = when {
                dynamicColor && Build.VERSION.SDK_INT >= 31 ->
                    if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

                dark -> darkScheme
                else -> lightScheme
            }

            // Иконки в системных панелях должны быть контрастными выбранной теме.
            val view = LocalView.current
            SideEffect {
                val window = (view.context as Activity).window
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }

            MaterialTheme(colorScheme = scheme) {
                App(
                    onThemeChange = { mode, dynamic ->
                        themeMode = mode
                        dynamicColor = dynamic
                    }
                )
            }
        }
    }
}

private val lightScheme = lightColorScheme(
    primary = ComposeColor(0xFF4B3FD1),
    onPrimary = ComposeColor(0xFFFFFFFF),
    primaryContainer = ComposeColor(0xFFE3DEFF),
    onPrimaryContainer = ComposeColor(0xFF130067),
    secondary = ComposeColor(0xFF5F5C71),
    secondaryContainer = ComposeColor(0xFFE5E0F9),
    onSecondaryContainer = ComposeColor(0xFF1B1A2C),
    background = ComposeColor(0xFFFDFBFF),
    surface = ComposeColor(0xFFFDFBFF),
    surfaceVariant = ComposeColor(0xFFE6E1EC)
)

private val darkScheme = darkColorScheme(
    primary = ComposeColor(0xFF6FDBC8),
    onPrimary = ComposeColor(0xFF003731),
    primaryContainer = ComposeColor(0xFF005047),
    onPrimaryContainer = ComposeColor(0xFF8CF8E4),
    secondary = ComposeColor(0xFFB2CCC5),
    onSecondary = ComposeColor(0xFF1D352F),
    secondaryContainer = ComposeColor(0xFF334B45),
    onSecondaryContainer = ComposeColor(0xFFCEE8E1),
    tertiary = ComposeColor(0xFFA8C7FA),
    onTertiary = ComposeColor(0xFF0A305F),
    background = ComposeColor(0xFF0F1413),
    onBackground = ComposeColor(0xFFDFE4E2),
    surface = ComposeColor(0xFF0F1413),
    onSurface = ComposeColor(0xFFDFE4E2),
    surfaceVariant = ComposeColor(0xFF3F4946),
    onSurfaceVariant = ComposeColor(0xFFBEC9C5),
    outline = ComposeColor(0xFF899390),
    outlineVariant = ComposeColor(0xFF3F4946),
    error = ComposeColor(0xFFFFB4AB),
    onError = ComposeColor(0xFF690005),
    errorContainer = ComposeColor(0xFF93000A),
    onErrorContainer = ComposeColor(0xFFFFDAD6),
    inverseSurface = ComposeColor(0xFFDFE4E2),
    inverseOnSurface = ComposeColor(0xFF2C3230),
    inversePrimary = ComposeColor(0xFF006B5E),
    surfaceTint = ComposeColor(0xFF6FDBC8)
)
