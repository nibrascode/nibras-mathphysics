package com.nibrascode.mathphysics.engine.calculus

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.core.Expr.*
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ZERO
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ONE
import com.nibrascode.mathphysics.engine.core.Expr.Companion.TWO
import com.nibrascode.mathphysics.engine.core.Expr.Companion.HALF
import com.nibrascode.mathphysics.engine.core.Expr.Companion.MINUS_ONE
import com.nibrascode.mathphysics.engine.core.Expr.Companion.E
import com.nibrascode.mathphysics.engine.symbolic.Derivative
import com.nibrascode.mathphysics.engine.symbolic.Polynomials
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import kotlin.math.*

/** Symbolic antiderivatives for a useful class of integrands; every result is verified by differentiation. */
object SymbolicIntegrator {

    fun antiderivative(f: Expr, x: String, rules: MutableSet<String> = LinkedHashSet()): Expr? {
        val s = Simplifier.simplify(f)
        val F = try { integ(s, x, rules, 0) } catch (_: MathException) { null } ?: run {
            // retry after expansion (products of sums)
            val ex = try { Simplifier.expand(s) } catch (_: MathException) { return null }
            if (ex == s) null else try { integ(ex, x, rules, 0) } catch (_: MathException) { null }
        } ?: return null
        val result = Simplifier.simplify(F)
        return if (verify(result, s, x)) result else null
    }

    /** Checks F' = f numerically at several points. */
    private fun verify(F: Expr, f: Expr, x: String): Boolean {
        val dF = try { Derivative.derive(F, x) } catch (_: MathException) { return false }
        var checked = 0
        for (v in doubleArrayOf(0.37, 0.81, 1.3, 1.9, 2.7, -0.6, -1.4, 3.3)) {
            val a = Evaluator.eval(dF, EvalContext(vars = mapOf(x to v), strict = false))
            val b = Evaluator.eval(f, EvalContext(vars = mapOf(x to v), strict = false))
            if (!a.isFinite() || !b.isFinite()) continue
            checked++
            if (abs(a - b) > 1e-8 * max(1.0, abs(b))) return false
        }
        return checked >= 3
    }

    /** Returns (a, b) when e = a·x + b with a ≠ 0 constant. */
    private fun linear(e: Expr, x: String): Pair<Expr, Expr>? {
        val c = Polynomials.coefficients(e, x, 1) ?: return null
        if (c.size != 2 || c[1] == ZERO) return null
        return c[1] to c[0]
    }

    private fun div(a: Expr, b: Expr) = Prod(listOf(a, Pow(b, MINUS_ONE)))

    private fun integ(f: Expr, x: String, rules: MutableSet<String>, depth: Int): Expr? {
        if (depth > 6) return null
        if (!f.contains(x)) { rules.add("constant"); return Prod(listOf(f, Var(x))) }
        when (f) {
            is Var -> { rules.add("power"); return Prod(listOf(HALF, Pow(f, TWO))) }
            is Sum -> { rules.add("sum"); return Sum(f.terms.map { integ(it, x, rules, depth + 1) ?: return null }) }
            is Prod -> {
                val const = f.factors.filter { !it.contains(x) }
                val dep = f.factors.filter { it.contains(x) }
                if (const.isNotEmpty()) {
                    rules.add("constant_multiple")
                    val inner = if (dep.size == 1) dep[0] else Prod(dep)
                    return Prod(const + (integ(inner, x, rules, depth + 1) ?: return null))
                }
                return byParts(dep, x, rules, depth)
            }
            is Pow -> return power(f, x, rules)
            is Fn -> return function(f, x, rules)
            else -> return null
        }
    }

    private fun power(f: Pow, x: String, rules: MutableSet<String>): Expr? {
        val b = f.base; val n = f.exp
        if (!n.contains(x)) {
            val lin = linear(b, x) ?: return quadraticReciprocal(f, x, rules)
            val (a, _) = lin
            if (n is Num && n.value == Rational.MINUS_ONE) { rules.add("log"); return div(Fn("ln", listOf(Fn("abs", listOf(b)))), a) }
            rules.add("power")
            val n1 = Sum(listOf(n, ONE))
            return div(Pow(b, n1), Prod(listOf(n1, a)))
        }
        if (!b.contains(x)) {
            val (a, _) = linear(n, x) ?: return null
            rules.add("exponential")
            return if (b == E) div(f, a) else div(f, Prod(listOf(a, Fn("ln", listOf(b)))))
        }
        return null
    }

