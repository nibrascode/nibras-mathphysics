package com.nibrascode.mathphysics.ui.more

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import android.net.Uri
import androidx.compose.runtime.saveable.rememberSaveable
import com.nibrascode.mathphysics.data.HistoryLinks
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.nibrascode.mathphysics.BuildConfig
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.data.Premium
import com.nibrascode.mathphysics.data.ThemeMode
import com.nibrascode.mathphysics.engine.core.AngleMode
import com.nibrascode.mathphysics.privacy.Privacy
import com.nibrascode.mathphysics.privacy.PrivacyPolicyLink
import com.nibrascode.mathphysics.ui.common.*
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private data class MoreItem(val route: String, val label: Int, val icon: ImageVector)

@Composable
fun MoreScreen() {
    val env = LocalEnv.current
    val items = listOfNotNull(
        MoreItem("quiz", R.string.quiz_title, Icons.Default.EmojiEvents),
        MoreItem("exam", R.string.exam_title, Icons.Default.Timer),
        MoreItem("flashcards", R.string.flash_title, Icons.Default.Style),
        MoreItem("three", R.string.td_title, Icons.Default.ViewInAr),
        MoreItem("science", R.string.sci_title, Icons.Default.Biotech),
        MoreItem("sims", R.string.sim_title, Icons.Default.Science),
        MoreItem("science/periodic", R.string.sci_periodic, Icons.Default.GridView),
        MoreItem("science/constants", R.string.sci_constants, Icons.Default.Tag),
        MoreItem("tables", R.string.fc_tables_title, Icons.Default.TableChart),
        MoreItem("converter", R.string.conv_title, Icons.Default.SwapHoriz),
        MoreItem("scan", R.string.scan_title, Icons.Default.DocumentScanner),
        MoreItem("favorites", R.string.fav_title, Icons.Default.Star),
        MoreItem("history", R.string.history_title, Icons.Default.History),
        // Nothing can be bought yet (no in-app payments are integrated), so the Premium page is hidden until it can.
        if (BuildConfig.PREMIUM_ENFORCED) MoreItem("premium", R.string.premium_title, Icons.Default.WorkspacePremium) else null,
        MoreItem("settings", R.string.settings_title, Icons.Default.Settings),
        MoreItem("about", R.string.settings_about, Icons.Default.Info),
    )
    ToolScaffold(stringResource(R.string.nav_more), topLevel = true) {
        items.forEach { it ->
            ListItem(headlineContent = { Text(stringResource(it.label)) }, leadingContent = { Icon(it.icon, null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }, modifier = Modifier.clickable { env.navigate(it.route) })
        }
    }
}

@Composable
fun HistoryScreen() {
    val env = LocalEnv.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val limit = if (env.premium) 1000 else Premium.FREE_HISTORY_LIMIT
    val items by env.container.db.history().recent(limit).collectAsState(initial = emptyList())
    val df = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    var category by rememberSaveable { mutableStateOf(HistoryLinks.Category.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val present = remember(items) { items.map { HistoryLinks.category(it.tool) }.toSet() }
    val shown = remember(items, category, query) { HistoryLinks.filter(items, category, query) }
    ToolScaffold(stringResource(R.string.history_title), actions = {
        if (items.isNotEmpty()) IconButton(onClick = { scope.launch { env.container.db.history().clear() } }) { Icon(Icons.Default.DeleteSweep, stringResource(R.string.action_clear)) }
    }) {
        if (items.isEmpty()) Text(stringResource(R.string.history_empty), Modifier.padding(24.dp))
        if (!env.premium) Text(stringResource(R.string.history_free_limit, Premium.FREE_HISTORY_LIMIT), style = MaterialTheme.typography.bodySmall)
        if (items.isNotEmpty()) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.hist_search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
            val cats = HistoryLinks.Category.entries.filter { it == HistoryLinks.Category.ALL || it in present }
            if (cats.size > 2) ChipRow(cats, category, { stringResource(historyCategoryLabel(it)) }) { category = it }
            if (shown.isEmpty()) Text(stringResource(R.string.hist_no_match))
        }
        shown.forEach { h ->
            val route = HistoryLinks.route(h.tool, h.input, Uri::encode)
            ElevatedCard(Modifier.fillMaxWidth().clickable(enabled = route != null) { route?.let(env.navigate) }) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(df.format(Date(h.time)) + " · " + stringResource(historyCategoryLabel(HistoryLinks.category(h.tool))),
                            style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        if (route != null) IconButton(onClick = { env.navigate(route) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.hist_open)) }
                        IconButton(onClick = { copy(ctx, h.input + "\n" + h.result) }) { Icon(Icons.Default.ContentCopy, stringResource(R.string.action_copy)) }
                        IconButton(onClick = { scope.launch { env.container.db.history().delete(h.id) } }) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
                    }
                    MathText(h.input)
                    MathText("= " + h.result)
                }
            }
        }
    }
}

