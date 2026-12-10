package com.nibrascode.mathphysics.ui.math

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.solve.*
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import com.nibrascode.mathphysics.ui.common.*

fun solutionText(s: Solution, sig: Int): String {
    val num = if (s.value.isReal) NumberFormatter.format(s.value.re, sig) else NumberFormatter.formatComplex(s.value, sig)
    val ex = s.exact?.let { Printer.pretty(it) }
    return when {
        ex == null || s.value.re.isNaN() -> ex ?: num
        ex == num -> ex
        else -> "$ex ≈ $num"
    } + if (s.multiplicity > 1) "  (×${s.multiplicity})" else ""
}

@Composable
/** [radians]: solve in radian mode whatever the app setting (equations sent from a formula, whose angles are in rad). */
fun EquationScreen(initial: String?, radians: Boolean = false) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf(initial ?: "") }
    var variable by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var res by remember { mutableStateOf<Result<SolveResult>?>(null) }
    fun run() = scope.compute({
        EquationSolver.solveText(text, variable.trim().ifEmpty { null }, EquationSolver.Options(if (radians) AngleMode.RAD else env.settings.angle, parseNumber(from), parseNumber(to)))
    }) { res = it }
    LaunchedEffect(initial) { if (!initial.isNullOrBlank()) run() }
    ToolScaffold(stringResource(R.string.math_equation)) {
        ExprField(text, { text = it }, stringResource(R.string.hint_equation))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(variable, { variable = it }, stringResource(R.string.label_variable), Modifier.weight(1f))
            NumField(from, { from = it }, stringResource(R.string.label_from), Modifier.weight(1f))
            NumField(to, { to = it }, stringResource(R.string.label_to), Modifier.weight(1f))
        }
        SolveButton(enabled = text.isNotBlank()) { run() }
        res?.onFailure { ErrorCard(it) }?.onSuccess { r ->
            val approx = r.solutions.any { it.exactness == Exactness.APPROXIMATE }
            ResultCard(stringResource(R.string.label_solutions), if (r.solutions.isEmpty()) null else if (approx) Exactness.APPROXIMATE else Exactness.EXACT) {
                when (r.kind) {
                    SolveKind.IDENTITY -> Text(stringResource(R.string.label_all_real))
                    SolveKind.NO_SOLUTION -> Text(stringResource(R.string.label_no_solution))
                    SolveKind.NO_REAL_SOLUTION -> Text(stringResource(R.string.label_no_real))
                    SolveKind.SOLUTIONS -> {}
                }
                r.solutions.forEach { s -> MathText("${Printer.prettyName(r.variable)} = " + solutionText(s, env.settings.precision) + if (s.periodic) "  + k·T" else "", big = r.solutions.size <= 2) }
                if (r.rejected.isNotEmpty()) {
                    HorizontalDivider()
                    Text(stringResource(R.string.label_rejected), style = MaterialTheme.typography.labelLarge)
                    r.rejected.forEach { rj -> MathText("${rj.text}  ✗") }
                }
                ShareBar("equation", stringResource(R.string.math_equation), text, r.solutions.joinToString("; ") { solutionText(it, env.settings.precision) }.ifEmpty { r.kind.name }, r.steps)
            }
            StepsCard(r.steps)
        }
    }
}

@Composable
fun SystemScreen(initial: String? = null) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf(initial?.replace(';', '\n') ?: "2x + y = 5\nx - y = 1") }
    var res by remember { mutableStateOf<Result<SystemResult>?>(null) }
    LaunchedEffect(initial) { if (!initial.isNullOrBlank()) scope.compute({ Systems.solveText(text.lines(), env.settings.angle) }) { res = it } }
    ToolScaffold(stringResource(R.string.math_system)) {
        ExprField(text, { text = it }, stringResource(R.string.hint_system), singleLine = false, minLines = 3)
        SolveButton(enabled = text.isNotBlank()) { scope.compute({ Systems.solveText(text.lines(), env.settings.angle) }) { res = it } }
        res?.onFailure { ErrorCard(it) }?.onSuccess { r ->
            ResultCard(exactness = r.exactness) {
                when (r.kind) {
                    SystemKind.NONE -> Text(stringResource(R.string.label_no_solution))
                    SystemKind.INFINITE -> Text(stringResource(R.string.step_SYSTEM_INFINITE, r.variables.joinToString()))
                    else -> {}
                }
                r.solutions.forEachIndexed { i, m ->
                    if (r.solutions.size > 1) Text("#${i + 1}", style = MaterialTheme.typography.labelLarge)
                    m.forEach { (k, v) -> MathText("${Printer.prettyName(k)} = $v") }
                }
                ShareBar("system", stringResource(R.string.math_system), text.replace("\n", "; "), r.solutions.joinToString(" | ") { m -> m.entries.joinToString(", ") { "${it.key} = ${it.value}" } }, r.steps)
            }
            StepsCard(r.steps)
        }
    }
}

@Composable
fun InequalityScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var res by remember { mutableStateOf<Result<InequalityResult>?>(null) }
    ToolScaffold(stringResource(R.string.math_inequality)) {
        ExprField(text, { text = it }, stringResource(R.string.hint_inequality))
        Ltr { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("<", "≤", ">", "≥", "≠").forEach { s -> AssistChip(onClick = { text += " $s " }, label = { Text(s) }) } } }
        SolveButton(enabled = text.isNotBlank()) { scope.compute({ InequalitySolver.solveText(text, env.settings.angle) }) { res = it } }
        res?.onFailure { ErrorCard(it) }?.onSuccess { r ->
            ResultCard(exactness = r.exactness) {
                MathText("${Printer.prettyName(r.variable)} ∈ " + r.format(), big = true)
                ShareBar("inequality", stringResource(R.string.math_inequality), text, r.format(), r.steps)
            }
            StepsCard(r.steps)
        }
    }
}

@Composable
fun SimplifyScreen(initial: String?) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf(initial ?: "") }
    var res by remember { mutableStateOf<Result<Triple<String, String, Double?>>?>(null) }
    fun run() = scope.compute({
        val e = Parser.parseExpr(text)
        Simplifier.withAngle(env.settings.angle) {
            val s = Simplifier.simplify(e)
            val x = Simplifier.expand(e)
            val v = if (e.variables().isEmpty()) runCatching { Evaluator.eval(e, EvalContext(env.settings.angle)) }.getOrNull() else null
            Triple(Printer.pretty(s), Printer.pretty(x), v)
        }
    }) { res = it }
    LaunchedEffect(initial) { if (!initial.isNullOrBlank()) run() }
    ToolScaffold(stringResource(R.string.math_simplify)) {
        ExprField(text, { text = it }, stringResource(R.string.hint_expression))
        SolveButton(stringResource(R.string.action_calculate), enabled = text.isNotBlank()) { run() }
        res?.onFailure { ErrorCard(it) }?.onSuccess { (s, x, v) ->
            ResultCard(exactness = Exactness.EXACT) {
                ValueRow(stringResource(R.string.label_simplified), s)
                ValueRow(stringResource(R.string.label_expanded), x)
                v?.let { ValueRow(stringResource(R.string.label_value_num), "≈ " + env.fmt(it)) }
                ShareBar("simplify", stringResource(R.string.math_simplify), text, s)
            }
        }
    }
}
