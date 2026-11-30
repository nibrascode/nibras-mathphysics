package com.nibrascode.mathphysics.engine.calculus

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.core.Expr.*
import com.nibrascode.mathphysics.engine.symbolic.Derivative
import com.nibrascode.mathphysics.engine.symbolic.Polynomials
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import kotlin.math.abs
import kotlin.math.max

enum class LimitSide { BOTH, LEFT, RIGHT }

data class LimitResult(
    /** Finite value, ±∞, or null when the limit does not exist. */
    val value: Double?,
    val exact: Expr?,
    val exactness: Exactness,
    val steps: List<Step>,
    val left: Double? = null,
    val right: Double? = null
)

object Limits {

    fun limit(f0: Expr, x: String, at: Expr, side: LimitSide = LimitSide.BOTH): LimitResult {
        val f = Simplifier.simplify(f0)
        val steps = ArrayList<Step>()
        val atInf = at is Const && at.name == "inf" || (at is Prod && at.factors.any { it is Const && it.name == "inf" })
        val a = Evaluator.eval(at)
        steps.add(Step(StepKind.GIVEN, "lim ${x}→${Printer.pretty(at)}${when (side) { LimitSide.LEFT -> "⁻"; LimitSide.RIGHT -> "⁺"; else -> "" }} ${Printer.pretty(f)}"))

        if (!atInf) {
            // 1) direct substitution when f is defined and continuous around a
            direct(f, x, at)?.let { v ->
                val left = numericSide(f, x, a, -1); val right = numericSide(f, x, a, 1)
                if (left != null && right != null && close(left, v) && close(right, v)) {
                    val ex = Simplifier.simplify(f.substitute(mapOf(x to at)))
                    steps.add(Step(StepKind.DIRECT_SUBSTITUTION, "${Printer.pretty(ex)}"))
                    return result(v, ex.takeIf { isExactExpr(it) }, steps)
                }
            }
            // 2) L'Hôpital for 0/0 and ∞/∞ forms of quotients
            lhopital(f, x, at, a, steps)?.let { return it }
        }
        // 3) numerical estimate
        return numeric(f, x, a, side, steps)
    }

    private fun isExactExpr(e: Expr): Boolean = e !is Real && when (e) {
        is Sum -> e.terms.all(::isExactExpr); is Prod -> e.factors.all(::isExactExpr)
        is Pow -> isExactExpr(e.base) && isExactExpr(e.exp); is Fn -> e.args.all(::isExactExpr)
        else -> true
    }

    private fun result(v: Double, exact: Expr?, steps: MutableList<Step>): LimitResult {
        steps.add(Step(StepKind.RESULT, (exact?.let { Printer.pretty(it) + " ≈ " } ?: "") + NumberFormatter.format(v)))
        return LimitResult(v, exact, if (exact != null) Exactness.EXACT else Exactness.APPROXIMATE, steps)
    }

    private fun close(a: Double, b: Double) = if (a.isInfinite() || b.isInfinite()) a == b else abs(a - b) <= 1e-6 * max(1.0, abs(b))

    private fun direct(f: Expr, x: String, at: Expr): Double? = try {
        val v = Evaluator.eval(f, EvalContext(vars = mapOf(x to Evaluator.eval(at))))
        if (v.isFinite()) v else null
    } catch (_: MathException) { null }

    private fun valueAt(f: Expr, x: String, v: Double): Double = Evaluator.eval(f, EvalContext(vars = mapOf(x to v), strict = false))

    /** Richardson-style estimate approaching a from one side. */
    private fun numericSide(f: Expr, x: String, a: Double, dir: Int): Double? {
        val hs = (3..9).map { Math.pow(10.0, -it.toDouble()) * max(1.0, abs(a)) }
        val vals = hs.map { valueAt(f, x, a + dir * it) }
        if (vals.any { !it.isFinite() }) {
            val big = vals.takeLast(3)
            if (big.all { it.isInfinite() || abs(it) > 1e12 } && big.all { it > 0 }) return Double.POSITIVE_INFINITY
            if (big.all { it.isInfinite() || abs(it) > 1e12 } && big.all { it < 0 }) return Double.NEGATIVE_INFINITY
            return null
        }
        val last = vals.takeLast(4)
        // divergence: magnitudes growing roughly tenfold
        if (abs(last.last()) > 1e8 && abs(last.last()) > 5 * abs(last[last.size - 2])) return if (last.last() > 0) Double.POSITIVE_INFINITY else Double.NEGATIVE_INFINITY
        // convergence: consecutive values agree
        val spread = last.zipWithNext { p, q -> abs(p - q) }
        return if (spread.last() <= 1e-6 * max(1.0, abs(last.last()))) snap(vals[4]) else null
    }

