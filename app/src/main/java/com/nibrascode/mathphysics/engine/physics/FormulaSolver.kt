package com.nibrascode.mathphysics.engine.physics

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.core.Expr.*
import com.nibrascode.mathphysics.engine.solve.EquationSolver
import com.nibrascode.mathphysics.engine.solve.Isolator
import com.nibrascode.mathphysics.engine.solve.RootFinding
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import com.nibrascode.mathphysics.engine.units.Dim
import com.nibrascode.mathphysics.engine.units.UnitDef
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/** Dimensional analysis of expression trees. */
object DimensionAnalyzer {
    fun dimOf(e: Expr, dims: Map<String, Dim>): Dim = when (e) {
        is Num, is Real -> Dim.NONE
        is Const -> Dim.NONE
        is Var -> dims[e.name] ?: PhysConstants.bySymbol[e.name]?.dim ?: throw MathException(ErrorCode.UNKNOWN_VARIABLE, e.name)
        is Sum -> {
            val ds = e.terms.filter { !(it is Num && it.value.isZero) }.map { dimOf(it, dims) }
            val first = ds.firstOrNull() ?: Dim.NONE
            if (ds.any { it != first }) throw MathException(ErrorCode.DIMENSION_MISMATCH, ds.joinToString(" + "))
            first
        }
        is Prod -> e.factors.fold(Dim.NONE) { acc, f -> acc * dimOf(f, dims) }
        is Pow -> {
            val b = dimOf(e.base, dims)
            val x = e.exp
            val r = (x as? Num)?.value ?: (if (x.variables().isEmpty()) Evaluator.evalExact(x) else null)
            if (r != null) b.pow(r) else {
                if (!b.isNone || !dimOf(x, dims).isNone) throw MathException(ErrorCode.DIMENSION_MISMATCH, "exponent")
                Dim.NONE
            }
        }
        is Fn -> when (e.name) {
            "sqrt" -> dimOf(e.args[0], dims).pow(Rational.HALF)
            "cbrt" -> dimOf(e.args[0], dims).pow(Rational.of(1, 3))
            "abs", "floor", "ceil", "round" -> dimOf(e.args[0], dims)
            "min", "max" -> dimOf(Sum(e.args), dims)
            else -> {
                e.args.forEach { if (!dimOf(it, dims).isNone) throw MathException(ErrorCode.DIMENSION_MISMATCH, e.name) }
                Dim.NONE
            }
        }
    }
}

data class KnownValue(val value: Double, val unit: UnitDef)

data class FormulaAnswer(
    val valueSI: Double,
    val exactness: Exactness,
    /** Rearranged formula (target = …) when symbolic isolation succeeded. */
    val rearranged: Expr?
)

data class FormulaResult(
    val formula: Formula,
    val target: String,
    val answers: List<FormulaAnswer>,
    val rejected: List<Pair<Double, StepKind>>,
    val steps: List<Step>,
    /** "If x doubles, target is multiplied by k" for every known variable (simple-language explanation). */
    val sensitivity: List<Pair<String, Double>>
)

object FormulaSolver {

    private val cache = HashMap<String, Pair<Expr, Expr>>()

    fun equation(f: Formula): Pair<Expr, Expr> = synchronized(cache) {
        cache.getOrPut(f.id) {
            val p = Parser.parse(f.equation, ParseOptions(knownVariables = f.vars.map { it.symbol }.toSet() + PhysConstants.bySymbol.keys, splitIdentifiers = false))
            p.lhs to (p.rhs ?: throw MathException(ErrorCode.NOT_AN_EQUATION))
        }
    }

    /** Verifies that both sides of the formula have the same dimension; returns that dimension. */
    fun checkDimensions(f: Formula): Dim {
        val (l, r) = equation(f)
        val dims = f.vars.associate { it.symbol to it.quantity.dim }
        val dl = DimensionAnalyzer.dimOf(l, dims); val dr = DimensionAnalyzer.dimOf(r, dims)
        if (dl != dr) throw MathException(ErrorCode.DIMENSION_MISMATCH, "$dl ≠ $dr")
        return dl
    }

    fun rearrange(f: Formula, target: String): List<Expr>? {
        val (l, r) = equation(f)
        val iso = Isolator.isolate(l, r, target) ?: return null
        return iso.branches.map { it.solution }
    }

