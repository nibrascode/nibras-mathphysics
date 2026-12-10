package com.nibrascode.mathphysics.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.data.Favorites
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.i18n.L10n
import com.nibrascode.mathphysics.ui.math.MATH_TOOLS
import com.nibrascode.mathphysics.ui.science.scienceTitle
import com.nibrascode.mathphysics.ui.sim.simTitle
import com.nibrascode.mathphysics.ui.three.threeTitle
import kotlinx.coroutines.launch

/** Localized title of a starred screen, or null when it no longer exists. */
@Composable
fun favoriteTitle(id: String): String? {
    val key = id.substringAfter(':')
    val res: Int? = when (id.substringBefore(':')) {
        "formula" -> L10n.formula(key)
        "math" -> MATH_TOOLS.firstOrNull { it.id == key }?.title
        "science" -> scienceTitle(key)
        "three" -> threeTitle(key)
        "sim" -> simTitle(key)
        "screen" -> when (key) { "converter" -> R.string.conv_title; "scan" -> R.string.scan_title; "tables" -> R.string.fc_tables_title; "quiz" -> R.string.quiz_title; "exam" -> R.string.exam_title; "flashcards" -> R.string.flash_title; else -> null }
        else -> null
    }
    return res?.let { stringResource(it) }
}

fun favoriteIcon(id: String): ImageVector = when (id.substringBefore(':')) {
    "formula" -> Icons.Default.Science; "math" -> Icons.Default.Functions; "science" -> Icons.Default.Biotech
    "three" -> Icons.Default.ViewInAr; "sim" -> Icons.Default.PlayCircle; else -> Icons.Default.Build
}

/** Horizontal quick-access row of starred screens; shows nothing when there are none. */
@Composable
fun FavoritesStrip(modifier: Modifier = Modifier) {
    val env = LocalEnv.current
    val favs by env.container.settings.favorites.collectAsState(initial = emptyList())
    if (favs.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Star, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary); Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.fav_quick), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { env.navigate("favorites") }) { Text(stringResource(R.string.fav_all)) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            favs.forEach { id ->
                val title = favoriteTitle(id) ?: return@forEach
                val route = Favorites.route(id) ?: return@forEach
                AssistChip(onClick = { env.navigate(route) }, label = { Text(title, maxLines = 1) },
                    leadingIcon = { Icon(favoriteIcon(id), null, Modifier.size(18.dp)) })
            }
        }
    }
}

@Composable
fun FavoritesScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val favs by env.container.settings.favorites.collectAsState(initial = emptyList())
    ToolScaffold(stringResource(R.string.fav_title)) {
        if (favs.isEmpty()) Text(stringResource(R.string.fav_empty), Modifier.padding(vertical = 24.dp))
        favs.forEach { id ->
            val title = favoriteTitle(id)
            val route = Favorites.route(id)
            ListItem(
                headlineContent = { Text(title ?: id) },
                leadingContent = { Icon(favoriteIcon(id), null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = {
                    IconButton(onClick = { scope.launch { try { env.container.settings.toggleFavorite(id) } catch (_: Exception) {} } }) {
                        Icon(Icons.Default.Star, stringResource(R.string.fav_remove), tint = MaterialTheme.colorScheme.tertiary)
                    }
                },
                modifier = Modifier.clickable(enabled = title != null && route != null) { route?.let(env.navigate) }
            )
        }
        Text(stringResource(R.string.fav_hint), style = MaterialTheme.typography.bodySmall)
    }
}
