package com.nibrascode.mathphysics.ui.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.core.Exactness
import com.nibrascode.mathphysics.engine.core.MathException
import com.nibrascode.mathphysics.engine.units.ConverterCategory
import com.nibrascode.mathphysics.engine.units.UnitSearch
import com.nibrascode.mathphysics.engine.units.Units
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.i18n.L10n
import com.nibrascode.mathphysics.ui.physics.UnitPicker
import java.math.BigDecimal
import java.math.MathContext

fun formatBig(x: BigDecimal, sig: Int): String {
    val r = x.round(MathContext(sig)).stripTrailingZeros()
    val exp = r.precision() - r.scale() - 1
    return if (exp in -6..15) r.toPlainString() else r.toString().replace("E+", "×10^").replace("E", "×10^")
}

/** Offline unit converter: categories, exact factors, swap, search and "5 ft to m" quick conversions. */
@Composable
fun ConverterScreen() {
    val env = LocalEnv.current
    var cat by rememberSaveable { mutableStateOf(ConverterCategory.LENGTH) }
    var value by rememberSaveable { mutableStateOf("1") }
    var fromId by rememberSaveable { mutableStateOf("m") }
    var toId by rememberSaveable { mutableStateOf("km") }
    var query by rememberSaveable { mutableStateOf("") }
    val ids = cat.quantity.unitIds
    if (fromId !in ids) fromId = ids[0]
    if (toId !in ids) toId = ids.getOrElse(1) { ids[0] }
    fun pick(c: ConverterCategory, f: String, t: String? = null) {
        cat = c; fromId = f
        toId = t ?: c.quantity.unitIds.firstOrNull { it != f } ?: f
    }
    val from = Units.get(fromId); val to = Units.get(toId)
    val sig = env.settings.precision
    val catNames = ConverterCategory.entries.associateWith { stringResource(L10n.quantity(it.quantity)) }
    ToolScaffold(stringResource(R.string.conv_title)) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.conv_search)) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, stringResource(R.string.action_clear)) } })
        if (query.isNotBlank()) {
            val quick = remember(query) { UnitSearch.quick(query) }
            if (quick != null) {
                ResultCard(catNames.getValue(quick.category), Exactness.EXACT.takeIf { quick.from.exact && quick.to.exact }) {
                    MathText("${formatBig(quick.value, 20)} ${quick.from.symbol} = ${formatBig(quick.result, sig)} ${quick.to.symbol}", big = true)
                    TextButton(onClick = { pick(quick.category, quick.from.id, quick.to.id); value = quick.value.toPlainString(); query = "" }) { Text(stringResource(R.string.conv_use)) }
                }
            } else {
                val hits = remember(query, catNames) { UnitSearch.search(query) { catNames.getValue(it) } }
                if (hits.isEmpty()) Text(stringResource(R.string.conv_no_match), style = MaterialTheme.typography.bodyMedium)
                hits.forEach { h ->
                    ListItem(headlineContent = { Text(h.unit.symbol.ifEmpty { h.unit.id }) }, supportingContent = { Text(catNames.getValue(h.category)) },
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { pick(h.category, h.unit.id); query = "" })
                }
            }
            return@ToolScaffold
        }
        ChipRow(ConverterCategory.entries, cat, { catNames.getValue(it) }) { pick(it, it.quantity.unitIds[0]) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(value, { value = it }, stringResource(R.string.label_value), Modifier.weight(1f))
            UnitPicker(cat.quantity, from) { fromId = it.id }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { val t = fromId; fromId = toId; toId = t }) { Icon(Icons.Default.SwapVert, stringResource(R.string.action_swap)) }
            Text(stringResource(R.string.label_to)); Spacer(Modifier.width(8.dp))
            UnitPicker(cat.quantity, to) { toId = it.id }
        }
        val r = remember(value, fromId, toId) {
            attempt {
                val bd = runCatching { BigDecimal(value.trim().replace(',', '.')) }.getOrNull() ?: throw MathException(ErrorCode.INVALID_INPUT, value)
                bd to Units.convert(bd, from, to)
            }
        }
        r.onFailure { if (value.isNotBlank()) ErrorCard(it) }.onSuccess { (bd, out) ->
            val factor = remember(fromId, toId) { Units.factor(from, to) }
            ResultCard(exactness = if (factor?.exact == true || (from.exact && to.exact)) Exactness.EXACT else Exactness.APPROXIMATE) {
                MathText("${formatBig(bd, 20)} ${from.symbol} = ${formatBig(out, sig)} ${to.symbol}", big = true)
                factor?.let { f ->
                    ValueRow(stringResource(R.string.conv_factor), "1 ${from.symbol} = ${if (f.exact) f.value.toPlainString().take(60) else formatBig(f.value, sig)} ${to.symbol}")
                    Text(stringResource(if (f.exact) R.string.conv_exact else R.string.conv_rounded), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ShareBar("convert", stringResource(R.string.conv_title), "$value ${from.symbol} → ${to.symbol}", "${formatBig(out, sig)} ${to.symbol}")
            }
            ResultCard(stringResource(R.string.conv_all)) {
                cat.quantity.units.forEach { u -> ValueRow(u.symbol, formatBig(Units.convert(bd, from, u), sig)) }
            }
        }
    }
}
