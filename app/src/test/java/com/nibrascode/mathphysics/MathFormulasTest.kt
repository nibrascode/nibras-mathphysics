package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.core.MathException
import com.nibrascode.mathphysics.engine.physics.*
import com.nibrascode.mathphysics.engine.units.*
import com.nibrascode.mathphysics.ui.i18n.L10n
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.*

/** The expanded mathematics library: every new formula parses, solves, is named in all 11 languages and gives the textbook value. */
class MathFormulasTest {
    private val newIds = listOf(
        "discriminant", "quad_vertex_x", "quad_vertex_y", "vieta_sum", "vieta_product", "diff_squares", "binom_square", "binom_cube",
        "sum_cubes", "diff_cubes", "log_base", "mean_arith", "mean_geo", "mean_harm",
        "heron", "equilateral_area", "equilateral_height", "rhombus_area", "parallelogram_area", "regular_polygon_area",
        "polygon_interior_angle", "ellipse_perimeter", "annulus_area", "triangle_inradius", "triangle_circumradius",
        "cone_area", "cone_frustum", "pyramid_frustum", "cap_volume", "torus_volume", "torus_area", "ellipsoid_volume",
        "tetra_volume", "tetra_area", "octa_volume", "octa_area",
        "double_sin", "double_cos", "double_tan", "half_sin", "angle_sum_sin", "angle_sum_cos", "sum_to_product", "rad_to_deg",
        "distance3d", "midpoint", "point_line_distance", "dot2d", "angle2d",
        "arith_term", "arith_sum", "geo_term", "geo_sum", "geo_inf", "sum_naturals", "sum_squares",
        "cond_prob", "bayes", "z_score", "std_error", "binom_mean", "binom_var", "normal_pdf",
        "exp_growth", "exp_decay", "doubling_time", "loan_payment",
    )
    private val langs = listOf("", "-ar", "-az", "-de", "-es", "-fr", "-in", "-pt", "-ru", "-tr", "-ur")
    private fun si(f: Formula, k: String, x: Double) = KnownValue(x, FormulaSamples.siIdentity(f.variable(k).quantity))
    private fun close(a: Double, b: Double) = abs(a - b) <= 1e-6 * max(1.0, abs(b))

    private fun solve(id: String, target: String, given: Map<String, Double>): Double {
        val f = FormulaLibrary.byId.getValue(id)
        val r = FormulaSolver.solve(f, target, given.mapValues { (k, x) -> si(f, k, x) })
        return r.answers.first().valueSI
    }

    @Test fun libraryCountsAndIdsAreUnique() {
        assertEquals(FormulaLibrary.all.size, FormulaLibrary.all.map { it.id }.toSet().size)
        assertEquals(newIds.size, newIds.toSet().size)
        for (id in newIds) assertTrue("missing $id", id in FormulaLibrary.byId)
        val math = FormulaLibrary.all.filter { it.topic.module == Module.MATHEMATICS }
        assertEquals(99, math.size)
        assertEquals(67, math.count { it.id in newIds })
        assertEquals(32, math.count { it.id !in newIds })
        // core school formulas stay free: the great majority of the new ones are not premium
        val premium = newIds.count { FormulaLibrary.byId.getValue(it).premium }
        assertTrue("premium=$premium", premium in 1..12)
        for (id in listOf("discriminant", "heron", "vieta_sum", "double_sin", "arith_sum", "cond_prob", "z_score", "distance3d"))
            assertFalse(id, FormulaLibrary.byId.getValue(id).premium)
        for (t in listOf(Topic.ALGEBRA, Topic.SEQUENCES, Topic.PROBABILITY)) assertEquals(Module.MATHEMATICS, t.module)
    }

