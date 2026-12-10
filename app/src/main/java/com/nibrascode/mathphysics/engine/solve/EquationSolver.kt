package com.nibrascode.mathphysics.engine.solve

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.core.Expr.*
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ZERO
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ONE
import com.nibrascode.mathphysics.engine.core.Expr.Companion.TWO
import com.nibrascode.mathphysics.engine.core.Expr.Companion.HALF
import com.nibrascode.mathphysics.engine.core.Expr.Companion.MINUS_ONE
import com.nibrascode.mathphysics.engine.symbolic.Polynomials
import com.nibrascode.mathphysics.engine.symbolic.RPoly
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import kotlin.math.abs
import kotlin.math.max

data class Solution(
    /** Numerical value (NaN when the solution is symbolic in other variables). */
    val value: Complex,
    val exact: Expr?,
    val exactness: Exactness,
    val multiplicity: Int = 1,
    val periodic: Boolean = false
) {
    val isReal get() = value.im == 0.0
}

data class Rejected(val text: String, val reason: StepKind)

enum class SolveKind { SOLUTIONS, IDENTITY, NO_SOLUTION, NO_REAL_SOLUTION }

data class SolveResult(
    val variable: String,
    val kind: SolveKind,
    val solutions: List<Solution>,
    val rejected: List<Rejected>,
    val steps: List<Step>,
    /** Set when solutions come from a numerical search limited to this range. */
    val searchRange: Pair<Double, Double>? = null
)

object EquationSolver {

    data class Options(
        val angle: AngleMode = AngleMode.RAD,
        val searchFrom: Double? = null,
        val searchTo: Double? = null,
        val knownVariables: Set<String> = emptySet()
    )

    fun solveText(text: String, variable: String? = null, opts: Options = Options()): SolveResult {
        val parsed = Parser.parse(text, ParseOptions(knownVariables = opts.knownVariables))
        val lhs: Expr; val rhs: Expr
        if (parsed.relation == null) { lhs = parsed.lhs; rhs = ZERO }
        else if (parsed.relation != Relation.EQ) throw MathException(ErrorCode.NOT_AN_EQUATION)
        else { lhs = parsed.lhs; rhs = parsed.rhs!! }
        val vars = lhs.variables() + rhs.variables()
        val x = variable ?: chooseVariable(vars)
        return solve(lhs, rhs, x, opts)
    }

    fun chooseVariable(vars: Set<String>): String = when {
        vars.isEmpty() -> throw MathException(ErrorCode.NO_SOLUTION, "no variable")
        "x" in vars -> "x"
        vars.size == 1 -> vars.first()
        else -> throw MathException(ErrorCode.TOO_MANY_VARIABLES, vars.joinToString(","))
    }

    fun solve(lhs: Expr, rhs: Expr, x: String, opts: Options = Options()): SolveResult =
        Simplifier.withAngle(opts.angle) { solveImpl(lhs, rhs, x, opts) }

    private fun p(e: Expr) = Printer.pretty(e)

