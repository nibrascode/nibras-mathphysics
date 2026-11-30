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
import com.nibrascode.mathphysics.engine.series.Series
import com.nibrascode.mathphysics.engine.series.SeriesResult
import com.nibrascode.mathphysics.engine.stats.Distributions
import com.nibrascode.mathphysics.engine.stats.Statistics
import com.nibrascode.mathphysics.ui.common.*
import java.math.BigInteger
import kotlin.math.sqrt

@Composable
fun StatsScreen() {
    val env = LocalEnv.current
    var data by rememberSaveable { mutableStateOf("2, 4, 4, 4, 5, 5, 7, 9") }
    var ys by rememberSaveable { mutableStateOf("") }
    val f = env::fmt
    ToolScaffold(stringResource(R.string.math_stats)) {
        ExprField(data, { data = it }, stringResource(R.string.st_data), singleLine = false, minLines = 2)
        ExprField(ys, { ys = it }, stringResource(R.string.st_y) + " (" + stringResource(R.string.st_regression) + ", " + stringResource(R.string.label_optional) + ")", singleLine = false)
        val r = remember(data, env.settings) { attempt { Statistics.summary(Statistics.parse(data)) } }
        r.onFailure { if (data.isNotBlank()) ErrorCard(it) }.onSuccess { s ->
            ResultCard(stringResource(R.string.st_summary), Exactness.APPROXIMATE) {
                ValueRow(stringResource(R.string.st_n), s.n.toString()); ValueRow(stringResource(R.string.st_sum), f(s.sum))
                ValueRow(stringResource(R.string.st_mean), f(s.mean)); ValueRow(stringResource(R.string.st_median), f(s.median))
                ValueRow(stringResource(R.string.st_mode), s.modes.joinToString(", ") { f(it) }.ifEmpty { "—" })
                ValueRow(stringResource(R.string.st_min), f(s.min)); ValueRow(stringResource(R.string.st_max), f(s.max)); ValueRow(stringResource(R.string.st_range), f(s.range))
                ValueRow(stringResource(R.string.st_q1), f(s.q1)); ValueRow(stringResource(R.string.st_q3), f(s.q3)); ValueRow(stringResource(R.string.st_iqr), f(s.iqr))
                ValueRow(stringResource(R.string.st_var_pop), f(s.varPop)); s.varSample?.let { ValueRow(stringResource(R.string.st_var_sample), f(it)) }
                ValueRow(stringResource(R.string.st_sd_pop), f(s.sdPop)); s.sdSample?.let { ValueRow(stringResource(R.string.st_sd_sample), f(it)) }
                s.geometricMean?.let { ValueRow(stringResource(R.string.st_geo_mean), f(it)) }; s.harmonicMean?.let { ValueRow(stringResource(R.string.st_harm_mean), f(it)) }
                s.skewness?.let { ValueRow(stringResource(R.string.st_skew), f(it)) }
                ShareBar("stats", stringResource(R.string.math_stats), data, "x̄ = ${f(s.mean)}, s = ${s.sdSample?.let(f) ?: "—"}")
            }
            val xs = Statistics.parse(data).sorted()
            val counts = xs.groupingBy { it }.eachCount().toList()
            LinePlot(listOf(counts.map { it.first to it.second.toDouble() }), bars = true, height = 160.dp)
        }
        if (ys.isNotBlank()) {
            val reg = remember(data, ys) { attempt { val x = Statistics.parse(data); val y = Statistics.parse(ys); Triple(x, y, Statistics.linearRegression(x, y)) } }
            reg.onFailure { ErrorCard(it) }.onSuccess { (x, y, g) ->
                ResultCard(stringResource(R.string.st_regression), Exactness.APPROXIMATE) {
                    MathText("y = ${f(g.slope)}·x + ${f(g.intercept)}")
                    ValueRow(stringResource(R.string.st_r), f(g.r)); ValueRow("R²", f(g.r2))
                }
                val lo = x.min(); val hi = x.max()
                LinePlot(listOf(listOf(lo to g.slope * lo + g.intercept, hi to g.slope * hi + g.intercept)), points = x.indices.map { x[it] to y[it] })
            }
        }
    }
}

