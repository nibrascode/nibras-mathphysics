package com.nibrascode.mathphysics.ui.math

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.calculus.*
import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.solve.RootFinding
import com.nibrascode.mathphysics.engine.symbolic.Derivative
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import com.nibrascode.mathphysics.ui.common.*

private fun singleVar(e: Expr, given: String): String = given.trim().ifEmpty { e.variables().firstOrNull() ?: "x" }

@Composable
fun DerivativeScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var v by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(1) }
    var at by rememberSaveable { mutableStateOf("") }
    data class DRes(val x: String, val d: Expr, val steps: List<Step>, val value: Double?)
    var res by remember { mutableStateOf<Result<DRes>?>(null) }
    ToolScaffold(stringResource(com.nibrascode.mathphysics.R.string.math_derivative)) {
        ExprField(text, { text = it }, stringResource(com.nibrascode.mathphysics.R.string.hint_function))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(v, { v = it }, stringResource(com.nibrascode.mathphysics.R.string.label_variable), Modifier.weight(1f))
            NumField(at, { at = it }, "x₀ (" + stringResource(com.nibrascode.mathphysics.R.string.label_optional) + ")", Modifier.weight(1f))
        }
        ChipRow(listOf(1, 2, 3, 4), order, { "d${if (it > 1) superscriptOf(it) else ""}/dx${if (it > 1) superscriptOf(it) else ""}" }) { order = it }
        SolveButton(enabled = text.isNotBlank()) {
            scope.compute({
                val e = Parser.parseExpr(text); val x = singleVar(e, v)
                val tr = Derivative.Trace()
                val d = Simplifier.withAngle(env.settings.angle) { Derivative.nth(e, x, order, tr) }
                val steps = ArrayList<Step>()
                steps += Step(StepKind.GIVEN, Printer.pretty(e))
                tr.rules.forEach { steps += Step(StepKind.DIFF_RULE, "", listOf(it)) }
                steps += Step(StepKind.SIMPLIFY, Printer.pretty(d))
                val value = parseNumber(at)?.let { p -> Evaluator.eval(d, EvalContext(env.settings.angle, mapOf(x to p))) }
                value?.let { steps += Step(StepKind.SUBSTITUTE, "$x = ${at.trim()} → ${NumberFormatter.format(it)}") }
                DRes(x, d, steps, value)
            }) { res = it }
        }
        res?.onFailure { ErrorCard(it) }?.onSuccess { r ->
            ResultCard(exactness = Exactness.EXACT) {
                MathText("f${"′".repeat(order.coerceAtMost(3))}(${r.x}) = " + Printer.pretty(r.d), big = true)
                r.value?.let { ValueRow("f${"′".repeat(order.coerceAtMost(3))}(${at.trim()})", env.fmt(it)) }
                ShareBar("derivative", stringResource(com.nibrascode.mathphysics.R.string.math_derivative), text, Printer.pretty(r.d), r.steps)
            }
            StepsCard(r.steps)
        }
    }
}

fun superscriptOf(n: Int) = NumberFormatter.superscript(n)