    private fun solveImpl(lhs: Expr, rhs: Expr, x: String, opts: Options): SolveResult {
        val steps = ArrayList<Step>()
        steps.add(Step(StepKind.GIVEN, p(lhs) + " = " + p(rhs)))
        val f = Simplifier.simplify(lhs - rhs)
        steps.add(Step(StepKind.MOVE_ALL_TO_ONE_SIDE, p(f) + " = 0"))
        val params = f.variables() - x
        if (f.contains(x) && Simplifier.isZero(f)) {
            steps.add(Step(StepKind.IDENTITY))
            return SolveResult(x, SolveKind.IDENTITY, emptyList(), emptyList(), steps)
        }
        if (!f.contains(x)) {
            return if (Simplifier.isZero(f)) {
                steps.add(Step(StepKind.IDENTITY))
                SolveResult(x, SolveKind.IDENTITY, emptyList(), emptyList(), steps)
            } else {
                steps.add(Step(StepKind.CONTRADICTION, p(f) + " ≠ 0"))
                SolveResult(x, SolveKind.NO_SOLUTION, emptyList(), emptyList(), steps)
            }
        }

        // 1) rational / polynomial route
        val (numer, denom) = Polynomials.together(f, x)
        val numExp = Simplifier.expand(numer)
        val denExp = Simplifier.expand(denom)
        val coefs = Polynomials.coefficients(numExp, x, 64)
        val denomOk = denExp == ONE || Polynomials.coefficients(denExp, x, 64) != null
        if (coefs != null && denomOk && coefs.size >= 2) {
            if (denExp != ONE) steps.add(Step(StepKind.MULTIPLY_DENOMINATOR, p(numExp) + " = 0", listOf(p(denExp))))
            val allExact = coefs.all { it is Num }
            val allNumeric = coefs.all { it is Num || it is Real }
            if (allExact) return polySolve(RPoly(coefs.map { (it as Num).value }), x, lhs, rhs, denExp, steps, opts)
            if (allNumeric) return numericPolySolve(coefs.map { it.numericValueOrNull()!! }, x, lhs, rhs, denExp, steps, opts)
            if (coefs.size <= 3) symbolicPolySolve(coefs, x, steps, if (params.isEmpty()) Triple(lhs, rhs, opts) else null)?.let { return it }
        }

        // 2) isolation (variable occurs once)
        val iso = Isolator.isolate(lhs, rhs, x, opts.angle)
        if (iso != null) {
            steps.addAll(iso.steps)
            steps.addAll(iso.impossible)
            val sols = ArrayList<Solution>(); val rejected = ArrayList<Rejected>()
            var periodic = false
            for (b in iso.branches) {
                if (b.periodic) periodic = true
                if (params.isNotEmpty()) { sols.add(Solution(Complex(Double.NaN), b.solution, Exactness.EXACT, periodic = b.periodic)); continue }
                val v = try { Evaluator.eval(b.solution, EvalContext(opts.angle)) } catch (e: MathException) { rejected.add(Rejected(p(b.solution), StepKind.REJECT_UNDEFINED)); continue }
                val check = verify(lhs, rhs, x, v, opts.angle)
                if (check != null) { rejected.add(Rejected("$x = ${NumberFormatter.format(v)}", check)); continue }
                val exact = b.solution.takeIf { it !is Real && !containsReal(it) }
                sols.add(Solution(Complex(v), exact, if (exact != null) Exactness.EXACT else Exactness.APPROXIMATE, periodic = b.periodic))
            }
            if (periodic) {
                steps.add(Step(StepKind.PERIODIC_SOLUTIONS, "", listOf(periodText(opts.angle))))
                if (params.isEmpty()) {
                    // list every solution inside one search window as well
                    val turn = opts.angle.fullTurn
                    val (from, to) = (opts.searchFrom ?: -turn) to (opts.searchTo ?: turn)
                    val extra = numericScan(f, x, lhs, rhs, from, to, opts, steps, record = false)
                    for (s in extra) if (sols.none { abs(it.value.re - s.value.re) < 1e-9 * max(1.0, abs(s.value.re)) }) sols.add(s)
                    sols.sortBy { it.value.re }
                    return finish(x, sols, rejected, steps, from to to)
                }
            }
            return finish(x, dedupe(sols), rejected, steps, null)
        }

        if (params.isNotEmpty()) throw MathException(ErrorCode.UNSUPPORTED, "symbolic")

        // 3) numerical search
        val hasTrig = Printer.plain(f).let { s -> listOf("sin", "cos", "tan", "cot", "sec", "csc").any { s.contains(it) } }
        val from = opts.searchFrom ?: if (hasTrig) -2 * opts.angle.fullTurn else -1e4
        val to = opts.searchTo ?: if (hasTrig) 2 * opts.angle.fullTurn else 1e4
        val sols = numericScan(f, x, lhs, rhs, from, to, opts, steps, record = true)
        if (sols.isEmpty() && opts.searchFrom == null && opts.searchTo == null && !hasTrig) {
            // nothing in the default window: look on a logarithmic scale for very large or very small
            // roots (physical magnitudes such as 3·10⁸ m/s or 6·10⁻¹¹)
            val wide = logScan(f, x, lhs, rhs, opts)
            if (wide.isNotEmpty()) { steps.add(Step(StepKind.NUMERIC_REFINE)); return finish(x, wide, emptyList(), steps, null) }
        }
        return finish(x, sols, emptyList(), steps, from to to)
    }

