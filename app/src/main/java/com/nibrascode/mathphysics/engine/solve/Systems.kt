package com.nibrascode.mathphysics.engine.solve

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.core.Expr.*
import com.nibrascode.mathphysics.engine.linalg.DMatrix
import com.nibrascode.mathphysics.engine.linalg.RMatrix
import com.nibrascode.mathphysics.engine.symbolic.Derivative
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import kotlin.math.abs
import kotlin.math.max

enum class SystemKind { UNIQUE, NONE, INFINITE, NUMERIC }

data class SystemResult(
    val kind: SystemKind,
    val variables: List<String>,
    /** One map per solution; values are pretty strings (exact when possible). */
    val solutions: List<Map<String, String>>,
    val numeric: List<Map<String, Double>>,
    val steps: List<Step>,
    val exactness: Exactness
)

object Systems {

    fun solveText(lines: List<String>, angle: AngleMode = AngleMode.RAD): SystemResult {
        val eqs = lines.map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val p = Parser.parse(line)
            if (p.relation != Relation.EQ) throw MathException(ErrorCode.NOT_AN_EQUATION, line)
            Simplifier.expand(p.lhs - p.rhs!!)
        }
        if (eqs.isEmpty()) throw MathException(ErrorCode.EMPTY_INPUT)
        val vars = eqs.flatMap { it.variables() }.distinct().sorted()
        if (vars.isEmpty()) throw MathException(ErrorCode.NO_SOLUTION)
        if (vars.size > 10) throw MathException(ErrorCode.TOO_MANY_VARIABLES)
        val linear = linearMatrix(eqs, vars)
        return if (linear != null) solveLinear(linear, vars, eqs) else solveNonlinear(eqs, vars, angle)
    }

    /** Augmented matrix [A | b] if every equation is linear with rational coefficients. */
    private fun linearMatrix(eqs: List<Expr>, vars: List<String>): RMatrix? {
        val rows = eqs.map { e ->
            val row = MutableList(vars.size + 1) { Rational.ZERO }
            val terms = if (e is Sum) e.terms else listOf(e)
            for (t in terms) {
                val (c, rest) = Simplifier.splitCoef(t)
                when {
                    rest is Num && rest.value.isOne -> row[vars.size] = row[vars.size] - c
                    rest is Var -> { val i = vars.indexOf(rest.name); row[i] = row[i] + c }
                    else -> return null
                }
            }
            row
        }
        return RMatrix.of(rows)
    }

    private fun solveLinear(m: RMatrix, vars: List<String>, eqs: List<Expr>): SystemResult {
        val steps = ArrayList<Step>()
        eqs.forEach { steps.add(Step(StepKind.GIVEN, Printer.pretty(it) + " = 0")) }
        val n = vars.size
        steps.add(Step(StepKind.REARRANGE, (0 until m.rows).joinToString("\n") { standardForm(m, it, vars) }))
        val cramer = n == 2 && m.rows == 2 && cramerSteps(m, vars, steps)
        val r = m.rref(n)
        if (!cramer) {
            steps.add(Step(StepKind.GAUSS_ELIMINATION, matrixText(m)))
            r.ops.take(40).forEach { steps.add(Step(StepKind.ROW_OPERATION, it)) }
            if (r.ops.size > 40) steps.add(Step(StepKind.ROW_OPERATION, "… (${r.ops.size - 40})"))
            steps.add(Step(StepKind.SIMPLIFY, matrixText(r.matrix)))
        }
        // inconsistent row: 0 = c
        for (i in 0 until m.rows) {
            if ((0 until n).all { r.matrix[i, it].isZero } && !r.matrix[i, n].isZero) {
                steps.add(Step(StepKind.SYSTEM_INCONSISTENT, "0 = ${NumberFormatter.formatRational(r.matrix[i, n])}"))
                return SystemResult(SystemKind.NONE, vars, emptyList(), emptyList(), steps, Exactness.EXACT)
            }
        }
        if (r.rank == n) {
            val sol = LinkedHashMap<String, String>(); val num = LinkedHashMap<String, Double>()
            r.pivots.forEachIndexed { row, c -> sol[vars[c]] = NumberFormatter.formatRational(r.matrix[row, n]); num[vars[c]] = r.matrix[row, n].toDouble() }
            steps.add(Step(StepKind.SYSTEM_CHECK, checkText(m, vars, r.pivots.indices.associate { vars[r.pivots[it]] to r.matrix[it, n] })))
            sol.forEach { (k, v) -> steps.add(Step(StepKind.RESULT, "$k = $v")) }
            return SystemResult(SystemKind.UNIQUE, vars, listOf(sol), listOf(num), steps, Exactness.EXACT)
        }
        // infinitely many: express pivot variables through free ones
        val free = (0 until n).filter { it !in r.pivots }
        val sol = LinkedHashMap<String, String>()
        r.pivots.forEachIndexed { row, c ->
            var e: Expr = Num(r.matrix[row, n])
            for (f in free) e = e - Prod(listOf(Num(r.matrix[row, f]), Var(vars[f])))
            sol[vars[c]] = Printer.pretty(Simplifier.simplify(e))
        }
        free.forEach { sol[vars[it]] = vars[it] + " ∈ ℝ" }
        steps.add(Step(StepKind.SYSTEM_INFINITE, "", listOf(free.joinToString(", ") { vars[it] })))
        sol.forEach { (k, v) -> steps.add(Step(StepKind.RESULT, if (v.endsWith("ℝ")) v else "$k = $v")) }
        return SystemResult(SystemKind.INFINITE, vars, listOf(sol), emptyList(), steps, Exactness.EXACT)
    }

    private fun fr(r: Rational) = NumberFormatter.formatRational(r)
    private fun par(r: Rational) = if (r.signum < 0 || !r.isInteger) "(${fr(r)})" else fr(r)

    /** Row i of [A | b] written as a₁x + a₂y + … = b. */
    internal fun standardForm(m: RMatrix, i: Int, vars: List<String>): String {
        val sb = StringBuilder()
        for (j in vars.indices) {
            val c = m[i, j]
            if (c.isZero) continue
            val mag = c.abs()
            val coef = if (mag == Rational.ONE) "" else fr(mag)
            sb.append(if (sb.isEmpty()) (if (c.signum < 0) "−" else "") else (if (c.signum < 0) " − " else " + "))
            sb.append(coef).append(vars[j])
        }
        if (sb.isEmpty()) sb.append("0")
        return "$sb = ${fr(m[i, vars.size])}"
    }

    /** 2×2 system by Cramer's rule; returns false (and adds the determinant step) when D = 0. */
    private fun cramerSteps(m: RMatrix, vars: List<String>, steps: MutableList<Step>): Boolean {
        val a = m[0, 0]; val b = m[0, 1]; val c = m[1, 0]; val d = m[1, 1]; val e = m[0, 2]; val f = m[1, 2]
        val det = a * d - b * c
        steps.add(Step(StepKind.SYSTEM_DETERMINANT, "D = | ${fr(a)}  ${fr(b)} ; ${fr(c)}  ${fr(d)} | = ${par(a)}·${par(d)} − ${par(b)}·${par(c)} = ${fr(det)}"))
        if (det.isZero) return false
        val dx = e * d - b * f; val dy = a * f - e * c
        steps.add(Step(StepKind.CRAMER_RULE,
            "D${vars[0]} = | ${fr(e)}  ${fr(b)} ; ${fr(f)}  ${fr(d)} | = ${par(e)}·${par(d)} − ${par(b)}·${par(f)} = ${fr(dx)}\n" +
            "D${vars[1]} = | ${fr(a)}  ${fr(e)} ; ${fr(c)}  ${fr(f)} | = ${par(a)}·${par(f)} − ${par(e)}·${par(c)} = ${fr(dy)}\n" +
            "${vars[0]} = D${vars[0]} / D = ${fr(dx)} / ${par(det)} = ${fr(dx / det)}\n" +
            "${vars[1]} = D${vars[1]} / D = ${fr(dy)} / ${par(det)} = ${fr(dy / det)}"))
        return true
    }

    /** Substitutes the solution into every equation: a₁·(x) + a₂·(y) = b ✓. */
    internal fun checkText(m: RMatrix, vars: List<String>, sol: Map<String, Rational>): String = (0 until m.rows).joinToString("\n") { i ->
        var lhs = Rational.ZERO
        val terms = vars.indices.filter { !m[i, it].isZero }.map { j ->
            val v = sol[vars[j]] ?: Rational.ZERO
            lhs = lhs + m[i, j] * v
            "${par(m[i, j])}·${par(v)}"
        }
        val ok = lhs == m[i, vars.size]
        "${terms.joinToString(" + ").ifEmpty { "0" }} = ${fr(lhs)}${if (ok) " ✓" else " ≠ ${fr(m[i, vars.size])}"}"
    }

    private fun matrixText(m: RMatrix): String = m.a.joinToString("\n") { row ->
        "[ " + row.joinToString("  ") { NumberFormatter.formatRational(it) } + " ]"
    }

    /** Multi-start Newton's method with a symbolic Jacobian. */
    private fun solveNonlinear(eqs: List<Expr>, vars: List<String>, angle: AngleMode): SystemResult {
        val steps = ArrayList<Step>()
        eqs.forEach { steps.add(Step(StepKind.GIVEN, Printer.pretty(it) + " = 0")) }
        if (eqs.size != vars.size) throw MathException(ErrorCode.UNSUPPORTED, "nonlinear ${eqs.size}≠${vars.size}")
        val n = vars.size
        val fs = eqs.map { Compiler.compile(Simplifier.simplify(it), vars, angle) }
        val jac = eqs.map { e -> vars.map { v -> Compiler.compile(Derivative.derive(e, v), vars, angle) } }
        steps.add(Step(StepKind.NEWTON_ITERATION, "J·Δ = −F"))
        val found = ArrayList<DoubleArray>()
        val rnd = java.util.Random(42)
        val starts = ArrayList<DoubleArray>()
        val grid = doubleArrayOf(-10.0, -3.0, -1.0, -0.3, 0.5, 1.0, 3.0, 10.0)
        if (n <= 2) { for (a in grid) for (b in grid) starts.add(if (n == 1) doubleArrayOf(a) else doubleArrayOf(a, b)) }
        repeat(150) { starts.add(DoubleArray(n) { (rnd.nextDouble() * 2 - 1) * 10.0.pow(rnd.nextInt(3) - 1) }) }
        for (s in starts) {
            val x = s.copyOf()
            var ok = false
            for (it in 0 until 60) {
                val f = DoubleArray(n) { fs[it](x) }
                if (f.any { !it.isFinite() }) break
                val norm = f.maxOf { abs(it) }
                if (norm < 1e-13) { ok = true; break }
                val j = DMatrix(n, n) { r, c -> jac[r][c](x) }
                val d = try { j.solve(DoubleArray(n) { -f[it] }) } catch (_: MathException) { break }
                for (k in 0 until n) x[k] += d[k]
                if (d.maxOf { abs(it) } < 1e-14 * max(1.0, x.maxOf { abs(it) })) { ok = DoubleArray(n) { fs[it](x) }.maxOf { abs(it) } < 1e-9; break }
            }
            if (ok && found.none { f -> f.indices.all { abs(f[it] - x[it]) < 1e-7 * max(1.0, abs(x[it])) } }) found.add(x.map { snap(it) }.toDoubleArray())
            if (found.size >= 12) break
        }
        found.sortWith(compareBy({ it[0] }, { if (it.size > 1) it[1] else 0.0 }))
        val nums = found.map { arr -> vars.indices.associate { vars[it] to arr[it] } }
        val sols = nums.map { m -> m.mapValues { NumberFormatter.format(it.value) } }
        sols.forEach { s -> steps.add(Step(StepKind.RESULT, s.entries.joinToString(", ") { "${it.key} ≈ ${it.value}" })) }
        steps.add(Step(StepKind.NOTE_APPROXIMATE))
        return SystemResult(if (found.isEmpty()) SystemKind.NONE else SystemKind.NUMERIC, vars, sols, nums, steps, Exactness.APPROXIMATE)
    }

    private fun Double.pow(e: Int) = Math.pow(this, e.toDouble())
    private fun snap(v: Double): Double { val r = Math.rint(v); return if (abs(v - r) < 1e-10 * max(1.0, abs(v))) r else v }
}