@Composable
fun IntegralScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var v by rememberSaveable { mutableStateOf("") }
    var definite by rememberSaveable { mutableStateOf(false) }
    var a by rememberSaveable { mutableStateOf("0") }
    var b by rememberSaveable { mutableStateOf("1") }
    var res by remember { mutableStateOf<Result<IntegralResult>?>(null) }
    ToolScaffold(stringResource(R.string.math_integral)) {
        ExprField(text, { text = it }, stringResource(R.string.hint_function))
        NumField(v, { v = it }, stringResource(R.string.label_variable), Modifier.fillMaxWidth())
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Switch(definite, { definite = it }); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.field_definite)) }
        if (definite) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(a, { a = it }, stringResource(R.string.field_lower), Modifier.weight(1f))
            NumField(b, { b = it }, stringResource(R.string.field_upper), Modifier.weight(1f))
        }
        SolveButton(enabled = text.isNotBlank()) {
            scope.compute({
                val e = Parser.parseExpr(text); val x = singleVar(e, v)
                if (definite) Integrals.definite(e, x, Parser.parseExpr(a), Parser.parseExpr(b), env.settings.angle) else Integrals.indefinite(e, x)
            }) { res = it }
        }
        res?.onFailure { ErrorCard(it) }?.onSuccess { r ->
            ResultCard(exactness = r.exactness) {
                if (r.divergent) Text(stringResource(R.string.step_LIMIT_DNE))
                if (!definite) r.antiderivative?.let { MathText("∫ = " + Printer.pretty(it) + " + C", big = true) }
                r.exactValue?.let { MathText("= " + Printer.pretty(it), big = true) }
                r.value?.let { MathText("≈ " + env.fmt(it)) }
                r.errorEstimate?.takeIf { it > 0 }?.let { ValueRow("±", NumberFormatter.format(it, 3)) }
                val out = r.exactValue?.let(Printer::pretty) ?: r.value?.let(env::fmt) ?: r.antiderivative?.let { Printer.pretty(it) + " + C" } ?: ""
                ShareBar("integral", stringResource(R.string.math_integral), text + if (definite) " [$a, $b]" else "", out, r.steps)
            }
            StepsCard(r.steps)
            if (definite) {
                val e = remember(text) { runCatching { Parser.parseExpr(text) }.getOrNull() }
                val av = parseNumber(a); val bv = parseNumber(b)
                if (e != null && av != null && bv != null && av < bv) {
                    val x = singleVar(e, v)
                    val f = remember(e, x) { Compiler.compile(e, listOf(x), env.settings.angle) }
                    val pts = (0..200).map { val t = av + (bv - av) * it / 200; t to f(doubleArrayOf(t)) }
                    LinePlot(listOf(pts), bars = true)
                }
            }
        }
    }
}

@Composable
fun LimitScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("sin(x)/x") }
    var v by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableStateOf("0") }
    var side by rememberSaveable { mutableStateOf(LimitSide.BOTH) }
    var res by remember { mutableStateOf<Result<LimitResult>?>(null) }
    ToolScaffold(stringResource(R.string.math_limit)) {
        ExprField(text, { text = it }, stringResource(R.string.hint_function))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(v, { v = it }, stringResource(R.string.label_variable), Modifier.weight(1f))
            NumField(at, { at = it }, stringResource(R.string.field_point) + " (inf)", Modifier.weight(1f))
        }
        ChipRow(LimitSide.entries, side, { stringResource(when (it) { LimitSide.BOTH -> R.string.side_both; LimitSide.LEFT -> R.string.side_left; LimitSide.RIGHT -> R.string.side_right }) }) { side = it }
        SolveButton(enabled = text.isNotBlank() && at.isNotBlank()) {
            scope.compute({ val e = Parser.parseExpr(text); Limits.limit(e, singleVar(e, v), Parser.parseExpr(at), side) }) { res = it }
        }
        res?.onFailure { ErrorCard(it) }?.onSuccess { r ->
            ResultCard(exactness = r.exactness) {
                val txt = r.exact?.let(Printer::pretty) ?: r.value?.let(env::fmt) ?: stringResource(R.string.step_LIMIT_DNE)
                MathText("lim = $txt", big = true)
                if (r.exact != null && r.value != null && r.value.isFinite()) MathText("≈ " + env.fmt(r.value))
                ShareBar("limit", stringResource(R.string.math_limit), "$text, → $at", txt, r.steps)
            }
            StepsCard(r.steps)
        }
    }
}

