package com.nibrascode.mathphysics.engine.series

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import kotlin.math.abs
import kotlin.math.max

data class SeriesResult(val exact: Rational?, val value: Double, val exactness: Exactness, val steps: List<Step>, val terms: List<String> = emptyList(), val converges: Boolean? = null)

object Series {
    fun arithmetic(a1: Rational, d: Rational, n: Long): Pair<Rational, Rational> {
        if (n < 1) throw MathException(ErrorCode.INVALID_INPUT)
        val an = a1 + d * Rational.of(n - 1)
        val sn = Rational.of(n) * (a1 + an) / Rational.TWO
        return an to sn
    }

    fun geometric(a1: Rational, r: Rational, n: Int): Pair<Rational, Rational> {
        if (n < 1 || n > 2000) throw MathException(ErrorCode.INVALID_INPUT)
        val an = a1 * r.pow(n - 1)
        val sn = if (r.isOne) a1 * Rational.of(n.toLong()) else a1 * (Rational.ONE - r.pow(n)) / (Rational.ONE - r)
        return an to sn
    }

    /** Sum of an infinite geometric series; null if |r| ≥ 1 (divergent). */
    fun geometricInfinite(a1: Rational, r: Rational): Rational? = if (r.abs() >= Rational.ONE) null else a1 / (Rational.ONE - r)

    /** Σ_{n=from}^{to} f(n), exact when every term is rational. */
    fun sum(f: Expr, v: String, from: Long, to: Long, product: Boolean = false): SeriesResult {
        if (to < from) throw MathException(ErrorCode.INVALID_INPUT)
        if (to - from > 1_000_000) throw MathException(ErrorCode.NUMBER_TOO_LARGE)
        val fs = Simplifier.simplify(f)
        var exact: Rational? = if (product) Rational.ONE else Rational.ZERO
        var acc = if (product) 1.0 else 0.0
        var comp = 0.0
        val terms = ArrayList<String>()
        val useExact = to - from <= 5000
        for (n in from..to) {
            val t = Evaluator.eval(fs, EvalContext(vars = mapOf(v to n.toDouble())))
            if (product) acc *= t else { val y = t - comp; val s = acc + y; comp = (s - acc) - y; acc = s }
            if (exact != null && useExact) {
                val te = try { Evaluator.evalExact(fs, mapOf(v to Rational.of(n))) } catch (_: MathException) { null }
                exact = if (te == null) null else try { if (product) exact * te else exact + te } catch (_: MathException) { null }
            }
            if (terms.size < 8) terms.add(NumberFormatter.format(t, 8))
        }
        if (!useExact) exact = null
        val steps = listOf(Step(StepKind.SUBSTITUTE, terms.joinToString(if (product) " · " else " + ") + if (to - from >= 8) " …" else ""))
        val value = exact?.toDouble() ?: acc
        return SeriesResult(exact, value, if (exact != null) Exactness.EXACT else Exactness.APPROXIMATE, steps, terms)
    }

    /**
     * Estimates Σ_{n=from}^{∞} f(n) from partial sums with Aitken/Shanks acceleration.
     * Reports divergence if the terms do not tend to 0 or partial sums keep growing.
     */
    fun infinite(f: Expr, v: String, from: Long): SeriesResult {
        val fs = Simplifier.simplify(f)
        val g = Compiler.compile(fs, listOf(v))
        val arr = DoubleArray(1)
        val term = { n: Long -> arr[0] = n.toDouble(); g(arr) }
        val checkpoints = listOf(1_000L, 10_000L, 100_000L, 1_000_000L)
        val partial = ArrayList<Double>()
        var s = 0.0; var comp = 0.0; var n = from
        for (cp in checkpoints) {
            while (n < from + cp) { val t = term(n); if (!t.isFinite()) throw MathException(ErrorCode.DOMAIN, "n=$n"); val y = t - comp; val q = s + y; comp = (q - s) - y; s = q; n++ }
            partial.add(s)
        }
        val lastTerm = abs(term(n))
        val steps = ArrayList<Step>()
        steps.add(Step(StepKind.LIMIT_NUMERIC, checkpoints.zip(partial).joinToString("\n") { "S(${it.first}) = ${NumberFormatter.format(it.second, 12)}" }))
        val d1 = partial[2] - partial[1]; val d2 = partial[3] - partial[2]
        val scale = max(1.0, abs(s))
        // geometric checkpoints: the tail of a convergent series shrinks by a constant ratio q < 1
        val q = if (d1 != 0.0) d2 / d1 else 0.0
        val converges = lastTerm < 1e-5 * scale && (abs(d2) < 1e-12 * scale || (q > -0.95 && q < 0.5 && abs(d2) < 1e-2 * scale))
        if (!converges) {
            steps.add(Step(StepKind.LIMIT_DNE))
            return SeriesResult(null, s, Exactness.APPROXIMATE, steps, converges = false)
        }
        // Aitken Δ² extrapolation on geometric checkpoints (exact for tails ~ c·N^-p)
        val value = if (abs(d2) < 1e-15 * scale || abs(1 - q) < 1e-12) partial[3] else partial[3] + d2 * q / (1 - q)
        steps.add(Step(StepKind.NOTE_APPROXIMATE))
        return SeriesResult(null, value, Exactness.APPROXIMATE, steps, converges = true)
    }
}
