package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.core.Step
import com.nibrascode.mathphysics.engine.core.StepKind
import com.nibrascode.mathphysics.engine.solve.EquationSolver
import com.nibrascode.mathphysics.engine.solve.SystemKind
import com.nibrascode.mathphysics.engine.solve.Systems
import org.junit.Assert.*
import org.junit.Test

class StepByStepTest {
    private fun List<Step>.of(k: StepKind) = firstOrNull { it.kind == k } ?: error("missing $k in ${map { it.kind }}")
    private fun norm(s: String) = s.replace('−', '-')

    init { if (System.getenv("NMP_PRINT_STEPS") != null) dump() }
    private fun dump() {
        for (q in listOf("3x + 6 = 0", "x^2 - 5x + 6 = 0", "2x^2 + 3x - 2 = 0", "x^2 - 2x + 1 = 0", "x^2 + 2x + 5 = 0", "x^2 - 2 = 0"))
            EquationSolver.solveText(q).steps.forEach { println("$q | ${it.kind} | ${it.args} | ${it.math}") }
        Systems.solveText(listOf("2x + 3y = 7", "x - y = 1")).steps.forEach { println("sys | ${it.kind} | ${it.math}") }
    }

    @Test fun linearIsExplained() {
        val r = EquationSolver.solveText("3x + 6 = 0")
        val kinds = r.steps.map { it.kind }
        assertTrue(kinds.indexOf(StepKind.LINEAR_MOVE_CONSTANT) < kinds.indexOf(StepKind.LINEAR_DIVIDE))
        assertEquals("3x = -6", norm(r.steps.of(StepKind.LINEAR_MOVE_CONSTANT).math))
        assertEquals(listOf("3"), r.steps.of(StepKind.LINEAR_DIVIDE).args)
        assertTrue(norm(r.steps.of(StepKind.LINEAR_DIVIDE).math).endsWith("= -2"))
        assertTrue(r.steps.of(StepKind.VERIFY_SUBSTITUTE).math.contains("✓"))
        assertEquals(-2.0, r.solutions.single().value.re, 0.0)
    }

    @Test fun quadraticIsExplained() {
        val r = EquationSolver.solveText("x^2 - 5x + 6 = 0")
        val s = r.steps
        assertEquals("a = 1,  b = -5,  c = 6", norm(s.of(StepKind.QUADRATIC_COEFFS).math))
        assertTrue(norm(s.of(StepKind.QUADRATIC_DISCRIMINANT).math).endsWith("= 1"))
        val roots = s.of(StepKind.QUADRATIC_ROOTS).math.lines()
        assertEquals(2, roots.size); assertTrue(roots[0].endsWith("= 2")); assertTrue(roots[1].endsWith("= 3"))
        val vieta = s.of(StepKind.VIETA_CHECK).math.lines()
        assertTrue(vieta[0].endsWith("= 5")); assertTrue(vieta[1].endsWith("= 6"))
        assertEquals("(x - 2)(x - 3) = 0", norm(s.of(StepKind.QUADRATIC_FACTORED).math))
        assertEquals(2, s.of(StepKind.VERIFY_SUBSTITUTE).math.lines().count { it.endsWith("✓") })
    }

    @Test fun quadraticSpecialCases() {
        val double = EquationSolver.solveText("x^2 - 2x + 1 = 0").steps
        assertEquals("(x - 1)² = 0", norm(double.of(StepKind.QUADRATIC_FACTORED).math))
        val lead = EquationSolver.solveText("2x^2 + 3x - 2 = 0").steps
        assertTrue(norm(lead.of(StepKind.QUADRATIC_FACTORED).math).startsWith("2("))
        val complex = EquationSolver.solveText("x^2 + 2x + 5 = 0").steps
        assertTrue(complex.none { it.kind == StepKind.QUADRATIC_FACTORED })
        assertTrue(complex.of(StepKind.QUADRATIC_ROOTS).math.contains("i"))
        assertTrue(complex.of(StepKind.VIETA_CHECK).math.lines()[1].endsWith("= 5"))
        val irr = EquationSolver.solveText("x^2 - 2 = 0").steps.of(StepKind.VERIFY_SUBSTITUTE).math
        assertFalse(irr, irr.contains("10⁻"))
    }

    @Test fun twoByTwoUsesCramer() {
        val r = Systems.solveText(listOf("2x + 3y = 7", "x - y = 1"))
        assertEquals(SystemKind.UNIQUE, r.kind)
        assertEquals("2", r.solutions[0]["x"]); assertEquals("1", r.solutions[0]["y"])
        assertEquals("2x + 3y = 7\nx - y = 1", norm(r.steps.of(StepKind.REARRANGE).math))
        assertTrue(norm(r.steps.of(StepKind.SYSTEM_DETERMINANT).math).endsWith("= -5"))
        val cr = r.steps.of(StepKind.CRAMER_RULE).math.lines()
        assertEquals(4, cr.size); assertTrue(cr[2].endsWith("= 2")); assertTrue(cr[3].endsWith("= 1"))
        assertTrue(r.steps.none { it.kind == StepKind.GAUSS_ELIMINATION })
        assertEquals(2, r.steps.of(StepKind.SYSTEM_CHECK).math.lines().count { it.endsWith("✓") })
    }

    @Test fun largerAndSingularSystems() {
        val r = Systems.solveText(listOf("x + y + z = 6", "2x - y + z = 3", "x + 2y - z = 2"))
        assertEquals(SystemKind.UNIQUE, r.kind)
        assertTrue(r.steps.any { it.kind == StepKind.GAUSS_ELIMINATION })
        assertEquals(3, r.steps.of(StepKind.SYSTEM_CHECK).math.lines().count { it.endsWith("✓") })
        val none = Systems.solveText(listOf("x + y = 1", "2x + 2y = 5"))
        assertEquals(SystemKind.NONE, none.kind)
        assertTrue(norm(none.steps.of(StepKind.SYSTEM_DETERMINANT).math).endsWith("= 0"))
        assertTrue(none.steps.any { it.kind == StepKind.SYSTEM_INCONSISTENT })
    }
}