@Composable
fun OdeScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var numeric by rememberSaveable { mutableStateOf(true) }
    var rhs by rememberSaveable { mutableStateOf("-y + sin(x)") }
    var order by rememberSaveable { mutableStateOf(1) }
    var x0 by rememberSaveable { mutableStateOf("0") }
    var y0 by rememberSaveable { mutableStateOf("1") }
    var xEnd by rememberSaveable { mutableStateOf("10") }
    var ca by rememberSaveable { mutableStateOf("1") }; var cb by rememberSaveable { mutableStateOf("2") }; var cc by rememberSaveable { mutableStateOf("5") }
    var num by remember { mutableStateOf<Result<OdeSolution>?>(null) }
    var closed by remember { mutableStateOf<Result<Pair<String, List<Step>>>?>(null) }
    ToolScaffold(stringResource(R.string.math_ode)) {
        ChipRow(listOf(true, false), numeric, { stringResource(if (it) R.string.ode_numeric else R.string.ode_constant) }) { numeric = it }
        if (numeric) {
            ChipRow(listOf(1, 2, 3), order, { "y" + "′".repeat(it) }) { order = it }
            ExprField(rhs, { rhs = it }, "y" + "′".repeat(order) + " = …")
            Text(stringResource(R.string.ode_hint), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField(x0, { x0 = it }, "x₀", Modifier.weight(1f)); NumField(xEnd, { xEnd = it }, stringResource(R.string.ode_x_end), Modifier.weight(1f))
            }
            NumField(y0, { y0 = it }, stringResource(R.string.ode_initial), Modifier.fillMaxWidth())
            SolveButton {
                scope.compute({
                    val init = y0.split(',', ';').map { parseNumber(it) ?: throw MathException(ErrorCode.INVALID_INPUT, it) }
                    if (init.size != order) throw MathException(ErrorCode.MISSING_VALUE, "y(x₀)")
                    val a = parseNumber(x0) ?: throw MathException(ErrorCode.INVALID_INPUT); val b = parseNumber(xEnd) ?: throw MathException(ErrorCode.INVALID_INPUT)
                    OdeSolver.solve(Parser.parseExpr(rhs, ParseOptions(knownVariables = setOf("y1", "y2", "y3"), splitIdentifiers = false)), order, a, init.toDoubleArray(), b, 400, true, env.settings.angle)
                }) { num = it }
            }
            num?.onFailure { ErrorCard(it) }?.onSuccess { s ->
                ResultCard(exactness = Exactness.APPROXIMATE) {
                    ValueRow(stringResource(R.string.ode_value_at) + " (x = ${env.fmt(s.xs.last())})", env.fmt(s.ys.last()[0]))
                    LinePlot(listOf(s.xs.indices.map { s.xs[it] to s.ys[it][0] }) + if (order > 1) listOf(s.xs.indices.map { s.xs[it] to s.ys[it][1] }) else emptyList())
                    ShareBar("ode", stringResource(R.string.math_ode), "y${"′".repeat(order)} = $rhs; y($x0) = $y0", "y(${env.fmt(s.xs.last())}) ≈ ${env.fmt(s.ys.last()[0])}", s.steps)
                }
                StepsCard(s.steps)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField(ca, { ca = it }, "a", Modifier.weight(1f)); NumField(cb, { cb = it }, "b", Modifier.weight(1f)); NumField(cc, { cc = it }, "c", Modifier.weight(1f))
            }
            SolveButton { scope.compute({ OdeSolver.secondOrderHomogeneous(parseNumber(ca) ?: 0.0, parseNumber(cb) ?: 0.0, parseNumber(cc) ?: 0.0) }) { closed = it } }
            closed?.onFailure { ErrorCard(it) }?.onSuccess { (sol, steps) ->
                ResultCard(exactness = Exactness.EXACT) { MathText(sol, big = true); ShareBar("ode", stringResource(R.string.math_ode), "${ca}y″ + ${cb}y′ + ${cc}y = 0", sol, steps) }
                StepsCard(steps)
            }
        }
    }
}

