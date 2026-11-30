package com.nibrascode.mathphysics

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.nibrascode.mathphysics.data.AppSettings
import com.nibrascode.mathphysics.ui.NibrasRoot
import com.nibrascode.mathphysics.ui.theme.NibrasTheme

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as NibrasApp).container
        setContent {
            val settings by container.settings.settings.collectAsState(initial = AppSettings())
            NibrasTheme(settings.theme) { NibrasRoot(container, settings) }
        }
    }
}
