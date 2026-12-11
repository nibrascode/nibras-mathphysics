package com.nibrascode.mathphysics.ui.common

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.export.ExportDoc
import com.nibrascode.mathphysics.engine.export.ExportFormat
import com.nibrascode.mathphysics.engine.export.ExportTheme
import com.nibrascode.mathphysics.ui.theme.LocalDarkTheme
import com.nibrascode.mathphysics.util.Exporter
import kotlinx.coroutines.launch

/** Choose PNG or PDF and a light or dark look (default: the app's current theme), then open the share sheet. */
@Composable
fun ExportDialog(doc: () -> ExportDoc, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var format by remember { mutableStateOf(ExportFormat.PNG) }
    val dark = LocalDarkTheme.current
    var theme by remember { mutableStateOf(ExportTheme.forDarkMode(dark)) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.export_format), style = MaterialTheme.typography.labelLarge)
                Column(Modifier.selectableGroup()) {
                    ExportFormat.entries.forEach { f -> RadioRow(f == format, stringResource(if (f == ExportFormat.PNG) R.string.export_png else R.string.export_pdf)) { format = f } }
                }
                Text(stringResource(R.string.export_look), style = MaterialTheme.typography.labelLarge)
                Column(Modifier.selectableGroup()) {
                    ExportTheme.entries.forEach { t -> RadioRow(t == theme, stringResource(if (t == ExportTheme.LIGHT) R.string.theme_light else R.string.theme_dark)) { theme = t } }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                if (format == ExportFormat.PDF && !env.premium) { Toast.makeText(ctx, R.string.premium_locked, Toast.LENGTH_SHORT).show(); env.navigate("premium"); return@TextButton }
                scope.launch {
                    try { Exporter.share(ctx, doc(), format, theme) } catch (_: Exception) { Toast.makeText(ctx, R.string.err_INVALID_INPUT, Toast.LENGTH_SHORT).show() }
                }
            }) { Text(stringResource(R.string.action_share)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
private fun RadioRow(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, onClick = onClick, role = Role.RadioButton), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null); Spacer(Modifier.width(12.dp)); Text(label)
    }
}