private enum class Dist(val label: Int, val params: List<String>, val discrete: Boolean) {
    NORMAL(R.string.pr_normal, listOf("μ", "σ"), false), BINOMIAL(R.string.pr_binomial, listOf("n", "p"), true), POISSON(R.string.pr_poisson, listOf("λ"), true),
    GEOMETRIC(R.string.pr_geometric, listOf("p"), true), EXPONENTIAL(R.string.pr_exponential, listOf("λ"), false), UNIFORM(R.string.pr_uniform, listOf("a", "b"), false),
    T(R.string.pr_t, listOf("ν"), false), CHI2(R.string.pr_chi2, listOf("k"), false)
}

@Composable
fun ProbabilityScreen() {
    val env = LocalEnv.current
    var dist by rememberSaveable { mutableStateOf(Dist.NORMAL) }
    val params = remember { mutableStateMapOf("μ" to "0", "σ" to "1", "n" to "10", "p" to "0.5", "λ" to "2", "a" to "0", "b" to "1", "ν" to "10", "k" to "3") }
    var x by rememberSaveable { mutableStateOf("1") }
    var prob by rememberSaveable { mutableStateOf("0.95") }
    ToolScaffold(stringResource(R.string.math_probability)) {
        ChipRow(Dist.entries, dist, { stringResource(it.label) }) { dist = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dist.params.forEach { p -> NumField(params[p] ?: "", { params[p] = it }, p, Modifier.weight(1f)) }
            NumField(x, { x = it }, if (dist.discrete) "k" else "x", Modifier.weight(1f))
        }
        if (dist == Dist.NORMAL) NumField(prob, { prob = it }, "p", Modifier.fillMaxWidth())
        val r = remember(dist, params.toMap(), x, prob) {
            attempt {
                fun p(k: String) = parseNumber(params[k] ?: "") ?: throw MathException(ErrorCode.MISSING_VALUE, k)
                val xv = parseNumber(x) ?: throw MathException(ErrorCode.MISSING_VALUE, "x")
                val k = xv.toInt()
                val (pdf, cdf) = when (dist) {
                    Dist.NORMAL -> Distributions.normalPdf(xv, p("μ"), p("σ")) to Distributions.normalCdf(xv, p("μ"), p("σ"))
                    Dist.BINOMIAL -> Distributions.binomialPmf(k, p("n").toInt(), p("p")) to Distributions.binomialCdf(k, p("n").toInt(), p("p"))
                    Dist.POISSON -> Distributions.poissonPmf(k, p("λ")) to Distributions.poissonCdf(k, p("λ"))
                    Dist.GEOMETRIC -> Distributions.geometricPmf(k, p("p")) to (1 - Math.pow(1 - p("p"), k.toDouble()))
                    Dist.EXPONENTIAL -> (if (xv < 0) 0.0 else p("λ") * kotlin.math.exp(-p("λ") * xv)) to Distributions.exponentialCdf(xv, p("λ"))
                    Dist.UNIFORM -> (if (xv < p("a") || xv > p("b")) 0.0 else 1 / (p("b") - p("a"))) to Distributions.uniformCdf(xv, p("a"), p("b"))
                    Dist.T -> Double.NaN to Distributions.studentTCdf(xv, p("ν"))
                    Dist.CHI2 -> Double.NaN to Distributions.chiSquareCdf(xv, p("k"))
                }
                val inv = if (dist == Dist.NORMAL) parseNumber(prob)?.let { Distributions.normalInv(it, p("μ"), p("σ")) } else null
                val curve: List<Pair<Double, Double>> = when (dist) {
                    Dist.NORMAL -> (0..200).map { i -> val t = p("μ") + p("σ") * (-4 + 8.0 * i / 200); t to Distributions.normalPdf(t, p("μ"), p("σ")) }
                    Dist.BINOMIAL -> (0..p("n").toInt().coerceAtMost(200)).map { it.toDouble() to Distributions.binomialPmf(it, p("n").toInt(), p("p")) }
                    Dist.POISSON -> (0..(p("λ") * 3 + 10).toInt().coerceAtMost(200)).map { it.toDouble() to Distributions.poissonPmf(it, p("λ")) }
                    Dist.GEOMETRIC -> (1..30).map { it.toDouble() to Distributions.geometricPmf(it, p("p")) }
                    Dist.EXPONENTIAL -> (0..200).map { i -> val t = 5.0 / p("λ") * i / 200; t to p("λ") * kotlin.math.exp(-p("λ") * t) }
                    else -> emptyList()
                }
                listOf(pdf, cdf, inv ?: Double.NaN) to curve
            }
        }
        r.onFailure { ErrorCard(it) }.onSuccess { (v, curve) ->
            ResultCard(exactness = Exactness.APPROXIMATE) {
                if (!v[0].isNaN()) ValueRow(stringResource(R.string.pr_pdf), env.fmt(v[0]))
                ValueRow(stringResource(R.string.pr_cdf), env.fmt(v[1]))
                ValueRow(stringResource(R.string.pr_upper), env.fmt(1 - v[1]))
                if (!v[2].isNaN()) ValueRow(stringResource(R.string.pr_inverse), env.fmt(v[2]))
            }
            if (curve.isNotEmpty()) LinePlot(listOf(curve), bars = dist.discrete, points = if (!v[0].isNaN()) listOf((parseNumber(x) ?: 0.0) to v[0]) else emptyList())
        }
    }
}

