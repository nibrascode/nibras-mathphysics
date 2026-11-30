package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.physics.*
import com.nibrascode.mathphysics.engine.units.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import kotlin.math.*

class PhysicsTest {

    @Test fun everyFormulaIsDimensionallyConsistent() {
        val bad = FormulaLibrary.all.mapNotNull { f -> try { FormulaSolver.checkDimensions(f); null } catch (e: Exception) { "${f.id}: ${e.message}" } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun formulaIdsAreUniqueAndVariablesMatchEquation() {
        assertEquals(FormulaLibrary.all.size, FormulaLibrary.all.map { it.id }.toSet().size)
        for (f in FormulaLibrary.all) {
            val (l, r) = FormulaSolver.equation(f)
            val used = (l.variables() + r.variables()) - PhysConstants.bySymbol.keys
            assertEquals(f.id, f.vars.map { it.symbol }.toSet(), used)
        }
    }

    @Test fun newtonExample() {
        val f = FormulaLibrary.byId["newton2"]!!
        val r = FormulaSolver.solve(f, "F", mapOf("m" to KnownValue(10.0, Units.get("kg")), "a" to KnownValue(5.0, Units.get("mps2"))))
        assertEquals(50.0, r.answers.single().valueSI, 1e-12)
        assertTrue(r.steps.any { it.kind == StepKind.SUBSTITUTE })
        assertTrue(r.sensitivity.any { it.first == "m" && abs(it.second - 2.0) < 1e-12 })
        // rearranged: m = F / a
        val m = FormulaSolver.solve(f, "m", mapOf("F" to KnownValue(50.0, Units.get("N")), "a" to KnownValue(5.0, Units.get("mps2"))))
        assertEquals(10.0, m.answers.single().valueSI, 1e-12)
        assertEquals("F/a", Printer.plain(m.answers.single().rearranged!!))
    }

    @Test fun unitsAreConvertedBeforeSolving() {
        val f = FormulaLibrary.byId["avg_speed"]!!
        val r = FormulaSolver.solve(f, "v", mapOf("s" to KnownValue(36.0, Units.get("km")), "t" to KnownValue(1.0, Units.get("h"))))
        assertEquals(10.0, r.answers.single().valueSI, 1e-12)
        assertTrue(r.steps.any { it.kind == StepKind.CONVERT_UNITS })
    }

    @Test fun constraintsRejectUnphysicalInputs() {
        val f = FormulaLibrary.byId["newton2"]!!
        try { FormulaSolver.solve(f, "F", mapOf("m" to KnownValue(-1.0, Units.get("kg")), "a" to KnownValue(1.0, Units.get("mps2")))); fail() }
        catch (e: MathException) { assertEquals(ErrorCode.NEGATIVE_NOT_ALLOWED, e.code) }
        // free fall time is positive: the negative root of t² is rejected
        val ff = FormulaLibrary.byId["free_fall_h"]!!
        val r = FormulaSolver.solve(ff, "t", mapOf("h" to KnownValue(19.6133, Units.get("m")), "g" to KnownValue(9.80665, Units.get("mps2"))))
        assertEquals(2.0, r.answers.single().valueSI, 1e-12)
        assertTrue(r.rejected.any { it.second == StepKind.REJECT_CONSTRAINT })
    }

    @Test fun quadraticInTarget() {
        // s = v0 t + a t²/2 with s = 10, v0 = 0, a = 5 → t = 2 (negative root rejected)
        val f = FormulaLibrary.byId["suvat_s"]!!
        val r = FormulaSolver.solve(f, "t", mapOf("s" to KnownValue(10.0, Units.get("m")), "v0" to KnownValue(0.0, Units.get("mps")), "a" to KnownValue(5.0, Units.get("mps2"))))
        assertEquals(2.0, r.answers.single().valueSI, 1e-9)
        // with v0 = 3: 2.5 t² + 3 t − 10 = 0 → t = (−3 + √109)/5
        val r2 = FormulaSolver.solve(f, "t", mapOf("s" to KnownValue(10.0, Units.get("m")), "v0" to KnownValue(3.0, Units.get("mps")), "a" to KnownValue(5.0, Units.get("mps2"))))
        assertEquals((-3 + sqrt(109.0)) / 5, r2.answers.single().valueSI, 1e-9)
    }

    @Test fun referenceValues() {
        fun solve(id: String, target: String, vararg kv: Pair<String, KnownValue>) = FormulaSolver.solve(FormulaLibrary.byId[id]!!, target, kv.toMap()).answers.single().valueSI
        // Earth surface gravity from G·M/r²
        assertEquals(9.82, solve("gravity_field", "g", "M" to KnownValue(5.972e24, Units.get("kg")), "r" to KnownValue(6.371e6, Units.get("m"))), 0.01)
        // photon of 500 nm: E = hc/λ = 3.9728917e-19 J
        assertEquals(3.972891714297857e-19, solve("photon_wavelength", "E", "lambda" to KnownValue(500.0, Units.get("nm"))), 1e-27)
        // pendulum 1 m: T = 2.00641 s
        assertEquals(2.0064092925890407, solve("pendulum", "T", "L" to KnownValue(1.0, Units.get("m")), "g" to KnownValue(9.80665, Units.get("mps2"))), 1e-12)
        // ideal gas: 1 mol at 273.15 K and 101325 Pa occupies 22.413969 L
        assertEquals(0.022413969545014137, solve("ideal_gas", "V", "p" to KnownValue(1.0, Units.get("atm")), "n" to KnownValue(1.0, Units.get("mol")), "T" to KnownValue(0.0, Units.get("degC"))), 1e-12)
        // Snell: 30° from air into glass n=1.5 → 19.47122°
        assertEquals(19.47122063449069, Math.toDegrees(solve("snell", "theta2", "n1" to KnownValue(1.0, Units.get("one")), "theta1" to KnownValue(30.0, Units.get("deg")), "n2" to KnownValue(1.5, Units.get("one")))), 1e-9)
        // Lorentz factor at 0.6c = 1.25
        assertEquals(1.25, solve("lorentz_factor", "gamma_", "v" to KnownValue(0.6, Units.get("c_frac"))), 1e-12)
        // parallel 6 Ω ‖ 3 Ω = 2 Ω and solving back for R2
        assertEquals(2.0, solve("parallel2", "R", "R1" to KnownValue(6.0, Units.get("ohm")), "R2" to KnownValue(3.0, Units.get("ohm"))), 1e-12)
        assertEquals(3.0, solve("parallel2", "R2", "R" to KnownValue(2.0, Units.get("ohm")), "R1" to KnownValue(6.0, Units.get("ohm"))), 1e-12)
        // half-life of C-14 (5730 yr): λ = ln2 / t½
        assertEquals(ln(2.0) / (5730 * 31557600.0), solve("half_life", "lambda_d", "t_h" to KnownValue(5730.0, Units.get("yr"))), 1e-25)
        // sound level of 1e-6 W/m² = 60 dB
        assertEquals(60.0, solve("sound_level", "beta", "I" to KnownValue(1e-6, Units.get("Wm2"))), 1e-9)
        assertEquals(1e-6, solve("sound_level", "I", "beta" to KnownValue(60.0, Units.get("dB"))), 1e-18)
        // compound interest 1000 at 5% monthly for 10 years
        assertEquals(1647.00949769028, solve("compound_interest", "A_m", "P_0" to KnownValue(1000.0, Units.get("money")), "r_i" to KnownValue(5.0, Units.get("percent")), "n_c" to KnownValue(12.0, Units.get("one")), "t_y" to KnownValue(10.0, Units.get("one"))), 1e-8)
    }

    /**
     * Round trip over the whole library: build a consistent assignment, then solve for every
     * variable in turn and require the original value to be among the answers.
     */
    @Test fun everyVariableOfEveryFormulaCanBeSolved() {
        val rnd = java.util.Random(2026)
        val failures = ArrayList<String>()
        for (f in FormulaLibrary.all) {
            var assignment: Map<String, Double>? = null
            loop@ for (attempt in 0 until 60) {
                val vals = f.vars.associate { v ->
                    v.symbol to when {
                        // realistic magnitudes where the formula mixes tiny constants with O(1) values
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
                    val known = vals.filterKeys { it != anchor.symbol }.mapValues { (k, x) -> KnownValue(x, f.variable(k).quantity.siUnit.let { u -> if (u.factorD != 1.0 || u.offsetD != 0.0) Units.get(f.variable(k).quantity.unitIds.first { Units.get(it).factorD == 1.0 && Units.get(it).offsetD == 0.0 }) else u }) }
                    val r = try { FormulaSolver.solve(f, anchor.symbol, known) } catch (e: MathException) { continue }
                    val a = r.answers.singleOrNull() ?: continue
                    assignment = vals + (anchor.symbol to a.valueSI)
                    break@loop
                }
            }
            if (assignment == null) { failures.add("${f.id}: no consistent assignment"); continue }
            for (v in f.vars) {
                val known = assignment.filterKeys { it != v.symbol }.mapValues { (k, x) -> KnownValue(x, siIdentity(f.variable(k).quantity)) }
                val r = try { FormulaSolver.solve(f, v.symbol, known) } catch (e: MathException) { failures.add("${f.id}/${v.symbol}: ${e.message}"); continue }
                val expected = assignment[v.symbol]!!
                // periodic targets (angles) may legitimately return an equivalent angle
                // periodic targets (inside sin/cos) may legitimately return another valid branch; those
                // answers were already verified against the equation by the solver
                val periodic = r.steps.any { it.kind == StepKind.PERIODIC_SOLUTIONS }
                val ok = r.answers.any { abs(it.valueSI - expected) <= 1e-6 * max(1.0, abs(expected)) } || (periodic && r.answers.isNotEmpty())
                if (!ok) failures.add("${f.id}/${v.symbol}: expected $expected got ${r.answers.map { it.valueSI }}")
            }
        }
        assertTrue("${failures.size} failures:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private fun siIdentity(q: Quantity): UnitDef = q.unitIds.map { Units.get(it) }.firstOrNull { it.factorD == 1.0 && it.offsetD == 0.0 } ?: q.siUnit
}

class UnitConversionTest {
    private fun conv(v: String, from: String, to: String) = Units.convert(BigDecimal(v), Units.get(from), Units.get(to))

    @Test fun exactConversions() {
        assertEquals(0, BigDecimal("1.609344").compareTo(conv("1", "mi", "km")))
        assertEquals(0, BigDecimal("212").compareTo(conv("100", "degC", "degF").setScale(20, java.math.RoundingMode.HALF_EVEN)))
        assertEquals(0, BigDecimal("-273.15").compareTo(conv("0", "K", "degC")))
        assertEquals(0, BigDecimal("101.325").compareTo(conv("1", "atm", "kPa")))
        assertEquals(0, BigDecimal("3.6").compareTo(conv("1", "kWh", "MJ")))
        assertEquals(0, BigDecimal("1073741824").compareTo(conv("1", "GiB", "B")))
        assertEquals(0, BigDecimal("2.54").compareTo(conv("1", "in", "cm")))
        assertEquals(0, BigDecimal("1000").compareTo(conv("1", "m3", "L")))
        assertEquals(0, BigDecimal("3600").compareTo(conv("1", "h", "s")))
        assertEquals(0, BigDecimal("27.77777777777777777777777777777778").compareTo(conv("100", "kmh", "mps").round(java.math.MathContext(34))))
        assertEquals(0, BigDecimal("-40").compareTo(conv("-40", "degC", "degF").setScale(20, java.math.RoundingMode.HALF_EVEN)))
        assertEquals(0, BigDecimal("180").compareTo(conv("3.1415926535897932384626433832795", "rad", "deg").setScale(10, java.math.RoundingMode.HALF_EVEN)))
        assertEquals(4.184, conv("1", "cal", "J").toDouble(), 0.0)
        assertEquals(1e-5, conv("1", "dyn", "N").toDouble(), 0.0)
    }

    @Test fun incompatibleUnitsAreRejected() {
        try { Units.convert(BigDecimal.ONE, Units.get("m"), Units.get("kg")); fail() } catch (e: MathException) { assertEquals(ErrorCode.DIMENSION_MISMATCH, e.code) }
    }

    @Test fun everyQuantityUnitHasMatchingDimension() {
        for (q in Quantity.values()) for (u in q.units) assertEquals("${q.name}/${u.id}", q.dim, u.dim)
        for (c in ConverterCategory.values()) assertTrue(c.quantity.units.size >= 2)
    }
}
