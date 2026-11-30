package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.calculus.*
import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.linalg.*
import com.nibrascode.mathphysics.engine.solve.*
import com.nibrascode.mathphysics.engine.symbolic.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class EquationSolverTest {
    private fun solve(s: String, v: String? = null, angle: AngleMode = AngleMode.RAD) = EquationSolver.solveText(s, v, EquationSolver.Options(angle))
    private fun reals(r: SolveResult) = r.solutions.filter { it.isReal }.map { it.value.re }.sorted()

    @Test fun linear() {
        val r = solve("2x + 3 = 11")
        assertEquals(listOf(4.0), reals(r))
        assertEquals(Exactness.EXACT, r.solutions[0].exactness)
        assertEquals("3/7", Printer.plain(solve("7x = 3").solutions[0].exact!!))
    }

    @Test fun quadraticExactSurds() {
        val r = solve("x^2 - 2 = 0")
        assertEquals(2, r.solutions.size)
        assertEquals(-sqrt(2.0), reals(r)[0], 1e-14)
        assertTrue(r.solutions.all { it.exactness == Exactness.EXACT })
        assertTrue(r.solutions.map { Printer.plain(it.exact!!) }.contains("sqrt(2)"))
        val r2 = solve("x^2 - 5x + 6 = 0")
        assertEquals(listOf(2.0, 3.0), reals(r2))
    }

    @Test fun quadraticComplex() {
        val r = solve("x^2 + 2x + 5 = 0")
        assertEquals(SolveKind.NO_REAL_SOLUTION, r.kind)
        assertEquals(2, r.solutions.size)
        assertEquals(-1.0, r.solutions[0].value.re, 1e-14)
        assertEquals(2.0, abs(r.solutions[0].value.im), 1e-14)
    }

    @Test fun doubleRoot() {
        val r = solve("x^2 - 6x + 9 = 0")
        assertEquals(1, r.solutions.size)
        assertEquals(3.0, r.solutions[0].value.re, 0.0)
        assertEquals(2, r.solutions[0].multiplicity)
    }

    @Test fun cubicRationalRoots() {
        val r = solve("x^3 - 6x^2 + 11x - 6 = 0")
        assertEquals(listOf(1.0, 2.0, 3.0), reals(r))
        assertTrue(r.solutions.all { it.exactness == Exactness.EXACT })
    }

    @Test fun quinticNumeric() {
        val r = solve("x^5 - x - 1 = 0")
        val rr = reals(r)
        assertEquals(1, rr.size)
        assertEquals(1.1673039782614187, rr[0], 1e-12)
        assertEquals(5, r.solutions.size)
    }

    @Test fun rationalEquationExcludesPole() {
        val r = solve("(x^2 - 1)/(x - 1) = 0")
        assertEquals(listOf(-1.0), reals(r))
        assertTrue(r.rejected.any { it.reason == StepKind.REJECT_DENOMINATOR_ZERO })
    }

    @Test fun sqrtEquationExtraneous() {
        // √(x+2) = x has the extraneous root x = −1 after squaring
        val r = solve("sqrt(x+2) = x")
        assertEquals(listOf(2.0), reals(r))
    }

    @Test fun noSolutionAndIdentity() {
        assertEquals(SolveKind.NO_SOLUTION, solve("x + 1 = x + 2").kind)
        assertEquals(SolveKind.IDENTITY, solve("2(x+1) = 2x + 2").kind)
        assertEquals(SolveKind.NO_SOLUTION, solve("sqrt(x) = -2").kind)
        assertEquals(SolveKind.NO_SOLUTION, solve("e^x = -1").kind)
    }

    @Test fun exponentialAndLog() {
        assertEquals(3.0, reals(solve("2^x = 8"))[0], 1e-14)
        assertEquals(exp(2.0), reals(solve("ln(x) = 2"))[0], 1e-12)
        assertEquals(100.0, reals(solve("log(x) = 2"))[0], 1e-12)
    }

    @Test fun trigPeriodic() {
        val r = solve("sin(x) = 1/2")
        val v = reals(r)
        assertTrue(v.any { abs(it - PI / 6) < 1e-12 })
        assertTrue(v.any { abs(it - 5 * PI / 6) < 1e-12 })
        assertTrue(r.steps.any { it.kind == StepKind.PERIODIC_SOLUTIONS })
        val d = reals(solve("sin(x) = 1/2", angle = AngleMode.DEG))
        assertTrue(d.any { abs(it - 30) < 1e-9 } && d.any { abs(it - 150) < 1e-9 })
        assertEquals(SolveKind.NO_SOLUTION, solve("sin(x) = 2").kind)
    }

    @Test fun transcendentalNumeric() {
        val r = solve("cos(x) = x")
        val v = reals(r)
        assertEquals(1, v.size)
        assertEquals(0.7390851332151607, v[0], 1e-12)
        assertEquals(Exactness.APPROXIMATE, r.solutions[0].exactness)
    }

    @Test fun symbolicParameters() {
        val r = solve("a*x + b = c", "x")
        assertEquals(1, r.solutions.size)
        val e = r.solutions[0].exact!!
        assertEquals(2.0, Evaluator.eval(e, EvalContext(vars = mapOf("a" to 2.0, "b" to 1.0, "c" to 5.0))), 1e-14)
        val q = solve("F = m*a", "a")
        assertEquals(5.0, Evaluator.eval(q.solutions[0].exact!!, EvalContext(vars = mapOf("F" to 50.0, "m" to 10.0))), 1e-14)
    }

    @Test fun absoluteValue() {
        assertEquals(listOf(-1.0, 5.0), reals(solve("|x - 2| = 3")))
    }

    @Test fun invalidInputs() {
        try { solve("2x + = 3"); fail() } catch (e: MathException) { assertTrue(e.code in setOf(ErrorCode.SYNTAX, ErrorCode.UNEXPECTED_TOKEN)) }
        try { solve("(x+1 = 2"); fail() } catch (e: MathException) { assertEquals(ErrorCode.UNBALANCED_PARENS, e.code) }
        try { solve("a + b = 2"); fail() } catch (e: MathException) { assertEquals(ErrorCode.TOO_MANY_VARIABLES, e.code) }
    }
}