    fun solve(f: Formula, target: String, known: Map<String, KnownValue>): FormulaResult {
        val steps = ArrayList<Step>()
        val (lhs, rhs) = equation(f)
        val tv = f.variable(target)
        steps.add(Step(StepKind.GIVEN, Printer.pretty(lhs) + " = " + Printer.pretty(rhs)))
        // validate & convert inputs
        val si = LinkedHashMap<String, Double>()
        for (v in f.vars) {
            if (v.symbol == target) continue
            val k = known[v.symbol] ?: throw MathException(ErrorCode.MISSING_VALUE, v.symbol)
            if (!k.value.isFinite()) throw MathException(ErrorCode.NOT_A_NUMBER, v.symbol)
            if (k.unit.dim != v.quantity.dim) throw MathException(ErrorCode.DIMENSION_MISMATCH, v.symbol)
            val s = k.unit.toSI(k.value)
            when (v.constraint) {
                Constraint.POSITIVE -> if (s <= 0) throw MathException(if (s == 0.0) ErrorCode.ZERO_NOT_ALLOWED else ErrorCode.NEGATIVE_NOT_ALLOWED, v.symbol)
                Constraint.NON_NEGATIVE -> if (s < 0) throw MathException(ErrorCode.NEGATIVE_NOT_ALLOWED, v.symbol)
                Constraint.ACUTE -> if (s < 0 || s > Math.PI / 2 + 1e-12) throw MathException(ErrorCode.INVALID_INPUT, v.symbol)
                else -> {}
            }
            si[v.symbol] = s
            val siU = v.quantity.siUnit
            if (k.unit.id != siU.id && siU.symbol.isNotEmpty())
                steps.add(Step(StepKind.CONVERT_UNITS, "${Printer.prettyName(v.symbol)} = ${NumberFormatter.format(k.value)} ${k.unit.symbol} = ${NumberFormatter.format(s)} ${siU.symbol}"))
        }
        val constVals = PhysConstants.all.associate { it.symbol to it.value }
        val usedConsts = (lhs.variables() + rhs.variables()).filter { it in constVals }
        if (usedConsts.isNotEmpty()) steps.add(Step(StepKind.GIVEN, usedConsts.joinToString(", ") { c -> PhysConstants.bySymbol[c]!!.let { "${it.display} = ${NumberFormatter.format(it.value)}" } }))
        val env = si + constVals
        val ctx = EvalContext(AngleMode.RAD, env)

        val answers = ArrayList<FormulaAnswer>()
        val rejected = ArrayList<Pair<Double, StepKind>>()
        val iso = Isolator.isolate(lhs, rhs, target)
        fun numericPath() {
            // substitute numbers and solve numerically / as a polynomial
            val subL = Simplifier.simplify(lhs.substitute(env.mapValues { Real(it.value) }))
            val subR = Simplifier.simplify(rhs.substitute(env.mapValues { Real(it.value) }))
            steps.add(Step(StepKind.SUBSTITUTE, Printer.pretty(subL) + " = " + Printer.pretty(subR)))
            val candidates = ArrayList<Double>()
            val res = try { EquationSolver.solve(subL, subR, target, EquationSolver.Options(AngleMode.RAD, -1e6, 1e6)) } catch (e: MathException) { null }
            res?.solutions?.filter { it.isReal }?.forEach { candidates.add(it.value.re) }
            // wide logarithmic scan for physical magnitudes far from 1
            val g = Compiler.compile(Simplifier.simplify(subL - subR), listOf(target))
            val arr = DoubleArray(1)
            for (sign in if (tv.constraint == Constraint.ANY) listOf(1.0, -1.0) else listOf(1.0)) {
                val h: (Double) -> Double = { t -> arr[0] = sign * 10.0.pow(t); g(arr) }
                RootFinding.scan(h, -40.0, 40.0, 4000).roots.forEach { t -> candidates.add(sign * 10.0.pow(t)) }
            }
            steps.add(Step(StepKind.NUMERIC_REFINE))
            val uniq = candidates.sorted().fold(ArrayList<Double>()) { acc, c -> if (acc.none { abs(it - c) <= 1e-9 * max(abs(c), 1e-300) }) acc.add(c); acc }
            for (c in uniq) accept(c, tv, lhs, rhs, target, env, rejected, steps)?.let { answers.add(FormulaAnswer(it, Exactness.APPROXIMATE, null)) }
        }
        if (iso != null && iso.branches.isNotEmpty()) {
            if (iso.branches.any { it.periodic } && tv.constraint != Constraint.ACUTE) steps.add(Step(StepKind.PERIODIC_SOLUTIONS, "", listOf("2πk")))
            for (b in iso.branches.distinctBy { it.solution.key() }) {
                steps.add(Step(StepKind.REARRANGE, "${Printer.prettyName(target)} = ${Printer.pretty(b.solution)}"))
                val substituted = b.solution.substitute(env.filterKeys { it in si }.mapValues { Real(it.value) })
                steps.add(Step(StepKind.SUBSTITUTE, "${Printer.prettyName(target)} = ${Printer.pretty(substituted)}"))
                val value = try { Evaluator.eval(b.solution, ctx) } catch (e: MathException) {
                    rejected.add(Double.NaN to StepKind.REJECT_UNDEFINED); steps.add(Step(StepKind.REJECT_UNDEFINED, Printer.pretty(substituted))); continue
                }
                accept(value, tv, lhs, rhs, target, env, rejected, steps)?.let { answers.add(FormulaAnswer(it, Exactness.EXACT, b.solution)) }
            }
            // the principal branches of a periodic inverse (acos, asin, …) can all violate the target's
            // constraint (e.g. ω > 0): look for the physical solution numerically instead
            if (answers.isEmpty() && iso.branches.any { it.periodic }) {
                numericPath()
                // a periodic target has infinitely many roots: keep the smallest few
                val few = answers.sortedBy { abs(it.valueSI) }.take(3)
                answers.clear(); answers.addAll(few.sortedBy { it.valueSI })
            }
        } else {
            // target occurs several times
            numericPath()
        }
        // dimension check of the result
        val dims = f.vars.associate { it.symbol to it.quantity.dim }
        try {
            checkDimensions(f)
            steps.add(Step(StepKind.DIMENSION_CHECK, "[${Printer.prettyName(target)}] = ${tv.quantity.dim} ✓"))
        } catch (e: MathException) { steps.add(Step(StepKind.DIMENSION_CHECK, "✗ ${e.detail}")) }
        val unique = answers.fold(ArrayList<FormulaAnswer>()) { acc, a -> if (acc.none { abs(it.valueSI - a.valueSI) <= 1e-12 * max(1e-300, abs(a.valueSI)) }) acc.add(a); acc }
        for (a in unique) steps.add(Step(StepKind.RESULT, "${Printer.prettyName(target)} = ${NumberFormatter.format(a.valueSI)} ${tv.quantity.siUnit.symbol}".trim()))
        if (unique.any { it.exactness == Exactness.APPROXIMATE }) steps.add(Step(StepKind.NOTE_APPROXIMATE))
        val sens = if (unique.size == 1) sensitivity(f, target, known, unique[0].valueSI) else emptyList()
        return FormulaResult(f, target, unique, rejected, steps, sens)
    }

