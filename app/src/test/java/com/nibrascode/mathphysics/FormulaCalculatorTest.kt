package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.physics.*
import com.nibrascode.mathphysics.engine.solve.EquationSolver
import com.nibrascode.mathphysics.engine.solve.Systems
import com.nibrascode.mathphysics.engine.units.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

/** Consistent sample values (SI) for every formula, shared by the round-trip tests. */
object FormulaSamples {
    fun siIdentity(q: Quantity): UnitDef = q.unitIds.map { Units.get(it) }.firstOrNull { it.factorD == 1.0 && it.offsetD == 0.0 } ?: q.siUnit

    /** Values for all variables of [f] that satisfy the formula, or null when none was found. */
    fun assignment(f: Formula, seed: Long = 2026): Map<String, Double>? {
        val rnd = java.util.Random(seed + f.id.hashCode())
        for (attempt in 0 until 60) {
            val vals = f.vars.associate { v ->
                v.symbol to when {
                    f.equation.contains("c_0") && v.quantity == Quantity.SPEED -> (0.3 + rnd.nextDouble() * 0.6) * 299792458.0
                    f.id == "photoelectric" && v.symbol == "f" -> (1 + rnd.nextDouble()) * 1e15
                    f.id == "photoelectric" && v.symbol == "phi_w" -> (1 + rnd.nextDouble()) * 1e-19
                    v.constraint == Constraint.ACUTE -> 0.15 + rnd.nextDouble() * 1.2
                    v.quantity == Quantity.ANGLE -> 0.15 + rnd.nextDouble() * 1.1
                    v.quantity == Quantity.TEMPERATURE -> 200 + rnd.nextDouble() * 200
                    v.quantity == Quantity.RATE -> 0.01 + rnd.nextDouble() * 0.5
                    v.constraint == Constraint.ANY && rnd.nextBoolean() && attempt % 3 == 2 -> -(0.5 + rnd.nextDouble() * 3)
                    else -> 0.5 + rnd.nextDouble() * 3 + (if (v.symbol.startsWith("n") && v.quantity == Quantity.DIMENSIONLESS) rnd.nextInt(3).toDouble() else 0.0)
                }
            }
            for (anchor in f.vars) {
                val known = vals.filterKeys { it != anchor.symbol }.mapValues { (k, x) -> KnownValue(x, siIdentity(f.variable(k).quantity)) }
                val r = try { FormulaSolver.solve(f, anchor.symbol, known) } catch (e: MathException) { continue }
                val a = r.answers.singleOrNull() ?: continue
                return vals + (anchor.symbol to a.valueSI)
            }
        }
        return null
    }
}

class FormulaCalculatorTest {

    private fun close(a: Double, b: Double) = abs(a - b) <= 1e-6 * max(1.0, abs(b))