@Composable
fun NumberTheoryScreen() {
    var n by rememberSaveable { mutableStateOf("360") }
    var m by rememberSaveable { mutableStateOf("84") }
    ToolScaffold(stringResource(R.string.math_number)) {
        NumField(n, { n = it.filter { c -> c.isDigit() || c == '-' } }, stringResource(R.string.nt_number), Modifier.fillMaxWidth())
        NumField(m, { m = it.filter { c -> c.isDigit() || c == '-' } }, stringResource(R.string.nt_second), Modifier.fillMaxWidth())
        val r = remember(n, m) {
            attempt {
                val a = n.trim().toBigIntegerOrNull() ?: throw MathException(ErrorCode.NOT_INTEGER)
                if (a.bitLength() > 400) throw MathException(ErrorCode.NUMBER_TOO_LARGE)
                val rows = ArrayList<Pair<Int, String>>()
                val abs = a.abs()
                rows += R.string.nt_prime to (if (abs > BigInteger.ONE && NumberTheory.isPrime(abs)) "✓" else "✗")
                if (abs > BigInteger.ONE) NumberTheory.factorize(abs)?.let { f -> rows += R.string.nt_factor to f.joinToString(" · ") { (p, e) -> if (e > 1) "$p${NumberFormatter.superscript(e)}" else "$p" } }
                if (abs.signum() > 0 && abs.bitLength() < 50) rows += R.string.nt_divisors to NumberTheory.divisors(abs.toLong()).let { d -> if (d.size > 60) d.take(60).joinToString(", ") + " … (${d.size})" else d.joinToString(", ") + " (${d.size})" }
                if (abs.signum() > 0) NumberTheory.eulerPhi(abs)?.let { rows += R.string.nt_phi to it.toString() }
                rows += R.string.nt_next_prime to NumberTheory.nextPrime(a).toString()
                m.trim().toBigIntegerOrNull()?.let { b -> rows += R.string.nt_gcd to NumberTheory.gcd(a, b).toString(); rows += R.string.nt_lcm to NumberTheory.lcm(a, b).toString() }
                rows
            }
        }
        r.onFailure { if (n.isNotBlank()) ErrorCard(it) }.onSuccess { rows ->
            ResultCard(exactness = Exactness.EXACT) { rows.forEach { (l, v) -> ValueRow(stringResource(l), v) } }
        }
    }
}

@Composable
fun CombinatoricsScreen() {
    var n by rememberSaveable { mutableStateOf("10") }
    var k by rememberSaveable { mutableStateOf("3") }
    ToolScaffold(stringResource(R.string.math_combinatorics)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(n, { n = it.filter(Char::isDigit) }, stringResource(R.string.cb_n), Modifier.weight(1f))
            NumField(k, { k = it.filter(Char::isDigit) }, stringResource(R.string.cb_k), Modifier.weight(1f))
        }
        val r = remember(n, k) {
            attempt {
                val nv = n.toLongOrNull() ?: throw MathException(ErrorCode.NOT_INTEGER); val kv = k.toLongOrNull() ?: 0L
                if (nv > 5000) throw MathException(ErrorCode.NUMBER_TOO_LARGE)
                val fact = (2..nv).fold(BigInteger.ONE) { a, i -> a.multiply(BigInteger.valueOf(i)) }
                listOf(
                    R.string.cb_perm to Combinatorics.choose(nv, kv, true).toString(),
                    R.string.cb_comb to Combinatorics.choose(nv, kv, false).toString(),
                    R.string.cb_rep to "nᵏ = ${BigInteger.valueOf(nv).pow(kv.toInt().coerceAtMost(5000))};  C(n+k−1, k) = ${Combinatorics.choose(nv + kv - 1, kv, false)}",
                    R.string.cb_fact to fact.toString().let { if (it.length > 400) it.take(40) + "… (${it.length} digits)" else it }
                )
            }
        }
        r.onFailure { ErrorCard(it) }.onSuccess { rows -> ResultCard(exactness = Exactness.EXACT) { rows.forEach { (l, v) -> ValueRow(stringResource(l), v) } } }
    }
}