    private fun snap(v: Double): Double {
        val r = Math.rint(v)
        if (abs(v - r) < 1e-7 * max(1.0, abs(v))) return r
        Rational.approximate(v, 1000, 1e-9)?.let { return it.toDouble() }
        return v
    }

    private fun lhopital(f: Expr, x: String, at: Expr, a: Double, steps: MutableList<Step>): LimitResult? {
        var (n, d) = Polynomials.together(f, x)
        n = Simplifier.simplify(n); d = Simplifier.simplify(d)
        if (d == Expr.ONE) return null
        repeat(5) {
            val nv = direct(n, x, at); val dv = direct(d, x, at)
            val zeroZero = nv != null && dv != null && abs(nv) < 1e-12 && abs(dv) < 1e-12
            if (!zeroZero) {
                if (nv != null && dv != null && abs(dv) > 1e-12) {
                    val ex = Simplifier.simplify(Prod(listOf(n, Pow(d, Expr.MINUS_ONE))).substitute(mapOf(x to at)))
                    val v = nv / dv
                    steps.add(Step(StepKind.DIRECT_SUBSTITUTION, Printer.pretty(ex)))
                    return result(v, ex.takeIf { isExactExpr(it) }, steps)
                }
                return null
            }
            n = Derivative.derive(n, x); d = Derivative.derive(d, x)
            steps.add(Step(StepKind.LHOPITAL, "(${Printer.pretty(n)}) / (${Printer.pretty(d)})"))
        }
        return null
    }

    private fun numeric(f: Expr, x: String, a: Double, side: LimitSide, steps: MutableList<Step>): LimitResult {
        if (a.isInfinite()) {
            val xs = (2..8).map { if (a > 0) Math.pow(10.0, it.toDouble()) else -Math.pow(10.0, it.toDouble()) }
            val vals = xs.map { valueAt(f, x, it) }
            steps.add(Step(StepKind.LIMIT_NUMERIC, xs.zip(vals).takeLast(4).joinToString("\n") { "$x = ${NumberFormatter.format(it.first, 3)} → ${NumberFormatter.format(it.second, 10)}" }))
            val last = vals.takeLast(3)
            if (last.all { it.isFinite() } && abs(last[2] - last[1]) <= 1e-6 * max(1.0, abs(last[2]))) {
                val v = snap(last[2]); steps.add(Step(StepKind.RESULT, "≈ ${NumberFormatter.format(v)}"))
                steps.add(Step(StepKind.NOTE_APPROXIMATE))
                return LimitResult(v, null, Exactness.APPROXIMATE, steps)
            }
            if (last.all { it > 1e6 || it == Double.POSITIVE_INFINITY } && last[2] > last[1]) return inf(1, steps)
            if (last.all { it < -1e6 || it == Double.NEGATIVE_INFINITY } && last[2] < last[1]) return inf(-1, steps)
            steps.add(Step(StepKind.LIMIT_DNE)); return LimitResult(null, null, Exactness.APPROXIMATE, steps)
        }
        val left = if (side != LimitSide.RIGHT) numericSide(f, x, a, -1) else null
        val right = if (side != LimitSide.LEFT) numericSide(f, x, a, 1) else null
        steps.add(Step(StepKind.ONE_SIDED, "", listOf(left?.let { NumberFormatter.format(it) } ?: "—", right?.let { NumberFormatter.format(it) } ?: "—")))
        val v: Double? = when (side) {
            LimitSide.LEFT -> left
            LimitSide.RIGHT -> right
            LimitSide.BOTH -> if (left != null && right != null && (left == right || close(left, right))) right else null
        }
        if (v == null) { steps.add(Step(StepKind.LIMIT_DNE)); return LimitResult(null, null, Exactness.APPROXIMATE, steps, left, right) }
        steps.add(Step(StepKind.RESULT, NumberFormatter.format(v)))
        steps.add(Step(StepKind.NOTE_APPROXIMATE))
        return LimitResult(v, null, Exactness.APPROXIMATE, steps, left, right)
    }

    private fun inf(sign: Int, steps: MutableList<Step>): LimitResult {
        steps.add(Step(StepKind.RESULT, if (sign > 0) "∞" else "−∞"))
        return LimitResult(if (sign > 0) Double.POSITIVE_INFINITY else Double.NEGATIVE_INFINITY, null, Exactness.APPROXIMATE, steps)
    }
}