@Composable
fun NumericScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var method by rememberSaveable { mutableStateOf(0) }
    var text by rememberSaveable { mutableStateOf("x^3 - 2x - 5") }
    var p0 by rememberSaveable { mutableStateOf("2") }
    var p1 by rememberSaveable { mutableStateOf("3") }
    var n by rememberSaveable { mutableStateOf("10") }
    data class Out(val value: Double?, val iterations: List<RootFinding.Iteration>, val reference: Double?, val steps: List<Step>)
    var res by remember { mutableStateOf<Result<Out>?>(null) }
    val names = listOf(R.string.nm_newton, R.string.nm_bisection, R.string.nm_secant, R.string.nm_trapezoid, R.string.nm_simpson)
    ToolScaffold(stringResource(R.string.math_numeric)) {
        ChipRow(names.indices.toList(), method, { stringResource(names[it]) }) { method = it }
        ExprField(text, { text = it }, stringResource(R.string.hint_function))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(p0, { p0 = it }, if (method >= 3) stringResource(R.string.field_lower) else stringResource(R.string.nm_start), Modifier.weight(1f))
            if (method != 0) NumField(p1, { p1 = it }, if (method >= 3) stringResource(R.string.field_upper) else stringResource(R.string.nm_second), Modifier.weight(1f))
            if (method >= 3) NumField(n, { n = it }, stringResource(R.string.nm_n), Modifier.weight(1f))
        }
        SolveButton {
            scope.compute({
                val e = Parser.parseExpr(text); val x = e.variables().firstOrNull() ?: "x"
                val f0 = Compiler.compile(e, listOf(x), env.settings.angle); val f = { t: Double -> f0(doubleArrayOf(t)) }
                val a = parseNumber(p0) ?: throw MathException(ErrorCode.INVALID_INPUT); val b = parseNumber(p1) ?: 0.0
                when (method) {
                    0 -> { val d = Compiler.compile(Derivative.derive(e, x), listOf(x), env.settings.angle)
                        val (r, it) = RootFinding.newton(f, { t -> d(doubleArrayOf(t)) }, a); Out(r, it, null, listOf(Step(StepKind.NEWTON_ITERATION, "xₙ₊₁ = xₙ − f(xₙ)/f′(xₙ)"))) }
                    1 -> { val (r, it) = RootFinding.bisection(f, a, b); Out(r, it, null, listOf(Step(StepKind.BISECTION_ITERATION, "m = (a + b)/2"))) }
                    2 -> { val (r, it) = RootFinding.secant(f, a, b); Out(r, it, null, listOf(Step(StepKind.SECANT_ITERATION, "xₙ₊₁ = xₙ − f(xₙ)(xₙ − xₙ₋₁)/(f(xₙ) − f(xₙ₋₁))"))) }
                    else -> { val k = n.toIntOrNull()?.coerceIn(1, 100000) ?: 10
                        val v = if (method == 3) NumericIntegrator.trapezoid(f, a, b, k) else NumericIntegrator.simpson(f, a, b, k)
                        val ref = NumericIntegrator.integrate(f, a, b).value
                        Out(v, emptyList(), ref, listOf(Step(StepKind.NUMERIC_INTEGRATION, if (method == 3) "h/2·[f₀ + 2f₁ + … + fₙ]" else "h/3·[f₀ + 4f₁ + 2f₂ + … + fₙ]", listOf(NumberFormatter.format(kotlin.math.abs(v - ref), 3))))) }
                }
            }) { res = it }
        }
        res?.onFailure { ErrorCard(it) }?.onSuccess { o ->
            ResultCard(exactness = Exactness.APPROXIMATE) {
                if (o.value == null) Text(stringResource(R.string.nm_no_converge)) else MathText((if (method < 3) "x ≈ " else "≈ ") + env.fmt(o.value), big = true)
                o.reference?.let { ValueRow(stringResource(R.string.nm_reference), env.fmt(it)) }
                if (o.iterations.isNotEmpty()) {
                    Text(stringResource(R.string.nm_iterations), style = MaterialTheme.typography.labelLarge)
                    o.iterations.take(30).forEach { ValueRow("n = ${it.n}", "x = ${NumberFormatter.format(it.x, 12)}   f = ${NumberFormatter.format(it.fx, 3)}") }
                    LinePlot(listOf(o.iterations.map { it.n.toDouble() to it.x }), height = 160.dp)
                }
                ShareBar("numeric", stringResource(names[method]), text, o.value?.let(env::fmt) ?: "—", o.steps)
            }
            StepsCard(o.steps)
        }
    }
}