    private fun periodText(angle: AngleMode) = when (angle) {
        AngleMode.RAD -> "2πk"; AngleMode.DEG -> "360°·k"; AngleMode.GRAD -> "400ᵍ·k"
    }

    private fun containsReal(e: Expr): Boolean = when (e) {
        is Real -> true
        is Sum -> e.terms.any(::containsReal)
        is Prod -> e.factors.any(::containsReal)
        is Pow -> containsReal(e.base) || containsReal(e.exp)
        is Fn -> e.args.any(::containsReal)
        else -> false
    }

    private fun dedupe(list: List<Solution>): List<Solution> {
        val out = ArrayList<Solution>()
        for (s in list) {
            if (s.value.re.isNaN()) { if (out.none { it.exact == s.exact }) out.add(s); continue }
            if (out.none { (it.value - s.value).abs <= 1e-10 * max(1.0, s.value.abs) }) out.add(s)
        }
        return out
    }

    private fun finish(x: String, sols: List<Solution>, rejected: List<Rejected>, steps: MutableList<Step>, range: Pair<Double, Double>?): SolveResult {
        val kind = when {
            sols.isEmpty() -> SolveKind.NO_SOLUTION
            sols.none { it.isReal || it.value.re.isNaN() } -> SolveKind.NO_REAL_SOLUTION
            else -> SolveKind.SOLUTIONS
        }
        for (s in sols) {
            val text = if (s.exact != null) "$x = ${p(s.exact)}" + (if (s.value.re.isFinite() && s.exact !is Num) " ≈ ${NumberFormatter.formatComplex(s.value)}" else "")
            else "$x ≈ ${NumberFormatter.formatComplex(s.value)}"
            steps.add(Step(StepKind.RESULT, text))
        }
        if (sols.any { it.exactness == Exactness.APPROXIMATE }) steps.add(Step(StepKind.NOTE_APPROXIMATE))
        return SolveResult(x, kind, sols, rejected, steps, range)
    }

    /** Returns null if x = v satisfies lhs = rhs, else the reason for rejection. */
    fun verify(lhs: Expr, rhs: Expr, x: String, v: Double, angle: AngleMode): StepKind? {
        val ctx = EvalContext(angle, mapOf(x to v))
        val l: Double; val r: Double
        try { l = Evaluator.eval(lhs, ctx); r = Evaluator.eval(rhs, ctx) } catch (e: MathException) {
            return if (e.code == ErrorCode.DIVISION_BY_ZERO) StepKind.REJECT_DENOMINATOR_ZERO else StepKind.REJECT_UNDEFINED
        }
        val scale = max(1.0, max(abs(l), abs(r)))
        return if (abs(l - r) <= 1e-7 * scale) null else StepKind.CHECK_SOLUTION
    }

    // ------------------------------------------------------------------ polynomials