    /** ∫ 1/(x² + c) and ∫ 1/√(c − x²) (c > 0). */
    private fun quadraticReciprocal(f: Pow, x: String, rules: MutableSet<String>): Expr? {
        val c = Polynomials.coefficients(f.base, x, 2) ?: return null
        if (c.size != 3 || c[1] != ZERO) return null
        val a2 = (c[2] as? Num)?.value ?: return null
        val c0 = (c[0] as? Num)?.value ?: return null
        val n = (f.exp as? Num)?.value ?: return null
        if (n == Rational.MINUS_ONE && a2.signum > 0 && c0.signum > 0) {
            // 1/(a x² + c) = (1/√(ac)) atan(x √(a/c))
            rules.add("arctan")
            val k = Simplifier.pow(Num(a2 / c0), HALF)
            return Prod(listOf(Pow(Simplifier.pow(Num(a2 * c0), HALF), MINUS_ONE), Fn("atan", listOf(Prod(listOf(k, Var(x)))))))
        }
        if (n == Rational.of(-1, 2) && a2.signum < 0 && c0.signum > 0) {
            rules.add("arcsin")
            val k = Simplifier.pow(Num(-a2 / c0), HALF)
            return Prod(listOf(Pow(Simplifier.pow(Num(-a2), HALF), MINUS_ONE), Fn("asin", listOf(Prod(listOf(k, Var(x)))))))
        }
        return null
    }

    private fun function(f: Fn, x: String, rules: MutableSet<String>): Expr? {
        if (f.args.size != 1) return null
        val u = f.args[0]
        val (a, _) = linear(u, x) ?: return null
        rules.add(f.name)
        val g: Expr = when (f.name) {
            "sin" -> -Fn("cos", listOf(u))
            "cos" -> Fn("sin", listOf(u))
            "tan" -> -Fn("ln", listOf(Fn("abs", listOf(Fn("cos", listOf(u))))))
            "cot" -> Fn("ln", listOf(Fn("abs", listOf(Fn("sin", listOf(u))))))
            "sinh" -> Fn("cosh", listOf(u))
            "cosh" -> Fn("sinh", listOf(u))
            "tanh" -> Fn("ln", listOf(Fn("cosh", listOf(u))))
            "exp" -> Pow(E, u)
            "ln" -> Sum(listOf(Prod(listOf(u, Fn("ln", listOf(u)))), -u))
            "log10" -> div(Sum(listOf(Prod(listOf(u, Fn("ln", listOf(u)))), -u)), Fn("ln", listOf(Expr.num(10))))
            "atan" -> Sum(listOf(Prod(listOf(u, Fn("atan", listOf(u)))), Prod(listOf(Expr.num(-1), HALF, Fn("ln", listOf(Sum(listOf(ONE, Pow(u, TWO)))))))))
            "asin" -> Sum(listOf(Prod(listOf(u, Fn("asin", listOf(u)))), Pow(Sum(listOf(ONE, -Pow(u, TWO))), HALF)))
            "abs" -> Prod(listOf(HALF, u, Fn("abs", listOf(u))))
            else -> return null
        }
        return div(g, a)
    }

    /**
     * Integration by parts for P(x)·g(x) where P is a polynomial and g ∈ {e^(ax+b), sin, cos}
     * (tabular method), and x^n·ln(x).
     */
    private fun byParts(factors: List<Expr>, x: String, rules: MutableSet<String>, depth: Int): Expr? {
        if (factors.size != 2) return null
        for ((pIdx, gIdx) in listOf(0 to 1, 1 to 0)) {
            val p = factors[pIdx]; val g = factors[gIdx]
            val coeffs = Polynomials.coefficients(p, x, 12) ?: continue
            if (coeffs.size < 2) continue
            val isLog = g is Fn && g.name == "ln"
            if (isLog) {
                // ∫ P ln(u): u = ln, dv = P
                rules.add("by_parts")
                val v = integ(p, x, rules, depth + 1) ?: return null
                val du = Derivative.derive(g, x)
                val rest = integ(Simplifier.expand(Prod(listOf(v, du))), x, rules, depth + 1) ?: return null
                return Sum(listOf(Prod(listOf(v, g)), -rest))
            }
            val ok = (g is Pow && g.base == E && linear(g.exp, x) != null) || (g is Fn && (g.name == "sin" || g.name == "cos" || g.name == "sinh" || g.name == "cosh") && linear(g.args[0], x) != null)
            if (!ok) continue
            rules.add("by_parts")
            val terms = ArrayList<Expr>()
            var deriv: Expr = p
            var anti: Expr = g
            var sign = 1
            for (k in 0..coeffs.size) {
                anti = integ(anti, x, rules, depth + 1)?.let { Simplifier.simplify(it) } ?: return null
                terms.add(Prod(listOf(Expr.num(sign.toLong()), deriv, anti)))
                deriv = Derivative.derive(deriv, x)
                if (deriv == ZERO) break
                sign = -sign
            }
            return Sum(terms)
        }
        return null
    }
}