    private fun accept(value: Double, tv: FVar, lhs: Expr, rhs: Expr, target: String, env: Map<String, Double>, rejected: MutableList<Pair<Double, StepKind>>, steps: MutableList<Step>): Double? {
        if (!value.isFinite()) { rejected.add(value to StepKind.REJECT_UNDEFINED); return null }
        val ok = when (tv.constraint) { Constraint.POSITIVE -> value > 0; Constraint.NON_NEGATIVE -> value >= 0; Constraint.ACUTE -> value >= 0 && value <= Math.PI / 2 + 1e-12; Constraint.ANY -> true }
        if (!ok) {
            rejected.add(value to StepKind.REJECT_CONSTRAINT)
            steps.add(Step(StepKind.REJECT_CONSTRAINT, "${Printer.prettyName(target)} = ${NumberFormatter.format(value)}"))
            return null
        }
        val c = EvalContext(AngleMode.RAD, env + (target to value))
        val l = try { Evaluator.eval(lhs, c) } catch (_: MathException) { rejected.add(value to StepKind.REJECT_UNDEFINED); return null }
        val r = try { Evaluator.eval(rhs, c) } catch (_: MathException) { rejected.add(value to StepKind.REJECT_UNDEFINED); return null }
        if (abs(l - r) > 1e-7 * max(abs(l), abs(r)).coerceAtLeast(1e-300) && abs(l - r) > 1e-280) {
            rejected.add(value to StepKind.CHECK_SOLUTION); return null
        }
        return if (value == 0.0) 0.0 else value
    }

    /** For each known input: the factor by which the result changes when that input doubles. */
    private fun sensitivity(f: Formula, target: String, known: Map<String, KnownValue>, base: Double): List<Pair<String, Double>> {
        if (base == 0.0) return emptyList()
        val out = ArrayList<Pair<String, Double>>()
        for (v in f.vars) {
            if (v.symbol == target || v.quantity == com.nibrascode.mathphysics.engine.units.Quantity.ANGLE) continue
            val k = known[v.symbol] ?: continue
            if (k.value == 0.0) continue
            val changed = known.toMutableMap(); changed[v.symbol] = KnownValue(k.value * 2, k.unit)
            val r = try { solve(f.copy(), target, changed, sensitivityPass = true) } catch (_: Exception) { null } ?: continue
            val nv = r.answers.singleOrNull()?.valueSI ?: continue
            val ratio = nv / base
            if (ratio.isFinite() && abs(ratio - 1) > 1e-9) out.add(v.symbol to ratio)
        }
        return out
    }

    private fun solve(f: Formula, target: String, known: Map<String, KnownValue>, sensitivityPass: Boolean): FormulaResult? {
        val (lhs, rhs) = equation(f)
        val iso = Isolator.isolate(lhs, rhs, target) ?: return null
        val env = f.vars.filter { it.symbol != target }.associate { it.symbol to known[it.symbol]!!.unit.toSI(known[it.symbol]!!.value) } + PhysConstants.all.associate { it.symbol to it.value }
        val vals = iso.branches.mapNotNull { b -> try { Evaluator.eval(b.solution, EvalContext(AngleMode.RAD, env)) } catch (_: MathException) { null } }
            .filter { v -> when (f.variable(target).constraint) { Constraint.POSITIVE -> v > 0; Constraint.NON_NEGATIVE -> v >= 0; Constraint.ACUTE -> v >= 0 && v <= Math.PI / 2 + 1e-12; else -> true } }
        if (vals.size != 1) return null
        return FormulaResult(f, target, listOf(FormulaAnswer(vals[0], Exactness.EXACT, null)), emptyList(), emptyList(), emptyList())
    }
}