    private fun polySolve(poly: RPoly, x: String, lhs: Expr, rhs: Expr, denom: Expr, steps: MutableList<Step>, opts: Options): SolveResult {
        val sols = ArrayList<Solution>(); val rejected = ArrayList<Rejected>()
        val deg = poly.degree
        if (deg <= 0) {
            return if (poly.isZero) { steps.add(Step(StepKind.IDENTITY)); SolveResult(x, SolveKind.IDENTITY, emptyList(), emptyList(), steps) }
            else { steps.add(Step(StepKind.CONTRADICTION)); SolveResult(x, SolveKind.NO_SOLUTION, emptyList(), emptyList(), steps) }
        }
        steps.add(Step(StepKind.IDENTIFY_POLYNOMIAL, p(poly.toExpr(x)) + " = 0", listOf(deg.toString())))
        val candidates = ArrayList<Solution>()
        when (deg) {
            1 -> {
                val r = -poly[0] / poly[1]
                linearSteps(poly[1], poly[0], x, steps)
                candidates.add(Solution(Complex(r.toDouble()), Num(r), Exactness.EXACT))
            }
            2 -> candidates.addAll(quadratic(poly[2], poly[1], poly[0], x, steps))
            else -> {
                val (rr, rest) = Polynomials.rationalRoots(poly)
                for ((r, m) in rr) {
                    steps.add(Step(StepKind.RATIONAL_ROOT_FOUND, "$x = ${p(Num(r))}", listOf(m.toString())))
                    candidates.add(Solution(Complex(r.toDouble()), Num(r), Exactness.EXACT, m))
                }
                if (rr.isNotEmpty() && rest.degree >= 1) steps.add(Step(StepKind.SYNTHETIC_DIVISION, p(rest.toExpr(x)) + " = 0"))
                when {
                    rest.degree == 1 -> { val r = -rest[0] / rest[1]; candidates.add(Solution(Complex(r.toDouble()), Num(r), Exactness.EXACT)) }
                    rest.degree == 2 -> candidates.addAll(quadratic(rest[2], rest[1], rest[0], x, steps))
                    rest.degree >= 3 -> {
                        steps.add(Step(StepKind.NUMERIC_POLY_ROOTS, p(rest.toExpr(x)) + " = 0", listOf(rest.degree.toString())))
                        val roots = Polynomials.groupRoots(Polynomials.numericRoots(DoubleArray(rest.coef.size) { rest.coef[it].toDouble() }))
                        for ((z, m) in roots) candidates.add(Solution(z, null, Exactness.APPROXIMATE, m))
                    }
                }
            }
        }
        val denPoly = if (denom == ONE) null else Polynomials.coefficients(denom, x)
        for (c in candidates) {
            if (denPoly != null) {
                val dv = Evaluator.evalComplex(Simplifier.simplify(denom), EvalContext(opts.angle), mapOf(x to c.value))
                if (dv.abs < 1e-12) {
                    rejected.add(Rejected("$x = ${c.exact?.let(::p) ?: NumberFormatter.formatComplex(c.value)}", StepKind.REJECT_DENOMINATOR_ZERO))
                    steps.add(Step(StepKind.REJECT_DENOMINATOR_ZERO, "$x = ${c.exact?.let(::p) ?: NumberFormatter.formatComplex(c.value)}"))
                    continue
                }
            }
            if (c.isReal) {
                val why = verify(lhs, rhs, x, c.value.re, opts.angle)
                if (why != null) {
                    rejected.add(Rejected("$x = ${c.exact?.let(::p) ?: NumberFormatter.format(c.value.re)}", why))
                    steps.add(Step(why, "$x = ${c.exact?.let(::p) ?: NumberFormatter.format(c.value.re)}"))
                    continue
                }
            }
            sols.add(c)
        }
        if (sols.any { !it.isReal }) steps.add(Step(StepKind.NOTE_COMPLEX_ROOTS))
        sols.sortWith(compareBy({ if (it.isReal) 0 else 1 }, { it.value.re }, { it.value.im }))
        verifySteps(lhs, rhs, x, sols, opts.angle, steps)
        return finish(x, sols, rejected, steps, null)
    }

    /** a·x + b = 0 explained: move the constant, then divide by the coefficient. */
    private fun linearSteps(a: Rational, b: Rational, x: String, steps: MutableList<Step>) {
        val r = -b / a
        steps.add(Step(StepKind.LINEAR_MOVE_CONSTANT, "${coefX(a, x)} = ${p(Num(-b))}", listOf(p(Num(b)))))
        steps.add(Step(StepKind.LINEAR_DIVIDE, if (a == Rational.ONE) "$x = ${p(Num(r))}" else "$x = ${paren(-b)} / ${paren(a)} = ${p(Num(r))}", listOf(p(Num(a)))))
    }

