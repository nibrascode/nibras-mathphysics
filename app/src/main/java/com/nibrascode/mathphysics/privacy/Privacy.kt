package com.nibrascode.mathphysics.privacy

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.nibrascode.mathphysics.R
import java.util.Locale

/** Privacy policy location and the first-launch consent record (AppGallery Review Guideline 7.5). */
object Privacy {
    const val SITE = "https://m.nibrascode.com"
    const val CONTACT_EMAIL = "nibrascode@gmail.com"

    /** Bump when the policy changes materially so users are asked again. */
    private const val CONSENT_VERSION = 1
    private const val PREFS = "privacy"
    private const val KEY_CONSENT = "consent_version"
    private const val KEY_CONSENT_TIME = "consent_time"

    /** Languages published at m.nibrascode.com/<lang>/formulas/ (English is at the root). */
    private val SITE_LANGUAGES = setOf("ar", "az", "de", "es", "fa", "fr", "hi", "id", "ja", "ko", "pt", "ru", "tr", "ur", "zh")

    fun policyUrl(ctx: Context): String {
        val locale: Locale = ctx.resources.configuration.locales.takeIf { !it.isEmpty }?.get(0) ?: Locale.getDefault()
        val lang = when (val l = locale.language) { "in" -> "id"; "iw" -> "he"; else -> l }
        return if (lang in SITE_LANGUAGES) "$SITE/$lang/formulas/" else "$SITE/formulas/"
    }

    fun hasConsent(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_CONSENT, 0) >= CONSENT_VERSION

    fun recordConsent(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_CONSENT, CONSENT_VERSION).putLong(KEY_CONSENT_TIME, System.currentTimeMillis()).apply()
    }

    /** Opens the policy in a browser; falls back to showing the address when no browser is installed. */
    fun openPolicy(ctx: Context) {
        val url = policyUrl(ctx)
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(ctx, ctx.getString(R.string.privacy_no_browser, url), Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(ctx, ctx.getString(R.string.privacy_no_browser, url), Toast.LENGTH_LONG).show()
        }
    }
}

/** Link row to the privacy policy, used in Settings and About. */
@Composable
fun PrivacyPolicyLink(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    ListItem(
        headlineContent = { Text(stringResource(R.string.privacy_title)) },
        supportingContent = { Text(Privacy.policyUrl(ctx), style = MaterialTheme.typography.bodySmall) },
        leadingContent = { Icon(Icons.Default.PrivacyTip, null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
        modifier = modifier.fillMaxWidth().clickable { Privacy.openPolicy(ctx) }
    )
}

/**
 * Shown on first launch, before any other content. It cannot be dismissed by Back or by tapping outside:
 * the user has to choose. Agree stores consent; Disagree closes the app (and it will ask again next time).
 */
@Composable
fun PrivacyConsentDialog(onAgree: () -> Unit, onDisagree: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        icon = { Icon(Icons.Default.PrivacyTip, null) },
        title = { Text(stringResource(R.string.privacy_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.privacy_intro))
                TextButton(onClick = { Privacy.openPolicy(ctx) }, contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.privacy_read), textDecoration = TextDecoration.Underline)
                }
                Text(Privacy.policyUrl(ctx), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.privacy_consent_note), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { Button(onClick = onAgree) { Text(stringResource(R.string.privacy_agree)) } },
        dismissButton = { TextButton(onClick = onDisagree) { Text(stringResource(R.string.privacy_disagree)) } }
    )
}