    @Test fun everyNewFormulaSolvesItsMainVariableAndAnotherOne() {
        val failures = ArrayList<String>()
        for (id in newIds) {
            val f = FormulaLibrary.byId.getValue(id)
            val s = FormulaSamples.assignment(f)
            if (s == null) { failures.add("$id: no consistent sample"); continue }
            var solved = 0
            for ((i, v) in f.vars.withIndex()) {
                val known = s.filterKeys { it != v.symbol }.mapValues { (k, x) -> si(f, k, x) }
                val r = try { FormulaSolver.solve(f, v.symbol, known) } catch (e: MathException) { failures.add("$id/${v.symbol}: ${e.code}"); continue }
                val want = s.getValue(v.symbol)
                val periodic = r.answers.isNotEmpty() && r.steps.any { it.kind == com.nibrascode.mathphysics.engine.core.StepKind.PERIODIC_SOLUTIONS }
                if (r.answers.any { close(it.valueSI, want) } || periodic) solved++
                else failures.add("$id/${v.symbol}: wanted $want got ${r.answers.map { it.valueSI }}")
                if (i == 0) assertTrue("$id main variable", solved == 1)
            }
            if (solved < 2) failures.add("$id: only $solved variables solvable")
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun textbookValues() {
        assertEquals(6.0, solve("heron", "A", mapOf("a" to 3.0, "b" to 4.0, "c" to 5.0)), 1e-9)
        assertEquals(1.0, solve("discriminant", "D", mapOf("a" to 1.0, "b" to -3.0, "c" to 2.0)), 1e-12)
        assertEquals(1.5, solve("quad_vertex_x", "x_v", mapOf("a" to 1.0, "b" to -3.0)), 1e-12)
        assertEquals(-0.25, solve("quad_vertex_y", "y_v", mapOf("a" to 1.0, "b" to -3.0, "c" to 2.0)), 1e-12)
        assertEquals(3.0, solve("vieta_sum", "x1", mapOf("x2" to 2.0, "a" to 1.0, "b" to -5.0)), 1e-12)
        assertEquals(6.0, solve("vieta_product", "x1", mapOf("x2" to 2.0, "a" to 1.0, "c" to 12.0)), 1e-12)
        assertEquals(5.0, solve("diff_squares", "S", mapOf("a" to 3.0, "b" to 2.0)), 1e-12)
        assertEquals(125.0, solve("binom_cube", "S", mapOf("a" to 2.0, "b" to 3.0)), 1e-9)
        assertEquals(35.0, solve("sum_cubes", "S", mapOf("a" to 2.0, "b" to 3.0)), 1e-9)
        assertEquals(3.0, solve("log_base", "L", mapOf("x" to 8.0, "b" to 2.0)), 1e-12)
        assertEquals(4.0, solve("mean_geo", "M", mapOf("a" to 2.0, "b" to 8.0)), 1e-12)
        assertEquals(2.4, solve("mean_harm", "M", mapOf("a" to 2.0, "b" to 3.0)), 1e-12)
        assertEquals(sqrt(3.0), solve("equilateral_area", "A", mapOf("a" to 2.0)), 1e-12)
        assertEquals(24.0, solve("rhombus_area", "A", mapOf("d1" to 6.0, "d2" to 8.0)), 1e-12)
        assertEquals(24.0, solve("regular_polygon_area", "A", mapOf("n" to 4.0, "s" to sqrt(24.0))), 1e-9)
        assertEquals(2 * PI / 3, solve("polygon_interior_angle", "alpha_i", mapOf("n" to 6.0)), 1e-12)
        assertEquals(2 * PI * 2.0, solve("ellipse_perimeter", "P_e", mapOf("a" to 2.0, "b" to 2.0)), 1e-9)
        assertEquals(3 * PI, solve("annulus_area", "A", mapOf("R" to 2.0, "r" to 1.0)), 1e-9)
        assertEquals(1.0, solve("triangle_inradius", "r", mapOf("A" to 6.0, "a" to 3.0, "b" to 4.0, "c" to 5.0)), 1e-12)
        assertEquals(2.5, solve("triangle_circumradius", "R", mapOf("A" to 6.0, "a" to 3.0, "b" to 4.0, "c" to 5.0)), 1e-12)
        assertEquals(PI * 3 * (3 + 5), solve("cone_area", "A", mapOf("r" to 3.0, "h" to 4.0)), 1e-9)
        assertEquals(PI * 3 * (4 + 2 + 1) / 3, solve("cone_frustum", "V", mapOf("R" to 2.0, "r" to 1.0, "h" to 3.0)), 1e-9)
        assertEquals(1.0 * (1 + 2 + 4) / 3 * 1, solve("pyramid_frustum", "V", mapOf("A1" to 1.0, "A2" to 4.0, "h" to 1.0)), 1e-9)
        assertEquals(4 * PI / 3 * 8, solve("cap_volume", "V", mapOf("r" to 2.0, "h" to 4.0)) , 1e-9) // h = 2r is the whole sphere
        assertEquals(2 * PI * PI * 3 * 1, solve("torus_volume", "V", mapOf("R" to 3.0, "r" to 1.0)), 1e-9)
        assertEquals(4 * PI * PI * 3 * 1, solve("torus_area", "A", mapOf("R" to 3.0, "r" to 1.0)), 1e-9)
        assertEquals(4 * PI / 3 * 8, solve("ellipsoid_volume", "V", mapOf("a" to 2.0, "b" to 2.0, "c" to 2.0)), 1e-9)
        assertEquals(sqrt(2.0) / 12 * 8, solve("tetra_volume", "V", mapOf("a" to 2.0)), 1e-12)
        assertEquals(sqrt(2.0) / 3 * 8, solve("octa_volume", "V", mapOf("a" to 2.0)), 1e-12)
        assertEquals(0.5, solve("double_sin", "S", mapOf("alpha" to PI / 12)), 1e-12)
        assertEquals(0.5, solve("double_cos", "K", mapOf("alpha" to PI / 6)), 1e-12)
        assertEquals(sqrt(3.0), solve("double_tan", "T", mapOf("alpha" to PI / 6)), 1e-9)
        assertEquals(0.5, solve("half_sin", "S_h", mapOf("alpha" to PI / 3)), 1e-12)
        assertEquals(sin(1.1), solve("angle_sum_sin", "S", mapOf("alpha" to 0.4, "beta" to 0.7)), 1e-12)
        assertEquals(cos(1.1), solve("angle_sum_cos", "K", mapOf("alpha" to 0.4, "beta" to 0.7)), 1e-12)
        assertEquals(sin(0.4) + sin(0.7), solve("sum_to_product", "P_s", mapOf("alpha" to 0.4, "beta" to 0.7)), 1e-12)
        assertEquals(180.0, solve("rad_to_deg", "d_g", mapOf("r_d" to PI)), 1e-9)
        assertEquals(3.0, solve("distance3d", "d", mapOf("x1" to 0.0, "y1" to 0.0, "z1" to 0.0, "x2" to 1.0, "y2" to 2.0, "z2" to 2.0)), 1e-12)
        assertEquals(2.0, solve("midpoint", "x_m", mapOf("x1" to 1.0, "x2" to 3.0)), 1e-12)
        assertEquals(1.0, solve("point_line_distance", "d", mapOf("a" to 3.0, "b" to 4.0, "c" to -5.0, "x0" to 0.0, "y0" to 0.0)), 1e-12)
        assertEquals(11.0, solve("dot2d", "p", mapOf("x1" to 1.0, "y1" to 2.0, "x2" to 3.0, "y2" to 4.0)), 1e-12)
        assertEquals(PI / 2, solve("angle2d", "theta", mapOf("x1" to 1.0, "y1" to 0.0, "x2" to 0.0, "y2" to 5.0)), 1e-9)
        assertEquals(11.0, solve("arith_term", "a_n", mapOf("a1" to 2.0, "n" to 4.0, "d" to 3.0)), 1e-12)
        assertEquals(26.0, solve("arith_sum", "S_n", mapOf("a1" to 2.0, "n" to 4.0, "a_n" to 11.0)), 1e-12)
        assertEquals(24.0, solve("geo_term", "a_n", mapOf("a1" to 3.0, "q" to 2.0, "n" to 4.0)), 1e-12)
        assertEquals(45.0, solve("geo_sum", "S_n", mapOf("a1" to 3.0, "q" to 2.0, "n" to 4.0)), 1e-9)
        assertEquals(2.0, solve("geo_inf", "S_s", mapOf("a1" to 1.0, "q" to 0.5)), 1e-12)
        assertEquals(55.0, solve("sum_naturals", "S_n", mapOf("n" to 10.0)), 1e-12)
        assertEquals(385.0, solve("sum_squares", "S_n", mapOf("n" to 10.0)), 1e-12)
        assertEquals(0.5, solve("cond_prob", "P_AgB", mapOf("P_AnB" to 0.2, "P_B" to 0.4)), 1e-12)
        assertEquals(0.5, solve("bayes", "P_AgB", mapOf("P_BgA" to 0.9, "P_A" to 0.1, "P_B" to 0.18)), 1e-12)
        assertEquals(2.0, solve("z_score", "z", mapOf("x" to 70.0, "mu" to 50.0, "sigma" to 10.0)), 1e-12)
        assertEquals(2.0, solve("std_error", "SE", mapOf("sigma" to 10.0, "n" to 25.0)), 1e-12)
        assertEquals(30.0, solve("binom_mean", "E_b", mapOf("n" to 100.0, "p" to 0.3)), 1e-12)
        assertEquals(21.0, solve("binom_var", "V_b", mapOf("n" to 100.0, "p" to 0.3)), 1e-9)
        assertEquals(1 / sqrt(2 * PI), solve("normal_pdf", "f_x", mapOf("x" to 0.0, "mu" to 0.0, "sigma" to 1.0)), 1e-12)
        assertEquals(1210.0, solve("exp_growth", "y", mapOf("y0" to 1000.0, "r_g" to 0.1, "t" to 2.0)), 1e-9)
        assertEquals(810.0, solve("exp_decay", "y", mapOf("y0" to 1000.0, "r_g" to 0.1, "t" to 2.0)), 1e-9)
    }

    @Test fun doublingTimeAndLoan() {
        assertEquals(ln(2.0) / ln(1.07), solve("doubling_time", "t_d", mapOf("r_g" to 0.07)), 1e-9)
        assertEquals(1000.0 * 0.01 / (1 - 1.01.pow(-12)), solve("loan_payment", "pmt", mapOf("L_0" to 1000.0, "r_m" to 0.01, "n_p" to 12.0)), 1e-6)
    }

    @Test fun everyNewFormulaIsNamedInAllElevenLanguages() {
        val resDir = File("src/main/res").takeIf { it.isDirectory } ?: File("app/src/main/res")
        for (suffix in langs) {
            val xml = File(resDir, "values$suffix/strings.xml").readText()
            for (id in newIds) {
                val m = Regex("<string name=\"f_$id\"[^>]*>([^<]*)</string>").find(xml)
                assertNotNull("f_$id missing in values$suffix", m)
                assertTrue("f_$id blank in values$suffix", m!!.groupValues[1].isNotBlank())
            }
            for (t in listOf(Topic.ALGEBRA, Topic.SEQUENCES, Topic.PROBABILITY)) {
                val m = Regex("<string name=\"topic_${t.name}\"[^>]*>([^<]*)</string>").find(xml)
                assertTrue("topic ${t.name} missing in values$suffix", m != null && m.groupValues[1].isNotBlank())
            }
        }
        for (id in newIds) assertNotNull("L10n.formula($id)", L10n.formula(id))
        for (t in Topic.entries) L10n.topic(t)
    }

    @Test fun topicsAreAllPopulated() {
        for (t in Topic.entries) assertTrue(t.name, FormulaLibrary.byTopic(t).isNotEmpty())
    }
}
