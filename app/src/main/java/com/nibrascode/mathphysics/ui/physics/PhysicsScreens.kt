package com.nibrascode.mathphysics.ui.physics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.physics.*
import com.nibrascode.mathphysics.engine.units.Quantity
import com.nibrascode.mathphysics.engine.units.UnitDef
import com.nibrascode.mathphysics.ui.common.*
import com.nibrascode.mathphysics.ui.more.FavoritesStrip
import com.nibrascode.mathphysics.ui.i18n.L10n
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

@Composable
fun formulaName(f: Formula): String = L10n.formula(f.id)?.let { stringResource(it) } ?: f.id

/** Pretty equation text, e.g. "R = v₀²·sin(2θ)/g". */
fun equationText(f: Formula): String = runCatching { val (l, r) = FormulaSolver.equation(f); Printer.pretty(l) + " = " + Printer.pretty(r) }.getOrDefault(f.equation)

fun symbolText(s: String): String = runCatching { Printer.pretty(Expr.Var(s)) }.getOrDefault(s)

@Composable
fun PhysicsHome() {
    val env = LocalEnv.current
    var query by rememberSaveable { mutableStateOf("") }
    val res = LocalResources.current
    ToolScaffold(stringResource(R.string.nav_physics), topLevel = true) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.label_search)) }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            val hits = FormulaLibrary.all.filter { f ->
                val name = L10n.formula(f.id)?.let { res.getString(it) } ?: f.id
                name.lowercase().contains(q) || f.id.replace('_', ' ').contains(q) || f.equation.lowercase().contains(q) || res.getString(L10n.topic(f.topic)).lowercase().contains(q)
            }
            if (hits.isEmpty()) Text(stringResource(R.string.label_no_results))
            hits.take(60).forEach { FormulaRow(it) }
        } else {
            FavoritesStrip()
            ElevatedCard(Modifier.fillMaxWidth().clickable { env.navigate("sims") }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Science, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(16.dp))
                    Text(stringResource(R.string.sim_title), style = MaterialTheme.typography.titleMedium)
                }
            }
            ElevatedCard(Modifier.fillMaxWidth().clickable { env.navigate("tables") }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.TableChart, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(16.dp))
                    Column {
                        Text(stringResource(R.string.fc_tables_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.fc_tables_subtitle), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Module.entries.forEach { m ->
                SectionTitle(stringResource(L10n.module(m)))
                Topic.entries.filter { it.module == m }.forEach { t ->
                    val n = FormulaLibrary.all.count { it.topic == t }
                    ListItem(headlineContent = { Text(stringResource(L10n.topic(t))) }, supportingContent = { Text(stringResource(R.string.ph_formula_count, n)) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }, modifier = Modifier.clickable { env.navigate("topic/${t.name}") })
                }
            }
        }
    }
}

@Composable
fun FormulaRow(f: Formula) {
    val env = LocalEnv.current
    ListItem(
        headlineContent = { Text(formulaName(f)) },
        supportingContent = { MathText(equationText(f)) },
        trailingContent = { if (f.premium && !env.premium) Icon(Icons.Default.Lock, stringResource(R.string.label_premium)) },
        modifier = Modifier.clickable { env.navigate("formula/${f.id}") }
    )
}

@Composable
fun TopicScreen(topic: String) {
    val t = Topic.entries.firstOrNull { it.name == topic } ?: Topic.KINEMATICS
    ToolScaffold(stringResource(L10n.topic(t))) {
        FormulaLibrary.all.filter { it.topic == t }.forEach { FormulaRow(it) }
    }
}

private fun typical(q: Quantity): Double = when (q) {
    Quantity.LENGTH -> 2.0; Quantity.TIME -> 2.0; Quantity.MASS -> 2.0; Quantity.SPEED -> 10.0; Quantity.ACCELERATION -> 2.0
    Quantity.FORCE -> 10.0; Quantity.ANGLE -> Math.toRadians(30.0); Quantity.DIMENSIONLESS -> 0.3; Quantity.VOLTAGE -> 12.0; Quantity.CURRENT -> 0.5
    Quantity.RESISTANCE -> 100.0; Quantity.CAPACITANCE -> 1e-4; Quantity.FREQUENCY -> 50.0; Quantity.SPRING_CONSTANT -> 50.0; Quantity.TEMPERATURE -> 300.0
    Quantity.PRESSURE -> 101325.0; Quantity.ENERGY -> 100.0; Quantity.POWER -> 60.0; Quantity.DENSITY -> 1000.0; Quantity.AREA -> 2.0; Quantity.VOLUME -> 1.0
    else -> 2.0
}

private fun initialUnit(q: Quantity): UnitDef = if (q == Quantity.ANGLE) q.units.first { it.id == "deg" } else q.siUnit