class CalculusTest {
    private fun p(s: String) = Parser.parseExpr(s)
    private fun d(s: String) = Derivative.derive(p(s), "x")
    private fun at(e: Expr, x: Double) = Evaluator.eval(e, EvalContext(vars = mapOf("x" to x)))

    @Test fun derivatives() {
        assertEquals("3*x^2", Printer.plain(d("x^3")))
        assertEquals("cos(x)", Printer.plain(d("sin(x)")))
        assertEquals(2 * cos(2.0 * 0.7), at(d("sin(2x)"), 0.7), 1e-14)
        assertEquals(exp(0.5) * (1 + 0.5), at(d("x*e^x"), 0.5), 1e-13)
        assertEquals(1 / 0.3, at(d("ln(x)"), 0.3), 1e-12)
        // x^x' = x^x (ln x + 1)
        assertEquals(2.0.pow(2.0) * (ln(2.0) + 1), at(d("x^x"), 2.0), 1e-12)
        assertEquals(1 / (1 + 0.25), at(d("atan(x)"), 0.5), 1e-14)
        // numeric cross-check against central difference for a complicated function
        val f = p("sqrt(1+x^2)*sin(x)/(2+cos(x))")
        val df = Derivative.derive(f, "x")
        val h = 1e-6
        val num = (at(f, 1.1 + h) - at(f, 1.1 - h)) / (2 * h)
        assertEquals(num, at(df, 1.1), 1e-8)
    }

    @Test fun indefiniteIntegrals() {
        for (s in listOf("x^2", "3x^2 + 2x + 1", "sin(x)", "cos(3x+1)", "e^(2x)", "1/x", "1/(2x+1)", "x*e^x", "x^2*sin(x)", "ln(x)", "1/(1+x^2)", "x*ln(x)", "tan(x)", "1/sqrt(1-x^2)", "sqrt(x)")) {
            val F = SymbolicIntegrator.antiderivative(p(s), "x")
            assertNotNull("no antiderivative for $s", F)
        }
        assertNull(SymbolicIntegrator.antiderivative(p("e^(x^2)"), "x"))
    }

    @Test fun definiteIntegrals() {
        val r1 = Integrals.definite(p("x^2"), "x", p("0"), p("1"))
        assertEquals(Exactness.EXACT, r1.exactness); assertEquals("1/3", Printer.plain(r1.exactValue!!))
        val r2 = Integrals.definite(p("sin(x)"), "x", p("0"), p("pi"))
        assertEquals(2.0, r2.value!!, 1e-12); assertEquals(Exactness.EXACT, r2.exactness)
        val r3 = Integrals.definite(p("e^(-x^2)"), "x", p("-inf"), p("inf"))
        assertEquals(sqrt(PI), r3.value!!, 1e-9); assertEquals(Exactness.APPROXIMATE, r3.exactness)
        val r4 = Integrals.definite(p("1/x"), "x", p("1"), p("e"))
        assertEquals(1.0, r4.value!!, 1e-12)
        val r5 = Integrals.definite(p("1/x^2"), "x", p("-1"), p("1"))
        assertTrue("1/x² over [-1,1] must be flagged divergent", r5.divergent)
    }

    @Test fun limits() {
        val l1 = Limits.limit(p("sin(x)/x"), "x", p("0"))
        assertEquals(1.0, l1.value!!, 1e-12); assertEquals(Exactness.EXACT, l1.exactness)
        assertEquals(2.0, Limits.limit(p("(x^2-1)/(x-1)"), "x", p("1")).value!!, 1e-12)
        assertEquals(E, Limits.limit(p("(1+1/x)^x"), "x", p("inf")).value!!, 1e-4)
        assertNull(Limits.limit(p("1/x"), "x", p("0")).value)
        assertEquals(Double.POSITIVE_INFINITY, Limits.limit(p("1/x"), "x", p("0"), LimitSide.RIGHT).value!!, 0.0)
        assertEquals(0.5, Limits.limit(p("(1-cos(x))/x^2"), "x", p("0")).value!!, 1e-10)
        assertEquals(3.0, Limits.limit(p("(3x^2+1)/(x^2-5)"), "x", p("inf")).value!!, 1e-6)
    }