    private fun coefX(a: Rational, x: String) = when (a) { Rational.ONE -> x; Rational.MINUS_ONE -> "−$x"; else -> "${p(Num(a))}$x" }
    private fun paren(r: Rational) = if (r.signum < 0 || !r.isInteger) "(${p(Num(r))})" else p(Num(r))
    private fun parenE(e: Expr): String { val t = p(e); return if (t.startsWith("-") || t.startsWith("−") || t.contains(' ')) "($t)" else t }
    /** x − r, printed without a double sign. */
    private fun factor(x: String, r: Expr) = p(Simplifier.sum(listOf(Var(x), Simplifier.prod(listOf(MINUS_ONE, r)))))

    private fun quadraticRootSteps(a: Rational, b: Rational, c: Rational, disc: Rational, roots: List<Expr>, x: String, steps: MutableList<Step>) {
        val twoA = Rational.TWO * a
        when {
            disc.isZero -> steps.add(Step(StepKind.QUADRATIC_ROOTS, "$x = −b / (2a) = ${paren(-b)} / ${paren(twoA)} = ${p(roots[0])}"))
            disc.signum > 0 -> steps.add(Step(StepKind.QUADRATIC_ROOTS,
                "${x}₁ = (${p(Num(-b))} − √${paren(disc)}) / ${paren(twoA)} = ${p(roots[0])}\n" +
                "${x}₂ = (${p(Num(-b))} + √${paren(disc)}) / ${paren(twoA)} = ${p(roots[1])}"))
            else -> steps.add(Step(StepKind.QUADRATIC_ROOTS,
                "√D = √${paren(disc)} = i·√${p(Num(disc.abs()))}\n${x}₁ = ${p(roots[0])}\n${x}₂ = ${p(roots[1])}"))
        }
        // Vieta: x₁ + x₂ = −b/a, x₁·x₂ = c/a
        steps.add(Step(StepKind.VIETA_CHECK, "${x}₁ + ${x}₂ = −b/a = ${p(Num(-b / a))}\n${x}₁ · ${x}₂ = c/a = ${p(Num(c / a))}"))
        if (disc.signum >= 0) {
            val lead = when (a) { Rational.ONE -> ""; Rational.MINUS_ONE -> "−"; else -> p(Num(a)) }
            val f1 = factor(x, roots[0])
            val text = if (disc.isZero) "$lead($f1)² = 0" else "$lead($f1)(${factor(x, roots[1])}) = 0"
            steps.add(Step(StepKind.QUADRATIC_FACTORED, text))
        }
    }

    /** Substitutes each real solution back into the original equation and shows both sides. */
    private fun verifySteps(lhs: Expr, rhs: Expr, x: String, sols: List<Solution>, angle: AngleMode, steps: MutableList<Step>) {
        val real = sols.filter { it.isReal && !it.value.re.isNaN() }.take(4)
        if (real.isEmpty()) return
        val lines = real.mapNotNull { s ->
            try {
                val ctx = EvalContext(angle, mapOf(x to s.value.re))
                val l0 = Evaluator.eval(lhs, ctx); val r0 = Evaluator.eval(rhs, ctx)
                val tiny = 1e-9 * max(1.0, max(abs(l0), abs(r0)))
                val l = if (abs(l0) < tiny) 0.0 else l0; val r = if (abs(r0) < tiny) 0.0 else r0
                val v = s.exact?.let(::p) ?: NumberFormatter.format(s.value.re)
                "$x = $v:  ${p(lhs)} = ${NumberFormatter.format(l, 10)},  ${p(rhs)} = ${NumberFormatter.format(r, 10)}  ✓"
            } catch (_: MathException) { null }
        }
        if (lines.isNotEmpty()) steps.add(Step(StepKind.VERIFY_SUBSTITUTE, lines.joinToString("\n")))
    }