    /**
     * Solve-for-any-variable coverage over the whole library: compute a consistent set of values, then
     * hide each variable in turn, enter the others (in non-SI units too) and require the original back.
     */
    @Test fun everyFormulaSolvesForEveryVariableInAnyUnit() {
        val failures = ArrayList<String>()
        var pairs = 0
        for (f in FormulaLibrary.all) {
            val s = FormulaSamples.assignment(f) ?: run { failures.add("${f.id}: no sample"); null } ?: continue
            for (v in f.vars) {
                pairs++
                // enter every known value in the last unit of its quantity (km, mA, °F, …) to exercise conversion
                val known = s.filterKeys { it != v.symbol }.mapValues { (k, x) ->
                    val u = f.variable(k).quantity.units.last { it.dim == f.variable(k).quantity.dim }
                    KnownValue(u.fromSI(x), u)
                }
                val r = try { FormulaSolver.solve(f, v.symbol, known) } catch (e: MathException) { failures.add("${f.id}/${v.symbol}: ${e.code}"); continue }
                val periodic = r.steps.any { it.kind == StepKind.PERIODIC_SOLUTIONS }
                if (r.answers.none { abs(it.valueSI - s[v.symbol]!!) <= 1e-6 * max(1.0, abs(s[v.symbol]!!)) } && !(periodic && r.answers.isNotEmpty()))
                    failures.add("${f.id}/${v.symbol}: expected ${s[v.symbol]} got ${r.answers.map { it.valueSI }}")
                // every solved result shows its working: given, substitution or numeric refinement, result
                assertTrue(r.steps.any { it.kind == StepKind.RESULT } || r.answers.isEmpty())
            }
        }
        println("solve-for-any: ${FormulaLibrary.all.size} formulas, $pairs (formula, unknown) pairs, ${failures.size} failures")
        assertTrue("${failures.size} failures:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /** The "solve as equation" bridge: the substituted formula is solved by the general equation solver. */
    @Test fun substitutedFormulaIsSolvedByTheEquationSolver() {
        val failures = ArrayList<String>()
        var pairs = 0
        for (f in FormulaLibrary.all) {
            val s = FormulaSamples.assignment(f) ?: continue
            for (v in f.vars) {
                pairs++
                val eq = FormulaTools.asEquation(f, v.symbol, s)
                val r = try { EquationSolver.solveText(eq, FormulaTools.UNKNOWN, EquationSolver.Options(AngleMode.RAD)) } catch (e: MathException) { failures.add("${f.id}/${v.symbol}: ${e.code} in $eq"); continue }
                val expected = s[v.symbol]!!
                val periodic = r.solutions.any { it.periodic }
                val ok = r.solutions.any { it.isReal && abs(it.value.re - expected) <= 1e-6 * max(1.0, abs(expected)) } || (periodic && r.solutions.isNotEmpty())
                if (!ok) failures.add("${f.id}/${v.symbol}: $eq → ${r.solutions.map { it.value.re }} (want $expected)")
            }
        }
        println("equation bridge: $pairs pairs, ${failures.size} not solved by the general solver")
        assertTrue("${failures.size}/$pairs failures:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun inputValidation() {
        val pos = FVar("m", Quantity.MASS, Constraint.POSITIVE)
        assertEquals(ErrorCode.MISSING_VALUE, FormulaTools.check(pos, null))
        assertEquals(ErrorCode.ZERO_NOT_ALLOWED, FormulaTools.check(pos, 0.0))
        assertEquals(ErrorCode.NEGATIVE_NOT_ALLOWED, FormulaTools.check(pos, -1.0))
        assertNull(FormulaTools.check(pos, 2.0))
        assertEquals(ErrorCode.NEGATIVE_NOT_ALLOWED, FormulaTools.check(FVar("h", Quantity.LENGTH, Constraint.NON_NEGATIVE), -0.1))
        assertNull(FormulaTools.check(FVar("h", Quantity.LENGTH, Constraint.NON_NEGATIVE), 0.0))
        assertEquals(ErrorCode.INVALID_INPUT, FormulaTools.check(FVar("theta", Quantity.ANGLE, Constraint.ACUTE), 2.0))
        assertNull(FormulaTools.check(FVar("x", Quantity.LENGTH, Constraint.ANY), -5.0))
    }

    @Test fun referenceTablesHaveConsistentDimensionsAndKeys() {
        for (r in ReferenceData.all) {
            if (r.table != RefTable.CONSTANTS) assertEquals(r.id, r.table.quantity.dim, r.dim)
            assertTrue(r.id, r.valueSI.isFinite() && r.valueSI > 0)
            r.item.split('+').forEach { assertTrue(r.id, it.matches(Regex("[A-Za-z][A-Za-z0-9_]*"))) }
        }
        assertEquals(ReferenceData.all.size, ReferenceData.byId.size)
        // CODATA 2022 (NIST) values
        assertEquals(9.1093837139e-31, PhysConstants.bySymbol["m_e"]!!.value, 0.0)
        assertEquals(1.0 / (4 * PI * PhysConstants.bySymbol["eps_0"]!!.value), PhysConstants.bySymbol["k_e"]!!.value, 1e-9 * 8.99e9)
        assertEquals(PhysConstants.bySymbol["mu_0"]!!.value * PhysConstants.bySymbol["eps_0"]!!.value * 299792458.0.pow(2), 1.0, 1e-9)
        assertEquals(PhysConstants.bySymbol["h_P"]!!.value / (2 * PI), PhysConstants.bySymbol["hbar"]!!.value, 1e-9 * 1.05e-34)
    }

    @Test fun everyTableRowHasATranslatedName() {
        for (r in ReferenceData.all) {
            r.item.split('+').forEach { assertNotNull(r.id, com.nibrascode.mathphysics.ui.i18n.L10n.refItem(it)) }
            if (r.note != RefNote.NONE) assertNotNull(r.id, com.nibrascode.mathphysics.ui.i18n.L10n.refNote(r.note.name))
        }
        RefTable.entries.forEach { com.nibrascode.mathphysics.ui.i18n.L10n.refTable(it) }
    }

    @Test fun tableValuesOfferedOnlyForMatchingInputs() {
        val weight = FormulaLibrary.byId["weight"]!!
        val g = ReferenceData.forVariable("g", weight.variable("g").quantity, weight.topic)
        assertTrue(g.any { it.item == "planet_mars" } && g.any { it.item == "g_n" })
        assertTrue(g.all { it.dim == Quantity.ACCELERATION.dim })
        assertTrue(ReferenceData.forVariable("mu", Quantity.DIMENSIONLESS).all { it.table == RefTable.FRICTION })
        assertTrue(ReferenceData.forVariable("n1", Quantity.DIMENSIONLESS, Topic.OPTICS).all { it.table == RefTable.REFRACTIVE_INDEX })
        assertTrue(ReferenceData.forVariable("n", Quantity.DIMENSIONLESS, Topic.WAVES).isEmpty())
        assertTrue(ReferenceData.forVariable("theta", Quantity.ANGLE).isEmpty())
        // every variable of every formula: offered rows always have the variable's dimension
        var withTable = 0
        for (f in FormulaLibrary.all) for (v in f.vars) {
            val rows = ReferenceData.forVariable(v.symbol, v.quantity, f.topic)
            if (rows.isNotEmpty()) withTable++
            assertTrue("${f.id}/${v.symbol}", rows.all { it.dim == v.quantity.dim })
        }
        println("reference values offered for $withTable formula inputs")
        // inserting a table value into an input in another unit keeps the physical value
        val water = ReferenceData.table(RefTable.DENSITY).first { it.item == "water" }
        val gcm3 = Units.get("gcm3")
        assertEquals(0.998, gcm3.fromSI(water.valueSI), 1e-12)
        // a density from the table solves a formula end to end
        val f = FormulaLibrary.all.first { it.vars.any { v -> v.quantity == Quantity.DENSITY } && it.vars.size == 3 }
        val target = f.vars.first { it.quantity != Quantity.DENSITY }
        val known = f.vars.filter { it != target }.associate { v -> v.symbol to KnownValue(if (v.quantity == Quantity.DENSITY) water.valueSI else 2.0, FormulaSamples.siIdentity(v.quantity)) }
        assertTrue(FormulaSolver.solve(f, target.symbol, known).answers.isNotEmpty())
    }

    /** The general equation solver covers the equation kinds the calculator links to. */
    @Test fun equationKinds() {
        fun roots(eq: String) = EquationSolver.solveText(eq, "x", EquationSolver.Options(AngleMode.RAD)).solutions.filter { it.isReal }.map { it.value.re }.sorted()
        fun same(a: List<Double>, b: List<Double>) { assertEquals("$a vs $b", b.size, a.size); a.zip(b).forEach { (p, q) -> assertTrue("$a vs $b", close(p, q)) } }
        same(roots("3x + 4 = 19"), listOf(5.0))
        same(roots("x^2 - 5x + 6 = 0"), listOf(2.0, 3.0))
        same(roots("x^3 - 6x^2 + 11x - 6 = 0"), listOf(1.0, 2.0, 3.0))
        same(roots("x^4 - 5x^2 + 4 = 0"), listOf(-2.0, -1.0, 1.0, 2.0))
        same(roots("x^5 - x - 1 = 0"), listOf(1.1673039782614187))
        same(roots("2^x = 10"), listOf(ln(10.0) / ln(2.0)))
        same(roots("e^x = 3x"), listOf(0.6190612867359451, 1.5121345516578424))
        same(roots("ln(x) + x = 2"), listOf(1.5571455989976113))
        val trig = EquationSolver.solveText("sin(x) = 0.5", "x", EquationSolver.Options(AngleMode.RAD))
        assertTrue(trig.solutions.any { close(it.value.re, PI / 6) } && trig.solutions.any { close(it.value.re, 5 * PI / 6) })
        assertTrue(trig.solutions.any { it.periodic })
        assertTrue(trig.steps.isNotEmpty())
        val sys = Systems.solveText(listOf("x + y + z = 6", "2x - y + z = 3", "x + 2y - z = 2"))
        assertEquals(1, sys.solutions.size)
        val nl = Systems.solveText(listOf("x^2 + y^2 = 25", "x - y = 1"))
        assertTrue(nl.solutions.size >= 2)
    }
}