data class NumericIntegral(val value: Double, val errorEstimate: Double, val converged: Boolean)

/** Adaptive Gauss–Kronrod (7/15) quadrature with infinite-interval transformations. */
object NumericIntegrator {
    private val XGK = doubleArrayOf(0.991455371120812639206854697526329, 0.949107912342758524526189684047851, 0.864864423359769072789712788640926,
        0.741531185599394439863864773280788, 0.586087235467691130294144845693013, 0.405845151377397166906606412076961,
        0.207784955007898467600689403773245, 0.0)
    private val WGK = doubleArrayOf(0.022935322010529224963732008058970, 0.063092092629978553290700663189204, 0.104790010322250183839876322541518,
        0.140653259715525918745189590510238, 0.169004726639267902826583426598550, 0.190350578064785409913256402421014,
        0.204432940075298892414161999234649, 0.209482141084727828012999174891714)
    private val WG = doubleArrayOf(0.129484966168869693270611432679082, 0.279705391489276667901467771423780,
        0.381830050505118944950369775488975, 0.417959183673469387755102040816327)

    private fun gk(f: (Double) -> Double, a: Double, b: Double): Pair<Double, Double> {
        val c = (a + b) / 2; val h = (b - a) / 2
        val fc = f(c)
        var resK = fc * WGK[7]; var resG = fc * WG[3]
        for (j in 0 until 7) {
            val dx = h * XGK[j]
            val f1 = f(c - dx); val f2 = f(c + dx)
            resK += WGK[j] * (f1 + f2)
            if (j % 2 == 1) resG += WG[j / 2] * (f1 + f2)
        }
        return resK * h to abs((resK - resG) * h)
    }

    fun integrate(f: (Double) -> Double, a: Double, b: Double, tol: Double = 1e-11): NumericIntegral {
        if (a == b) return NumericIntegral(0.0, 0.0, true)
        if (a > b) { val r = integrate(f, b, a, tol); return r.copy(value = -r.value) }
        if (a.isInfinite() || b.isInfinite()) {
            // x = t / (1 − t²), t ∈ (−1, 1)
            val g: (Double) -> Double = { t -> val d = 1 - t * t; val xv = t / d; f(xv) * (1 + t * t) / (d * d) }
            val ta = if (a.isInfinite()) -1.0 else tOf(a); val tb = if (b.isInfinite()) 1.0 else tOf(b)
            return adaptive(g, ta, tb, tol)
        }
        return adaptive(f, a, b, tol)
    }

    private fun tOf(x: Double): Double = if (x == 0.0) 0.0 else (-1 + sqrt(1 + 4 * x * x)) / (2 * x)

    private fun adaptive(f: (Double) -> Double, a: Double, b: Double, tol: Double): NumericIntegral {
        data class Seg(val a: Double, val b: Double, val v: Double, val e: Double)
        val segs = java.util.PriorityQueue<Seg>(compareByDescending { it.e })
        val (v0, e0) = gk(f, a, b)
        segs.add(Seg(a, b, v0, e0))
        var total = v0; var err = e0
        var iter = 0
        while (err > max(tol, tol * abs(total)) && iter < 2000) {
            val s = segs.poll() ?: break
            val m = (s.a + s.b) / 2
            if (m == s.a || m == s.b) { segs.add(s); break }
            val (v1, e1) = gk(f, s.a, m); val (v2, e2) = gk(f, m, s.b)
            total += v1 + v2 - s.v; err += e1 + e2 - s.e
            segs.add(Seg(s.a, m, v1, e1)); segs.add(Seg(m, s.b, v2, e2))
            iter++
        }
        val finite = total.isFinite()
        return NumericIntegral(total, err, finite && err <= max(1e-6, 1e-6 * abs(total)))
    }

