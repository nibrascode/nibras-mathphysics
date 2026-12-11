package com.nibrascode.mathphysics

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.nibrascode.mathphysics.data.AppSettings
import com.nibrascode.mathphysics.privacy.CrashGuard
import com.nibrascode.mathphysics.privacy.Privacy
import com.nibrascode.mathphysics.privacy.PrivacyConsentDialog
import com.nibrascode.mathphysics.ui.NibrasRoot
import com.nibrascode.mathphysics.ui.theme.LocalDarkTheme
import com.nibrascode.mathphysics.ui.theme.NibrasTheme

class MainActivity : AppCompatActivity() {
    companion object {
        /** Route to open, set by the home-screen widgets. Only routes passing [safeRoute] are used. */
        const val EXTRA_ROUTE = "com.nibrascode.mathphysics.ROUTE"

        fun safeRoute(route: String?): String? = when {
            route == null -> null
            route == "calc" -> route
            route.startsWith("formula/") && com.nibrascode.mathphysics.engine.physics.FormulaLibrary.all.any { it.id == route.removePrefix("formula/") } -> route
            else -> null
        }
    }

    private val pendingRoute = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        safeRoute(intent.getStringExtra(EXTRA_ROUTE))?.let { pendingRoute.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null && intent?.getBooleanExtra(CrashGuard.EXTRA_RECOVERED, false) == true) {
            Toast.makeText(this, R.string.crash_recovered, Toast.LENGTH_LONG).show()
        }
        val container = (application as NibrasApp).container
        if (savedInstanceState == null) pendingRoute.value = safeRoute(intent?.getStringExtra(EXTRA_ROUTE))
        setContent {
            val settings by container.settings.settings.collectAsState(initial = AppSettings())
            var consented by rememberSaveable { mutableStateOf(Privacy.hasConsent(this)) }
            NibrasTheme(settings.theme, settings.pureBlack) {
                // status/navigation bar icons follow the app's theme, not only the system's (manual dark/light choice)
                val dark = LocalDarkTheme.current
                DisposableEffect(dark) {
                    val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b))
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    onDispose {}
                }
                if (consented) {
                    // the text size from Settings scales on top of the system font size
                    val d = androidx.compose.ui.platform.LocalDensity.current
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, com.nibrascode.mathphysics.ui.common.A11y.fontScale(d.fontScale, settings.fontScale))) {
                        NibrasRoot(container, settings, pendingRoute.value) { pendingRoute.value = null }
                    }
                } else {
                    // Nothing of the app is shown or stored until the user has accepted the privacy policy.
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
                    PrivacyConsentDialog(
                        onAgree = { Privacy.recordConsent(this); consented = true },
                        onDisagree = { finishAffinity() }
                    )
                }
            }
        }
    }
}
