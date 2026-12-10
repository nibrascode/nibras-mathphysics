package com.nibrascode.mathphysics.ui.physics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.core.NumberFormatter
import com.nibrascode.mathphysics.engine.physics.*
import com.nibrascode.mathphysics.engine.units.Quantity
import com.nibrascode.mathphysics.engine.units.UnitDef
import com.nibrascode.mathphysics.engine.units.Units
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.i18n.L10n

/** Display name of a reference row: material, material pair, planet or constant, plus its qualifier. */
@Composable
fun refName(r: RefValue): String {
    val res = LocalResources.current
    fun item(k: String) = L10n.refItem(k)?.let { res.getString(it) } ?: k
    val base = r.item.split('+').joinToString(" – ") { item(it) }
    val note = L10n.refNote(r.note.name)?.let { res.getString(it) }
    return if (note != null) "$base ($note)" else base
}

/** The SI unit a row is shown in (from its table, or matched by dimension for constants). */
fun refUnit(r: RefValue): UnitDef? {
    if (r.table != RefTable.CONSTANTS) return r.table.quantity.siUnit.takeIf { it.symbol.isNotEmpty() }
    return Quantity.entries.firstOrNull { it != Quantity.OPTICAL_POWER && it.dim == r.dim && it.siUnit.dim == r.dim }?.siUnit?.takeIf { it.symbol.isNotEmpty() }
        ?: Units.allUnits.firstOrNull { it.dim == r.dim && it.factorD == 1.0 && it.offsetD == 0.0 && it.symbol.isNotEmpty() }
}

/** SI base-unit text for a dimension with no named unit, e.g. m³·kg⁻¹·s⁻² for G. */
fun siBaseText(d: com.nibrascode.mathphysics.engine.units.Dim): String {
    val sym = listOf("m", "kg", "s", "A", "K", "mol", "cd", "bit")
    val sup = mapOf('-' to '⁻', '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹')
    return d.e.indices.filter { !d.e[it].isZero }.joinToString("·") { i ->
        val p = d.e[i]
        if (p.isInteger && p.num == java.math.BigInteger.ONE) sym[i] else sym[i] + p.toString().map { sup[it] ?: it }.joinToString("")
    }
}

fun refValueText(r: RefValue, sig: Int = 10): String {
    val unit = refUnit(r)?.symbol ?: siBaseText(r.dim)
    return NumberFormatter.format(r.valueSI, sig) + if (unit.isNotEmpty()) " $unit" else ""
}

/** Short message under a formula input when its value cannot be used. */
@Composable
fun inputErrorText(code: ErrorCode): String = stringResource(
    when (code) {
        ErrorCode.ZERO_NOT_ALLOWED -> R.string.fc_err_positive
        ErrorCode.NEGATIVE_NOT_ALLOWED -> R.string.fc_err_nonneg
        ErrorCode.INVALID_INPUT -> R.string.fc_err_acute
        else -> R.string.fc_err_number
    }
)

/** Bottom sheet listing the table values that fit one formula input; picking one fills the field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefPickerSheet(rows: List<RefValue>, onDismiss: () -> Unit, onPick: (RefValue) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { Text(stringResource(R.string.fc_insert_value), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(8.dp)) }
            if (rows.isEmpty()) item { Text(stringResource(R.string.fc_no_table), Modifier.padding(8.dp)) }
            rows.groupBy { it.table }.forEach { (t, list) ->
                item(key = "h" + t.name) { SectionTitle(stringResource(L10n.refTable(t))) }
                items(list, key = { it.id }) { r -> RefRow(r) { onPick(r) } }
            }
            item { Text(stringResource(R.string.fc_tables_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)) }
        }
    }
}

@Composable
private fun RefRow(r: RefValue, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(refName(r)) },
        supportingContent = { Ltr { Text(refValueText(r), fontFamily = FontFamily.Monospace) } },
        trailingContent = r.display?.let { d -> { Ltr { Text(d, fontFamily = FontFamily.Monospace) } } },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

/** All reference tables, searchable; tapping a value copies it. */
@Composable
fun ReferenceTablesScreen() {
    val ctx = LocalContext.current
    val res = LocalResources.current
    var query by rememberSaveable { mutableStateOf("") }
    var table by rememberSaveable { mutableStateOf<RefTable?>(null) }
    ToolScaffold(stringResource(R.string.fc_tables_title)) {
        Text(stringResource(R.string.fc_tables_subtitle), style = MaterialTheme.typography.bodyMedium)
        val env = com.nibrascode.mathphysics.ui.common.LocalEnv.current
        OutlinedButton(onClick = { env.navigate("science/constants") }) { Text(stringResource(R.string.sci_constants)) }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_search)) },
            leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
        ChipRow(listOf<RefTable?>(null) + RefTable.entries, table, { t -> if (t == null) stringResource(R.string.hist_cat_all) else stringResource(L10n.refTable(t)) }) { table = it }
        val q = query.trim().lowercase()
        RefTable.entries.filter { table == null || it == table }.forEach { t ->
            val rows = ReferenceData.table(t).filter { r ->
                q.isEmpty() || r.item.split('+').any { k -> (L10n.refItem(k)?.let { res.getString(it) } ?: k).lowercase().contains(q) } ||
                    r.display?.lowercase()?.contains(q) == true || res.getString(L10n.refTable(t)).lowercase().contains(q)
            }
            if (rows.isEmpty()) return@forEach
            SectionTitle(stringResource(L10n.refTable(t)))
            rows.forEach { r -> RefRow(r) { copy(ctx, NumberFormatter.format(r.valueSI, 12, pretty = false)) } }
        }
        Text(stringResource(R.string.fc_tables_note), style = MaterialTheme.typography.bodySmall)
    }
}