private fun historyCategoryLabel(c: HistoryLinks.Category) = when (c) {
    HistoryLinks.Category.ALL -> R.string.hist_cat_all; HistoryLinks.Category.CALC -> R.string.hist_cat_calc
    HistoryLinks.Category.ALGEBRA -> R.string.hist_cat_algebra; HistoryLinks.Category.CALCULUS -> R.string.hist_cat_calculus
    HistoryLinks.Category.PHYSICS -> R.string.hist_cat_physics; HistoryLinks.Category.OTHER -> R.string.hist_cat_other
}

private val LANGS = listOf("" to null, "en" to "English", "az" to "Azərbaycanca", "ar" to "العربية", "tr" to "Türkçe", "ru" to "Русский",
    "fr" to "Français", "de" to "Deutsch", "es" to "Español", "pt" to "Português", "id" to "Bahasa Indonesia", "ur" to "اردو")

@Composable
fun SettingsScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val repo = env.container.settings
    val currentLang = AppCompatDelegate.getApplicationLocales().takeIf { !it.isEmpty }?.get(0)?.language?.let { if (it == "in") "id" else it } ?: ""
    ToolScaffold(stringResource(R.string.settings_title)) {
        SectionTitle(stringResource(R.string.settings_language))
        LANGS.forEach { (tag, name) ->
            Row(Modifier.fillMaxWidth().clickable { AppCompatDelegate.setApplicationLocales(if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)) },
                verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = currentLang == tag, onClick = null); Spacer(Modifier.width(8.dp))
                Text(name ?: stringResource(R.string.settings_lang_system))
            }
        }
        SectionTitle(stringResource(R.string.settings_theme))
        ChipRow(ThemeMode.entries, env.settings.theme, { stringResource(when (it) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark }) }) {
            scope.launch { repo.setTheme(it) }
        }
        Row(Modifier.fillMaxWidth().clickable { scope.launch { repo.setPureBlack(!env.settings.pureBlack) } }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.theme_pure_black))
                Text(stringResource(R.string.theme_pure_black_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = env.settings.pureBlack, onCheckedChange = { v -> scope.launch { repo.setPureBlack(v) } })
        }
        SectionTitle(stringResource(R.string.settings_text_size))
        val scales = com.nibrascode.mathphysics.ui.common.A11y.FONT_SCALES
        ChipRow(scales, com.nibrascode.mathphysics.ui.common.A11y.nearestScale(env.settings.fontScale), { "${Math.round(it * 100)}%" }) { scope.launch { repo.setFontScale(it) } }
        Text(stringResource(R.string.settings_text_size_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionTitle(stringResource(R.string.settings_angle))
        ChipRow(AngleMode.entries, env.settings.angle, { stringResource(when (it) { AngleMode.RAD -> R.string.angle_rad; AngleMode.DEG -> R.string.angle_deg; AngleMode.GRAD -> R.string.angle_grad }) }) {
            scope.launch { repo.setAngle(it) }
        }
        SectionTitle(stringResource(R.string.settings_precision))
        LabeledSlider(stringResource(R.string.settings_precision), env.settings.precision.toFloat(), 4f..16f, env.settings.precision.toString(), steps = 11) {
            scope.launch { repo.setPrecision(Math.round(it)) }
        }
        SectionTitle(stringResource(R.string.privacy_title))
        PrivacyPolicyLink()
    }
}

@Composable
fun PremiumScreen() {
    val env = LocalEnv.current
    ToolScaffold(stringResource(R.string.premium_title)) {
        Icon(Icons.Default.WorkspacePremium, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.tertiary)
        Text(stringResource(R.string.premium_desc), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.premium_free_note), style = MaterialTheme.typography.bodyMedium)
        when {
            !BuildConfig.PREMIUM_ENFORCED -> AssistChip(onClick = {}, label = { Text(stringResource(R.string.premium_dev)) }, leadingIcon = { Icon(Icons.Default.LockOpen, null) })
            env.settings.premiumPurchased -> AssistChip(onClick = {}, label = { Text(stringResource(R.string.premium_active)) }, leadingIcon = { Icon(Icons.Default.Verified, null) })
            else -> {
                // TODO(billing): connect Google Play Billing here; on a verified purchase call settings.setPremium(true).
                Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.premium_unlock)) }
                Text(stringResource(R.string.premium_unavailable), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun AboutScreen() {
    ToolScaffold(stringResource(R.string.settings_about)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME))
        Text(stringResource(R.string.about_developer))
        Text(stringResource(R.string.about_contact, Privacy.CONTACT_EMAIL))
        Text(stringResource(R.string.about_text))
        PrivacyPolicyLink()
        SectionTitle(stringResource(R.string.about_licenses))
        Text(stringResource(R.string.about_licenses_text), style = MaterialTheme.typography.bodySmall)
    }
}