@Composable
fun SeriesScreen() {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(0) }
    var term by rememberSaveable { mutableStateOf("1/n^2") }
    var from by rememberSaveable { mutableStateOf("1") }
    var to by rememberSaveable { mutableStateOf("10") }
    var a1 by rememberSaveable { mutableStateOf("2") }
    var d by rememberSaveable { mutableStateOf("3") }
    var cnt by rememberSaveable { mutableStateOf("10") }
    var res by remember { mutableStateOf<Result<SeriesResult>?>(null) }
    val modes = listOf(R.string.se_sum, R.string.se_product, R.string.se_infinite, R.string.se_arith, R.string.se_geom)
    ToolScaffold(stringResource(R.string.math_series)) {
        ChipRow(modes.indices.toList(), mode, { stringResource(modes[it]) }) { mode = it; res = null }
        if (mode <= 2) {
            ExprField(term, { term = it }, stringResource(R.string.se_term))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField(from, { from = it }, "n₀", Modifier.weight(1f))
                if (mode != 2) NumField(to, { to = it }, "N", Modifier.weight(1f))
            }
            SolveButton(stringResource(R.string.action_calculate)) {
                scope.compute({
                    val e = Parser.parseExpr(term); val v = e.variables().firstOrNull() ?: "n"
                    val f0 = from.trim().toLongOrNull() ?: throw MathException(ErrorCode.NOT_INTEGER)
                    if (mode == 2) Series.infinite(e, v, f0) else Series.sum(e, v, f0, to.trim().toLongOrNull() ?: throw MathException(ErrorCode.NOT_INTEGER), mode == 1)
                }) { res = it }
            }
            res?.onFailure { ErrorCard(it) }?.onSuccess { r ->
                ResultCard(exactness = r.exactness) {
                    if (r.converges == false) Text(stringResource(R.string.se_diverges))
                    r.exact?.let { MathText("= " + NumberFormatter.formatRational(it), big = true) }
                    if (r.converges != false) MathText("≈ " + env.fmt(r.value))
                    ShareBar("series", stringResource(modes[mode]), term, r.exact?.let { NumberFormatter.formatRational(it) } ?: env.fmt(r.value), r.steps)
                }
                StepsCard(r.steps)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField(a1, { a1 = it }, stringResource(R.string.se_first), Modifier.weight(1f))
                NumField(d, { d = it }, stringResource(if (mode == 3) R.string.se_diff else R.string.se_ratio), Modifier.weight(1f))
                NumField(cnt, { cnt = it.filter(Char::isDigit) }, stringResource(R.string.se_count), Modifier.weight(1f))
            }
            val r = remember(mode, a1, d, cnt) {
                attempt {
                    val a = parseRational(a1) ?: throw MathException(ErrorCode.MISSING_VALUE); val q = parseRational(d) ?: throw MathException(ErrorCode.MISSING_VALUE)
                    val n = cnt.toLongOrNull() ?: throw MathException(ErrorCode.NOT_INTEGER)
                    val (an, sn) = if (mode == 3) Series.arithmetic(a, q, n) else Series.geometric(a, q, n.toInt())
                    Triple(an, sn, if (mode == 4) Series.geometricInfinite(a, q) else null)
                }
            }
            r.onFailure { ErrorCard(it) }.onSuccess { (an, sn, inf) ->
                ResultCard(exactness = Exactness.EXACT) {
                    ValueRow(stringResource(R.string.se_nth), NumberFormatter.formatRational(an) + if (an.den != BigInteger.ONE) "  ≈ ${env.fmt(an.toDouble())}" else "")
                    ValueRow(stringResource(R.string.se_partial), NumberFormatter.formatRational(sn) + if (sn.den != BigInteger.ONE) "  ≈ ${env.fmt(sn.toDouble())}" else "")
                    if (mode == 4) ValueRow(stringResource(R.string.se_inf_sum), inf?.let { NumberFormatter.formatRational(it) } ?: stringResource(R.string.se_diverges))
                }
            }
        }
    }
}
