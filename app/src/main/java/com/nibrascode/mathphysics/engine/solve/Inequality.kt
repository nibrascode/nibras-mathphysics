package com.nibrascode.mathphysics.engine.solve

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.symbolic.Polynomials
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import kotlin.math.abs
import kotlin.math.max

data class Bound(val value: Double, val text: String, val closed: Boolean)
data class Interval(val lo: Bound?, val hi: Bound?) {
    fun format(): String {
        val l = lo?.let { (if (it.closed) "[" else "(") + it.text } ?: "(−∞"
        val h = hi?.let { it.text + (if (it.closed) "]" else ")") } ?: "∞)"
        if (lo != null && hi != null && lo.value == hi.value) return "{${lo.text}}"
        return "$l, $h"
    }
}

data class InequalityResult(val variable: String, val intervals: List<Interval>, val steps: List<Step>, val exactness: Exactness, val searchRange: Pair<Double, Double>?) {
    fun format(): String = if (intervals.isEmpty()) "∅" else intervals.joinToString(" ∪ ") { it.format() }
}

/**
 * Solves single-variable inequalities f(x) ⋚ g(x) via the sign-chart method: find zeros and points
 * where the expression is undefined, then test the sign on every interval between them.
 */
object InequalitySolver {

    fun solveText(text: String, angle: AngleMode = AngleMode.RAD): InequalityResult {
        val p = Parser.parse(text)
        val rel = p.relation ?: throw MathException(ErrorCode.NOT_AN_EQUATION)
        if (rel == Relation.EQ) throw MathException(ErrorCode.NOT_AN_EQUATION)
        val vars = p.lhs.variables() + p.rhs!!.variables()
        val x = EquationSolver.chooseVariable(vars)
        if (vars.size > 1) throw MathException(ErrorCode.TOO_MANY_VARIABLES)
        return solve(p.lhs, rel, p.rhs, x, angle)
    }