    fun trapezoid(f: (Double) -> Double, a: Double, b: Double, n: Int): Double {
        val h = (b - a) / n
        var s = (f(a) + f(b)) / 2
        for (i in 1 until n) s += f(a + i * h)
        return s * h
    }

    fun simpson(f: (Double) -> Double, a: Double, b: Double, n0: Int): Double {
        val n = if (n0 % 2 == 0) n0 else n0 + 1
        val h = (b - a) / n
        var s = f(a) + f(b)
        for (i in 1 until n) s += f(a + i * h) * if (i % 2 == 1) 4 else 2
        return s * h / 3
    }
}

data class IntegralResult(
    val antiderivative: Expr?,
    val exactValue: Expr?,
    val value: Double?,
    val errorEstimate: Double?,
    val exactness: Exactness,
    val steps: List<Step>,
    val divergent: Boolean = false
)

object Integrals {
    fun indefinite(f: Expr, x: String): IntegralResult {
        val rules = LinkedHashSet<String>()
        val F = SymbolicIntegrator.antiderivative(f, x, rules) ?: throw MathException(ErrorCode.UNSUPPORTED, "antiderivative")
        val steps = ArrayList<Step>()
        steps.add(Step(StepKind.GIVEN, "∫ ${Printer.pretty(f)} d$x"))
        rules.forEach { steps.add(Step(StepKind.INTEGRATE_RULE, "", listOf(it))) }
        steps.add(Step(StepKind.ANTIDERIVATIVE, "${Printer.pretty(F)} + C"))
        return IntegralResult(F, null, null, null, Exactness.EXACT, steps)
    }

    fun definite(f: Expr, x: String, a: Expr, b: Expr, angle: AngleMode = AngleMode.RAD): IntegralResult {
        val steps = ArrayList<Step>()
        steps.add(Step(StepKind.GIVEN, "∫[${Printer.pretty(a)}, ${Printer.pretty(b)}] ${Printer.pretty(f)} d$x"))
        val av = Evaluator.eval(a); val bv = Evaluator.eval(b)
        val g = Compiler.compile(Simplifier.simplify(f), listOf(x), angle)
        val arr = DoubleArray(1)
        val fn: (Double) -> Double = { v -> arr[0] = v; g(arr) }
        val num = NumericIntegrator.integrate(fn, av, bv)
        val rules = LinkedHashSet<String>()
        val F = if (angle == AngleMode.RAD && av.isFinite() && bv.isFinite()) SymbolicIntegrator.antiderivative(f, x, rules) else null
        if (F != null) {
            rules.forEach { steps.add(Step(StepKind.INTEGRATE_RULE, "", listOf(it))) }
            steps.add(Step(StepKind.ANTIDERIVATIVE, "F($x) = ${Printer.pretty(F)}"))
            val exact = try {
                Simplifier.simplify(F.substitute(mapOf(x to b)) - F.substitute(mapOf(x to a)))
            } catch (_: MathException) { null }
            val ev = exact?.let { try { Evaluator.eval(it) } catch (_: MathException) { null } }
            // the fundamental theorem only applies when f is continuous on [a, b]: cross-check numerically
            if (exact != null && ev != null && num.converged && abs(ev - num.value) <= 1e-7 * max(1.0, abs(ev))) {
                steps.add(Step(StepKind.EVALUATE_BOUNDS, "F(${Printer.pretty(b)}) − F(${Printer.pretty(a)}) = ${Printer.pretty(exact)}"))
                steps.add(Step(StepKind.RESULT, "${Printer.pretty(exact)} ≈ ${NumberFormatter.format(ev)}"))
                return IntegralResult(F, exact, ev, 0.0, Exactness.EXACT, steps)
            }
        }
        steps.add(Step(StepKind.NUMERIC_INTEGRATION, "", listOf(NumberFormatter.format(num.errorEstimate, 3))))
        if (!num.converged) {
            steps.add(Step(StepKind.LIMIT_DNE))
            return IntegralResult(null, null, if (num.value.isFinite()) num.value else null, num.errorEstimate, Exactness.APPROXIMATE, steps, divergent = true)
        }
        steps.add(Step(StepKind.RESULT, "≈ ${NumberFormatter.format(num.value)}"))
        steps.add(Step(StepKind.NOTE_APPROXIMATE))
        return IntegralResult(null, null, num.value, num.errorEstimate, Exactness.APPROXIMATE, steps)
    }
}