    @Test fun odes() {
        val r = OdeSolver.solve(p("y"), 1, 0.0, doubleArrayOf(1.0), 1.0, 10)
        assertEquals(E, r.ys.last()[0], 1e-8)
        val s = OdeSolver.solve(p("-y"), 2, 0.0, doubleArrayOf(0.0, 1.0), PI / 2, 20)
        assertEquals(1.0, s.ys.last()[0], 1e-8)
        val rk = OdeSolver.solve(p("x + y"), 1, 0.0, doubleArrayOf(1.0), 1.0, 100, adaptive = false)
        assertEquals(2 * E - 2, rk.ys.last()[0], 1e-8) // y = 2eˣ − x − 1
        val (sol, _) = OdeSolver.secondOrderHomogeneous(1.0, 0.0, 4.0)
        assertTrue(sol.contains("cos(2x)"))
    }
}

class LinearAlgebraTest {
    private fun r(vararg rows: LongArray) = RMatrix.of(rows.map { row -> row.map { Rational.of(it) } })

    @Test fun determinantInverse() {
        val m = r(longArrayOf(2, 1, 1), longArrayOf(1, 3, 2), longArrayOf(1, 0, 0))
        assertEquals(Rational.of(-1), m.determinant())
        val inv = m.inverse()
        assertEquals(RMatrix.identity(3).a.map { it.toList() }, (m * inv).a.map { it.toList() })
        try { r(longArrayOf(1, 2), longArrayOf(2, 4)).inverse(); fail() } catch (e: MathException) { assertEquals(ErrorCode.SINGULAR_MATRIX, e.code) }
        assertEquals(1, r(longArrayOf(1, 2), longArrayOf(2, 4)).rank())
    }

    @Test fun eigen() {
        val m = r(longArrayOf(2, 0), longArrayOf(0, 3))
        val cp = m.characteristicPolynomial()
        assertEquals(listOf(Rational.of(6), Rational.of(-5), Rational.ONE), cp.coef)
        val ev = r(longArrayOf(4, 1), longArrayOf(2, 3)).toDouble().eigenvalues().map { it.re }.sorted()
        assertEquals(2.0, ev[0], 1e-10); assertEquals(5.0, ev[1], 1e-10)
    }

    @Test fun systems() {
        val s = Systems.solveText(listOf("x + y = 3", "x - y = 1"))
        assertEquals(SystemKind.UNIQUE, s.kind); assertEquals("2", s.solutions[0]["x"]); assertEquals("1", s.solutions[0]["y"])
        val t = Systems.solveText(listOf("x + y + z = 6", "2y + 5z = -4", "2x + 5y - z = 27"))
        assertEquals(mapOf("x" to "5", "y" to "3", "z" to "-2"), t.solutions[0].mapValues { it.value.replace("−", "-") })
        assertEquals(SystemKind.NONE, Systems.solveText(listOf("x + y = 1", "x + y = 2")).kind)
        assertEquals(SystemKind.INFINITE, Systems.solveText(listOf("x + y = 1", "2x + 2y = 2")).kind)
        val nl = Systems.solveText(listOf("x^2 + y^2 = 25", "y = x + 1"))
        assertEquals(SystemKind.NUMERIC, nl.kind); assertEquals(2, nl.numeric.size)
        assertEquals(-4.0, nl.numeric[0]["x"]!!, 1e-9); assertEquals(3.0, nl.numeric[1]["x"]!!, 1e-9)
    }

    @Test fun vectors() {
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 1.0), Vectors.cross(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, 1.0, 0.0)), 0.0)
        assertEquals(PI / 2, Vectors.angle(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 2.0)), 1e-15)
    }
}

class InequalityTest {
    @Test fun quadratic() {
        assertEquals("(−2, 2)", InequalitySolver.solveText("x^2 - 4 < 0").format())
        assertEquals("(−∞, −2] ∪ [2, ∞)", InequalitySolver.solveText("x^2 >= 4").format())
        assertEquals("(−∞, −2) ∪ [1, ∞)", InequalitySolver.solveText("(x-1)/(x+2) >= 0").format())
        assertEquals("{0}", InequalitySolver.solveText("x^2 <= 0").format())
        assertEquals("∅", InequalitySolver.solveText("x^2 < -1").format())
        assertEquals("(4, ∞)", InequalitySolver.solveText("2x - 3 > 5").format())
    }
    @Test fun transcendental() {
        val r = InequalitySolver.solveText("sqrt(x) > 2")
        assertEquals(1, r.intervals.size)
        assertEquals(4.0, r.intervals[0].lo!!.value, 1e-9)
        assertNull(r.intervals[0].hi)
    }
}