    fun solve(lhs: Expr, rel: Relation, rhs: Expr, x: String, angle: AngleMode): InequalityResult = Simplifier.withAngle(angle) {
        val steps = ArrayList<Step>()
        steps.add(Step(StepKind.GIVEN, Printer.pretty(lhs) + " ${rel.symbol} " + Printer.pretty(rhs)))
        val f = Simplifier.simplify(lhs - rhs)
        steps.add(Step(StepKind.MOVE_ALL_TO_ONE_SIDE, Printer.pretty(f) + " ${rel.symbol} 0"))
        val ctx = { v: Double -> EvalContext(angle, mapOf(x to v), strict = false) }
        val fv = { v: Double -> Evaluator.eval(f, ctx(v)) }

        // critical points: exact when f is a rational function with rational coefficients
        val critical = ArrayList<Pair<Double, String>>()
        var exactness = Exactness.EXACT
        var range: Pair<Double, Double>? = null
        val (n, d) = Polynomials.together(f, x)
        val np = Polynomials.rationalPoly(Simplifier.expand(n), x)
        val dp = Polynomials.rationalPoly(Simplifier.expand(d), x)
        if (np != null && dp != null) {
            for (poly in listOf(np, dp)) if (poly.degree >= 1) {
                val r = EquationSolver.solve(poly.toExpr(x), Expr.ZERO, x)
                r.solutions.filter { it.isReal }.forEach { s ->
                    critical.add(s.value.re to (s.exact?.let { Printer.pretty(it) } ?: NumberFormatter.format(s.value.re)))
                    if (s.exactness == Exactness.APPROXIMATE) exactness = Exactness.APPROXIMATE
                }
            }
        } else {
            exactness = Exactness.APPROXIMATE
            val from = -1e4; val to = 1e4
            range = from to to
            val scan = RootFinding.scan(fv, from, to)
            scan.roots.forEach { critical.add(it to NumberFormatter.format(it)) }
            scan.poles.forEach { critical.add(it to NumberFormatter.format(it)) }
            // domain boundaries: transitions between defined and undefined values
            val xs = RootFinding.samplePoints(from, to, 3000)
            for (i in 0 until xs.size - 1) {
                val a = fv(xs[i]).isFinite(); val b = fv(xs[i + 1]).isFinite()
                if (a != b) {
                    var lo = xs[i]; var hi = xs[i + 1]
                    repeat(80) { val m = (lo + hi) / 2; if (fv(m).isFinite() == a) lo = m else hi = m }
                    val edge = if (a) lo else hi
                    critical.add(snap(edge) to NumberFormatter.format(snap(edge)))
                }
            }
        }
        val pts = critical.sortedBy { it.first }.fold(ArrayList<Pair<Double, String>>()) { acc, pnt ->
            if (acc.none { abs(it.first - pnt.first) < 1e-9 * max(1.0, abs(pnt.first)) }) acc.add(pnt); acc
        }
        steps.add(Step(StepKind.CRITICAL_POINTS, pts.joinToString("; ") { "$x = ${it.second}" }.ifEmpty { "—" }))

        fun holds(v: Double): Boolean {
            val y = fv(v)
            if (!y.isFinite()) return false
            val eps = 1e-12 * max(1.0, abs(y))
            return when (rel) {
                Relation.LT -> y < -eps * 0; Relation.LE -> y <= eps; Relation.GT -> y > 0
                Relation.GE -> y >= -eps; Relation.NE -> abs(y) > eps; Relation.EQ -> abs(y) <= eps
            }
        }
        fun holdsAt(v: Double): Boolean {
            val y = fv(v)
            if (!y.isFinite()) return false
            val tol = 1e-9 * max(1.0, abs(v))
            return when (rel) { Relation.LE, Relation.GE -> abs(y) <= tol || holds(v); Relation.NE -> abs(y) > tol; else -> holds(v) && abs(y) > tol }
        }

        // sample each open interval
        val testPoints = ArrayList<Double>()
        val signRows = ArrayList<String>()
        val intervals = ArrayList<Interval>()
        val bounds = listOf<Pair<Double, String>?>(null) + pts + listOf(null)
        for (i in 0 until bounds.size - 1) {
            val a = bounds[i]; val b = bounds[i + 1]
            val t = when {
                a == null && b == null -> 0.0
                a == null -> b!!.first - max(1.0, abs(b.first))
                b == null -> a.first + max(1.0, abs(a.first))
                else -> (a.first + b.first) / 2
            }
            testPoints.add(t)
            val ok = holds(t)
            signRows.add("${a?.second ?: "−∞"} … ${b?.second ?: "∞"}: $x = ${NumberFormatter.format(t, 6)} → ${if (ok) "✓" else "✗"}")
            if (ok) {
                val lo = a?.let { Bound(it.first, it.second, holdsAt(it.first)) }
                val hi = b?.let { Bound(it.first, it.second, holdsAt(it.first)) }
                // merge with previous interval when the shared endpoint is included
                val prev = intervals.lastOrNull()
                if (prev != null && prev.hi != null && lo != null && prev.hi.value == lo.value && lo.closed) intervals[intervals.size - 1] = Interval(prev.lo, hi)
                else intervals.add(Interval(lo, hi))
            }
        }
        // isolated points that satisfy non-strict relations (e.g. x² ≤ 0)
        for ((v, text) in pts) {
            if (holdsAt(v) && intervals.none { inside(it, v) }) intervals.add(Interval(Bound(v, text, true), Bound(v, text, true)))
        }
        intervals.sortBy { it.lo?.value ?: Double.NEGATIVE_INFINITY }
        steps.add(Step(StepKind.SIGN_TABLE, signRows.joinToString("\n")))
        val res = InequalityResult(x, intervals, steps, exactness, range)
        steps.add(Step(StepKind.INTERVAL_SOLUTION, "$x ∈ " + res.format()))
        if (exactness == Exactness.APPROXIMATE) steps.add(Step(StepKind.NOTE_APPROXIMATE))
        res
    }

    private fun inside(iv: Interval, v: Double): Boolean {
        val lo = iv.lo; val hi = iv.hi
        val aboveLo = lo == null || v > lo.value || (v == lo.value && lo.closed)
        val belowHi = hi == null || v < hi.value || (v == hi.value && hi.closed)
        return aboveLo && belowHi
    }

    private fun snap(v: Double): Double { val r = Math.rint(v); return if (abs(v - r) < 1e-9 * max(1.0, abs(v))) r else v }
}