    private fun quadratic(a: Rational, b: Rational, c: Rational, x: String, steps: MutableList<Step>): List<Solution> {
        val (disc, roots) = Polynomials.quadraticExact(a, b, c)
        steps.add(Step(StepKind.QUADRATIC_COEFFS, "a = ${p(Num(a))},  b = ${p(Num(b))},  c = ${p(Num(c))}"))
        steps.add(Step(StepKind.QUADRATIC_DISCRIMINANT, "D = b² − 4ac = (${p(Num(b))})² − 4·(${p(Num(a))})·(${p(Num(c))}) = ${p(Num(disc))}"))
        steps.add(Step(when { disc.signum > 0 -> StepKind.DISCRIMINANT_POSITIVE; disc.isZero -> StepKind.DISCRIMINANT_ZERO; else -> StepKind.DISCRIMINANT_NEGATIVE }))
        steps.add(Step(StepKind.QUADRATIC_FORMULA, "$x = (−b ± √D) / (2a)"))
        quadraticRootSteps(a, b, c, disc, roots, x, steps)
        return roots.map { r ->
            val v = Evaluator.evalComplex(r)
            Solution(v, r, Exactness.EXACT, if (disc.isZero) 2 else 1)
        }
    }

    private fun numericPolySolve(coefs: List<Double>, x: String, lhs: Expr, rhs: Expr, denom: Expr, steps: MutableList<Step>, opts: Options): SolveResult {
        val deg = coefs.size - 1
        steps.add(Step(StepKind.NUMERIC_POLY_ROOTS, "", listOf(deg.toString())))
        val roots = Polynomials.groupRoots(Polynomials.numericRoots(coefs.toDoubleArray()))
        val sols = ArrayList<Solution>(); val rejected = ArrayList<Rejected>()
        for ((z, m) in roots) {
            if (z.im == 0.0) {
                val why = verify(lhs, rhs, x, z.re, opts.angle)
                if (why != null) { rejected.add(Rejected("$x ≈ ${NumberFormatter.format(z.re)}", why)); continue }
            } else if (denom != ONE) {
                val dv = Evaluator.evalComplex(denom, EvalContext(opts.angle), mapOf(x to z))
                if (dv.abs < 1e-12) continue
            }
            sols.add(Solution(z, null, Exactness.APPROXIMATE, m))
        }
        if (sols.any { !it.isReal }) steps.add(Step(StepKind.NOTE_COMPLEX_ROOTS))
        return finish(x, sols, rejected, steps, null)
    }

    /**
     * Linear or quadratic with symbolic coefficients (other letters treated as parameters). When the
     * coefficients are numbers that are not rational (π, √2, cos 0.47, …) [numeric] holds the original
     * equation: each root is then evaluated and checked, keeping its exact form.
     */
    private fun symbolicPolySolve(c: List<Expr>, x: String, steps: MutableList<Step>, numeric: Triple<Expr, Expr, Options>? = null): SolveResult? {
        val sols = ArrayList<Solution>()
        if (c.size == 2) {
            val sol = Simplifier.simplify(Prod(listOf(MINUS_ONE, c[0], Pow(c[1], MINUS_ONE))))
            steps.add(Step(StepKind.LINEAR_SOLVE, "$x = −(${p(c[0])})/(${p(c[1])})"))
            sols.add(Solution(Complex(Double.NaN), sol, Exactness.EXACT))
        } else if (c.size == 3) {
            val a = c[2]; val b = c[1]; val cc = c[0]
            val disc = Simplifier.expand(Sum(listOf(Pow(b, TWO), Prod(listOf(Expr.num(-4), a, cc)))))
            steps.add(Step(StepKind.QUADRATIC_DISCRIMINANT, "D = ${p(disc)}"))
            steps.add(Step(StepKind.QUADRATIC_FORMULA, "$x = (−b ± √D) / (2a)"))
            val sq = Pow(disc, HALF)
            for (sign in listOf(MINUS_ONE, ONE)) {
                val sol = Simplifier.simplify(Prod(listOf(Sum(listOf(Prod(listOf(MINUS_ONE, b)), Prod(listOf(sign, sq)))), Pow(Prod(listOf(TWO, a)), MINUS_ONE))))
                sols.add(Solution(Complex(Double.NaN), sol, Exactness.EXACT))
            }
        } else return null
        if (numeric != null) {
            val (lhs, rhs, opts) = numeric
            val out = ArrayList<Solution>(); val rejected = ArrayList<Rejected>()
            for (sol in sols) {
                val e = sol.exact!!
                val z = try { Evaluator.evalComplex(e, EvalContext(opts.angle)) } catch (_: MathException) { rejected.add(Rejected(p(e), StepKind.REJECT_UNDEFINED)); continue }
                if (!z.re.isFinite() || !z.im.isFinite()) { rejected.add(Rejected(p(e), StepKind.REJECT_UNDEFINED)); continue }
                val real = abs(z.im) <= 1e-12 * max(1.0, abs(z.re))
                if (real) {
                    val why = verify(lhs, rhs, x, z.re, opts.angle)
                    if (why != null) { rejected.add(Rejected("$x ≈ ${NumberFormatter.format(z.re)}", why)); continue }
                }
                val exact = e.takeIf { !containsReal(it) }
                out.add(Solution(if (real) Complex(z.re) else z, exact, if (exact != null) Exactness.EXACT else Exactness.APPROXIMATE))
            }
            if (out.any { !it.isReal }) steps.add(Step(StepKind.NOTE_COMPLEX_ROOTS))
            return finish(x, dedupe(out), rejected, steps, null)
        }
        for (s in sols) steps.add(Step(StepKind.RESULT, "$x = ${p(s.exact!!)}"))
        return SolveResult(x, SolveKind.SOLUTIONS, dedupe(sols), emptyList(), steps)
    }

