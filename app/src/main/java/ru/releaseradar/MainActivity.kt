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
    primary = ComposeColor(0xFFC5BFFF),
    onPrimary = ComposeColor(0xFF241A8C),
    primaryContainer = ComposeColor(0xFF3B2FB3),
    onPrimaryContainer = ComposeColor(0xFFE3DEFF),
    secondary = ComposeColor(0xFFC9C3DD),
    secondaryContainer = ComposeColor(0xFF3F3B52),
    onSecondaryContainer = ComposeColor(0xFFE5E0F9),
    background = ComposeColor(0xFF141218),
    surface = ComposeColor(0xFF141218),
    surfaceVariant = ComposeColor(0xFF48454E)
)