/** Editable known value with unit, plus a slider for live exploration. */
private class VarInput(val v: FVar) {
    var text by mutableStateOf("")
    var unit by mutableStateOf(initialUnit(v.quantity))
    var anchor by mutableStateOf(1.0)
    init {
        val si = v.default ?: typical(v.quantity)
        val shown = unit.fromSI(si)
        text = NumberFormatter.format(shown, 6); anchor = shown
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormulaScreen(id: String) {
    val env = LocalEnv.current
    val f = FormulaLibrary.byId[id] ?: return ToolScaffold("?") { ErrorCard(MathException(ErrorCode.INVALID_INPUT, id)) }
    var export by remember { mutableStateOf(false) }
    val name = formulaName(f)
    val legend = f.vars.map { v -> "${symbolText(v.symbol)} — ${stringResource(L10n.quantity(v.quantity))} [${v.quantity.siUnit.symbol.ifEmpty { "1" }}]" }
    if (export) com.nibrascode.mathphysics.ui.common.ExportDialog({ com.nibrascode.mathphysics.engine.export.ExportDoc(name, equationText(f), "", legend.map { it to "" }) }) { export = false }
    FavoriteScreen("formula:${f.id}") { ToolScaffold(name, actions = {
        if (!f.premium || env.premium) IconButton(onClick = { export = true }) { Icon(Icons.Default.Share, stringResource(R.string.export_formula)) }
    }) {
        if (f.premium && !env.premium) { MathText(equationText(f), big = true); PremiumGate {}; return@ToolScaffold }
        FormulaBody(f)
    } }
}

@Composable
private fun FormulaBody(f: Formula) {
    val env = LocalEnv.current
    var target by rememberSaveable(f.id) { mutableStateOf(f.vars.first().symbol) }
    val inputs = remember(f.id) { f.vars.associate { it.symbol to VarInput(it) } }
    var targetUnit by remember(f.id, target) { mutableStateOf(initialUnit(f.variable(target).quantity)) }
    var result by remember { mutableStateOf<Result<FormulaResult>?>(null) }
    var sig by rememberSaveable { mutableStateOf(0) }
    val known = f.vars.filter { it.symbol != target }
    val snapshot = known.map { inputs[it.symbol]!!.text to inputs[it.symbol]!!.unit.id }
    val dimOk = remember(f.id) { runCatching { FormulaSolver.checkDimensions(f); true }.getOrDefault(false) }

    LaunchedEffect(f.id, target, snapshot) {
        delay(40)
        result = withContext(Dispatchers.Default) {
            attempt {
                val kv = known.associate { v ->
                    val inp = inputs[v.symbol]!!
                    val x = parseNumber(inp.text) ?: throw MathException(ErrorCode.MISSING_VALUE, v.symbol)
                    v.symbol to KnownValue(x, inp.unit)
                }
                FormulaSolver.solve(f, target, kv)
            }
        }
    }

    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(L10n.topic(f.topic)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            MathText(equationText(f), big = true)
            if (dimOk) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.label_dimension_ok), style = MaterialTheme.typography.bodySmall)
            }
            f.vars.forEach { v -> Text("${symbolText(v.symbol)} — ${stringResource(L10n.quantity(v.quantity))}", style = MaterialTheme.typography.bodySmall) }
        }
    }

    SectionTitle(stringResource(R.string.label_solve_for))
    ChipRow(f.vars.map { it.symbol }, target, { symbolText(it) }) { target = it }

    // live figure
    val siValues: Map<String, Double> = buildMap {
        known.forEach { v -> val inp = inputs[v.symbol]!!; parseNumber(inp.text)?.let { put(v.symbol, inp.unit.toSI(it)) } }
        result?.getOrNull()?.answers?.firstOrNull()?.let { put(target, it.valueSI) }
    }
    if (FormulaFigures.supports(f.id)) {
        SectionTitle(stringResource(R.string.fig_live))
        FormulaFigures.Figure(f.id, siValues)
    }

    SectionTitle(stringResource(R.string.label_known_values))
    known.forEach { v -> VarEditor(inputs[v.symbol]!!, f.topic) }

    result?.onFailure { ErrorCard(it) }?.onSuccess { r ->
        val tv = f.variable(target)
        val fmt: (Double) -> String = { x -> if (sig == 0) env.fmt(x) else NumberFormatter.format(x, sig) }
        ResultCard(stringResource(R.string.label_result), r.answers.firstOrNull()?.exactness ?: Exactness.APPROXIMATE) {
            if (r.answers.isEmpty()) Text(stringResource(R.string.label_no_solution))
            r.answers.forEach { a -> MathText("${symbolText(target)} = ${fmt(targetUnit.fromSI(a.valueSI))} ${targetUnit.symbol}", big = true) }
            if (r.answers.size > 1 && r.steps.any { it.kind == StepKind.PERIODIC_SOLUTIONS }) Text(stringResource(R.string.fc_answers_more), style = MaterialTheme.typography.bodySmall)
            UnitPicker(tv.quantity, targetUnit) { targetUnit = it }
            Text(stringResource(R.string.fc_sig_figs), style = MaterialTheme.typography.labelMedium)
            ChipRow(listOf(0, 3, 4, 6, 8), sig, { n -> if (n == 0) stringResource(R.string.fc_sig_auto) else n.toString() }) { sig = it }
            r.answers.firstOrNull()?.rearranged?.let { e -> ValueRow(stringResource(R.string.label_rearranged), "${symbolText(target)} = ${Printer.pretty(e)}") }
            if (r.rejected.isNotEmpty()) ValueRow(stringResource(R.string.label_rejected), r.rejected.joinToString(", ") { env.fmt(it.first) })
            val res = r.answers.joinToString("; ") { "${symbolText(target)} = ${fmt(targetUnit.fromSI(it.valueSI))} ${targetUnit.symbol}" }
            ShareBar("formula:${f.id}", formulaName(f), equationText(f) + " | " + known.joinToString(", ") { "${symbolText(it.symbol)} = ${inputs[it.symbol]!!.text} ${inputs[it.symbol]!!.unit.symbol}" }, res, r.steps)
        }
        ResultCard(stringResource(R.string.label_explanation)) {
            Text(stringResource(R.string.expl_found, symbolText(target), equationText(f)))
            r.sensitivity.forEach { (sym, k) ->
                if (abs(k - 1) < 1e-9) Text(stringResource(R.string.expl_no_effect, symbolText(sym)))
                else Text(stringResource(R.string.expl_doubling, symbolText(sym), NumberFormatter.format(k, 4)))
            }
            if (r.answers.any { it.exactness == Exactness.APPROXIMATE }) Text(stringResource(R.string.expl_approx))
            if (r.answers.size > 1) Text(stringResource(R.string.expl_multi))
        }
        StepsCard(r.steps)
        // the same problem in the general equation solver (numeric root finding, all branches, graph-free steps)
        val knownSI = known.mapNotNull { v -> val inp = inputs[v.symbol]!!; parseNumber(inp.text)?.let { v.symbol to inp.unit.toSI(it) } }.toMap()
        if (knownSI.size == known.size) {
            val eq = remember(f.id, target, knownSI) { runCatching { FormulaTools.asEquation(f, target, knownSI) }.getOrNull() }
            if (eq != null) {
                OutlinedButton(onClick = { env.navigate("math/equation?q=" + android.net.Uri.encode(eq) + "&rad=true") }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Functions, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.fc_solve_as_equation))
                }
                Text(stringResource(R.string.fc_equation_hint), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun VarEditor(inp: VarInput, topic: Topic) {
    val v = inp.v
    val rows = remember(v.symbol, v.quantity, topic) { ReferenceData.forVariable(v.symbol, v.quantity, topic) }
    var picking by remember { mutableStateOf(false) }
    if (picking) RefPickerSheet(rows, onDismiss = { picking = false }) { r ->
        val shown = inp.unit.fromSI(r.valueSI)
        inp.text = NumberFormatter.format(shown, 10); inp.anchor = shown; picking = false
    }
    val problem = FormulaTools.check(v, parseNumber(inp.text)?.let { inp.unit.toSI(it) })
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(inp.text, { t -> inp.text = t; parseNumber(t)?.let { inp.anchor = it } }, "${symbolText(v.symbol)} — ${stringResource(L10n.quantity(v.quantity))}", Modifier.weight(1f),
                error = problem?.let { inputErrorText(it) },
                trailing = if (rows.isNotEmpty()) ({ IconButton(onClick = { picking = true }) { Icon(Icons.Default.TableChart, stringResource(R.string.fc_insert_value)) } }) else null)
            UnitPicker(v.quantity, inp.unit) { u ->
                // keep the physical value, convert the number shown
                parseNumber(inp.text)?.let { x -> val nx = u.fromSI(inp.unit.toSI(x)); inp.text = NumberFormatter.format(nx, 6); inp.anchor = nx }
                inp.unit = u
            }
        }
        val cur = parseNumber(inp.text) ?: return@Column
        val isAngle = v.quantity == Quantity.ANGLE && inp.unit.id == "deg"
        val range: ClosedFloatingPointRange<Float> = when {
            isAngle && v.constraint == Constraint.ACUTE -> 0f..90f
            isAngle -> -180f..180f
            else -> {
                val a = max(abs(inp.anchor), 1e-12) * 2
                val lo = if (v.constraint == Constraint.ANY) -a else 0.0
                lo.toFloat()..a.toFloat()
            }
        }
        Slider(cur.toFloat().coerceIn(range.start, range.endInclusive), { x -> inp.text = NumberFormatter.format(x.toDouble(), 4) }, valueRange = range, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitPicker(q: Quantity, selected: UnitDef, onSelect: (UnitDef) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (q.units.size <= 1) { Text(selected.symbol, style = MaterialTheme.typography.bodyLarge); return }
    Box {
        // the plain-number unit has no symbol: show "1" so the chip is not empty
        AssistChip(onClick = { open = true }, label = { Text(selected.symbol.ifEmpty { "1" }) }, trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) })
        DropdownMenu(open, { open = false }) {
            q.units.forEach { u -> DropdownMenuItem(text = { Text(u.symbol.ifEmpty { "1" }) }, onClick = { onSelect(u); open = false }) }
        }
    }
}