    // ------------------------------------------------------------------ numeric

    private fun numericScan(f: Expr, x: String, lhs: Expr, rhs: Expr, from: Double, to: Double, opts: Options, steps: MutableList<Step>, record: Boolean): List<Solution> {
        val g = Compiler.compile(Simplifier.simplify(f), listOf(x), opts.angle)
        val arr = DoubleArray(1)
        val fn: (Double) -> Double = { v -> arr[0] = v; g(arr) }
        if (record) steps.add(Step(StepKind.NUMERIC_SCAN, "", listOf(NumberFormatter.format(from), NumberFormatter.format(to))))
        val res = RootFinding.scan(fn, from, to)
        val sols = ArrayList<Solution>()
        for (r in res.roots) {
            val clean = snap(r)
            if (verify(lhs, rhs, x, clean, opts.angle) != null) continue
            sols.add(Solution(Complex(clean), null, Exactness.APPROXIMATE))
        }
        if (record && res.poles.isNotEmpty()) steps.add(Step(StepKind.REJECT_UNDEFINED, res.poles.joinToString("; ") { "$x ≈ ${NumberFormatter.format(it, 8)}" }))
        if (record) steps.add(Step(StepKind.SEARCH_RANGE, "", listOf(NumberFormatter.format(from), NumberFormatter.format(to))))
        return sols
    }

    /** Roots of magnitude 10⁻³⁰…10³⁰ of either sign, found by scanning t = log₁₀|x|. */
    private fun logScan(f: Expr, x: String, lhs: Expr, rhs: Expr, opts: Options): List<Solution> {
        val g = Compiler.compile(Simplifier.simplify(f), listOf(x), opts.angle)
        val arr = DoubleArray(1)
        val out = ArrayList<Solution>()
        for (sign in listOf(1.0, -1.0)) {
            val h: (Double) -> Double = { t -> arr[0] = sign * Math.pow(10.0, t); g(arr) }
            for (t in RootFinding.scan(h, -30.0, 30.0, 6000).roots) {
                val v = sign * Math.pow(10.0, t)
                if (verify(lhs, rhs, x, v, opts.angle) != null) continue
                if (out.none { abs(it.value.re - v) <= 1e-9 * abs(v) }) out.add(Solution(Complex(v), null, Exactness.APPROXIMATE))
            }
        }
        return out.sortedBy { it.value.re }
    }

    /** Rounds values that are within 1e-12 of an integer or simple fraction. */
    private fun snap(v: Double): Double {
        val r = Math.rint(v)
        return if (abs(v - r) < 1e-11 * max(1.0, abs(v))) r else v
    }
}
