package com.disisot.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disisot.app.data.settings.ThemeMode
import com.disisot.app.ui.navigation.DanceNavDisplay
import com.disisot.app.ui.theme.DanceTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as DanceApp).container

        setContent {
            val themeMode by container.themePreferences.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.LIGHT)
            val dark = themeMode == ThemeMode.DARK
            SystemBarsFollowTheme(dark)
            DanceTheme(darkTheme = dark) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    DanceNavDisplay()
                }
            }
        }
    }

    /** Íconos de la barra de estado claros u oscuros según el tema de la app, no el del sistema. */
    @Composable
    private fun SystemBarsFollowTheme(dark: Boolean) {
        LaunchedEffect(dark) {
            val style = if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            }
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
    }
}
