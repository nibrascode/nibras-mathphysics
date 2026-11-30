package com.nibrascode.mathphysics.ui.tools

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.MathException
import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.units.ConverterCategory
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

@Composable
fun ConverterScreen() {
    val env = LocalEnv.current
    var cat by rememberSaveable { mutableStateOf(ConverterCategory.LENGTH) }
    var value by rememberSaveable { mutableStateOf("1") }
    var fromId by rememberSaveable(cat) { mutableStateOf(cat.quantity.units[0].id) }
    var toId by rememberSaveable(cat) { mutableStateOf(cat.quantity.units.getOrElse(1) { cat.quantity.units[0] }.id) }
    val from = Units.get(fromId); val to = Units.get(toId)
    ToolScaffold(stringResource(R.string.conv_title)) {
        ChipRow(ConverterCategory.entries, cat, { stringResource(L10n.quantity(it.quantity)) }) { cat = it }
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
            ResultCard {
                MathText("${formatBig(bd, 20)} ${from.symbol} = ${formatBig(out, env.settings.precision)} ${to.symbol}", big = true)
                ShareBar("convert", stringResource(R.string.conv_title), "${value} ${from.symbol} → ${to.symbol}", "${formatBig(out, env.settings.precision)} ${to.symbol}")
            }
            ResultCard(stringResource(R.string.conv_all)) {
                cat.quantity.units.forEach { u -> ValueRow(u.symbol, formatBig(Units.convert(bd, from, u), env.settings.precision)) }
            }
        }
    }
}
