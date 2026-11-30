package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.geometry.*
import com.nibrascode.mathphysics.engine.programmer.*
import com.nibrascode.mathphysics.engine.series.Series
import com.nibrascode.mathphysics.engine.stats.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigInteger
import kotlin.math.*

class StatisticsTest {
    @Test fun summary() {
        val s = Statistics.summary(doubleArrayOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0))
        assertEquals(5.0, s.mean, 0.0); assertEquals(2.0, s.sdPop, 1e-15); assertEquals(4.5, s.median, 0.0)
        assertEquals(listOf(4.0), s.modes); assertEquals(sqrt(32.0 / 7), s.sdSample!!, 1e-15)
    }
    @Test fun distributions() {
        // reference values: scipy.stats
        assertEquals(0.9750021048517795, Distributions.normalCdf(1.96), 1e-15)
        assertEquals(1.959963984540054, Distributions.normalInv(0.975), 1e-12)
        assertEquals(2.866515718791939e-7, Distributions.normalCdf(-5.0), 1e-20)
        assertEquals(0.24609375, Distributions.binomialPmf(5, 10, 0.5), 1e-15)
        assertEquals(0.22404180765538775, Distributions.poissonPmf(2, 3.0), 1e-14)
        assertEquals(0.9726874775185085, Distributions.studentTCdf(2.0, 30.0), 1e-12) // independent Simpson integration of the t pdf
        assertEquals(0.9500000053468, Distributions.chiSquareCdf(3.841459, 1.0), 1e-12) // = erf(sqrt(x/2)) for 1 dof
        assertEquals(0.8427007929497149, SpecialFunctions.erf(1.0), 1e-15)
        assertEquals(24.0, SpecialFunctions.gamma(5.0), 1e-12)
        assertEquals(sqrt(PI), SpecialFunctions.gamma(0.5), 1e-14)
    }
    @Test fun regression() {
        val r = Statistics.linearRegression(doubleArrayOf(1.0, 2.0, 3.0, 4.0), doubleArrayOf(3.0, 5.0, 7.0, 9.0))
        assertEquals(2.0, r.slope, 1e-15); assertEquals(1.0, r.intercept, 1e-14); assertEquals(1.0, r.r, 1e-15)
    }
}

class NumberTheoryTest {
    @Test fun primes() {
        assertTrue(NumberTheory.isPrimeLong(2147483647))
        assertFalse(NumberTheory.isPrimeLong(3215031751)) // strong pseudoprime to bases 2,3,5,7
        assertEquals(listOf(BigInteger.valueOf(2) to 3, BigInteger.valueOf(3) to 2, BigInteger.valueOf(5) to 1), NumberTheory.factorize(BigInteger.valueOf(360)))
        val big = BigInteger("600851475143")
        assertEquals(BigInteger.valueOf(6857), NumberTheory.factorize(big)!!.last().first)
        assertEquals(168, NumberTheory.primesUpTo(1000).size)
        assertEquals(BigInteger.valueOf(101), NumberTheory.nextPrime(BigInteger.valueOf(97)))
    }
    @Test fun exactArithmetic() {
        assertEquals(Rational.of(1, 3), Evaluator.evalExact(Parser.parseExpr("1/6 + 1/6")))
        assertEquals(Rational.of(BigInteger("30414093201713378043612608166064768844377641568960512000000000000")), Evaluator.evalExact(Parser.parseExpr("50!")))
        assertEquals(Rational.of(252), Evaluator.evalExact(Parser.parseExpr("nCr(10,5)")))
        assertEquals(Rational.of(6), Evaluator.evalExact(Parser.parseExpr("gcd(12, 18)")))
        assertEquals(Rational.of(36), Evaluator.evalExact(Parser.parseExpr("lcm(12, 18)")))
        assertEquals(Rational.of(1, 10), Rational.parseDecimal("0.1"))
        // 0.1 + 0.2 is exactly 3/10 in exact mode
        assertEquals(Rational.of(3, 10), Evaluator.evalExact(Parser.parseExpr("0.1+0.2")))
    }
    @Test fun divisionByZero() {
        try { Evaluator.eval(Parser.parseExpr("1/0")); fail() } catch (e: MathException) { assertEquals(ErrorCode.DIVISION_BY_ZERO, e.code) }
        try { Evaluator.eval(Parser.parseExpr("ln(-1)")); fail() } catch (e: MathException) { assertEquals(ErrorCode.DOMAIN, e.code) }
        try { Evaluator.eval(Parser.parseExpr("sqrt(-4)")); fail() } catch (e: MathException) { assertEquals(ErrorCode.COMPLEX_RESULT, e.code) }
        try { Evaluator.eval(Parser.parseExpr("tan(90)"), EvalContext(AngleMode.DEG)); fail() } catch (e: MathException) { assertEquals(ErrorCode.DOMAIN, e.code) }
    }
}

class ComplexTest {
    private fun c(s: String) = Evaluator.evalComplex(Parser.parseExpr(s, ParseOptions(imaginaryUnit = true)))
    @Test fun arithmetic() {
        assertEquals(Complex(-1.0, 0.0), c("i^2"))
        assertEquals(Complex(0.0, 2.0), c("sqrt(-4)"))
        assertEquals(-1.0, c("e^(i*pi)").re, 1e-15); assertEquals(0.0, c("e^(i*pi)").im, 1e-15)
        assertEquals(Complex(11.0, -2.0), c("(3+4i)(1-2i)"))
        assertEquals(5.0, c("abs(3+4i)").re, 1e-15)
        val roots = Complex(-8.0).roots(3)
        assertTrue(roots.any { abs(it.re + 2) < 1e-12 && abs(it.im) < 1e-12 })
        assertEquals(PI / 2, c("ln(i)").im, 1e-15)
    }
}

class GeometryTest {
    @Test fun triangles() {
        val t = TriangleSolver.solve(3.0, 4.0, 5.0, null, null, null).triangles[0]
        assertEquals(PI / 2, t.gamma, 1e-14); assertEquals(6.0, t.area, 1e-12)
        // SSA ambiguous: a = 6, b = 8, α = 30° → two triangles
        val amb = TriangleSolver.solve(6.0, 8.0, null, PI / 6, null, null)
        assertEquals(2, amb.triangles.size)
        try { TriangleSolver.solve(1.0, 2.0, 5.0, null, null, null); fail() } catch (e: MathException) { assertEquals(ErrorCode.TRIANGLE_IMPOSSIBLE, e.code) }
    }
    @Test fun coordinates() {
        val l = Coordinate.lineThrough(Rational.of(0), Rational.of(1), Rational.of(2), Rational.of(5))
        assertEquals("y = 2x + 1", l.format())
        val (cx, cy, r2) = Coordinate.circleThrough(listOf(Rational.of(1) to Rational.of(0), Rational.of(-1) to Rational.of(0), Rational.of(0) to Rational.of(1)))
        assertEquals(Rational.ZERO, cx); assertEquals(Rational.ZERO, cy); assertEquals(Rational.ONE, r2)
    }
}

class SeriesTest {
    @Test fun sums() {
        assertEquals(Rational.of(5050), Series.sum(Parser.parseExpr("n"), "n", 1, 100).exact)
        assertEquals(PI * PI / 6, Series.infinite(Parser.parseExpr("1/n^2"), "n", 1).value, 1e-6)
        assertEquals(false, Series.infinite(Parser.parseExpr("1/n"), "n", 1).converges)
        assertEquals(Rational.of(2), Series.geometricInfinite(Rational.ONE, Rational.HALF))
        assertEquals(Rational.of(1023), Series.geometric(Rational.ONE, Rational.TWO, 10).second)
    }
}

class ProgrammerTest {
    @Test fun ops() {
        val c = ProgrammerCalc(Radix.HEX, WordSize.QWORD)
        assertEquals(0xFFL, c.eval("F0 | 0F"))
        assertEquals(0xF0L xor 0xFFL, c.eval("F0 ^ FF"))
        val b = ProgrammerCalc(Radix.DEC, WordSize.BYTE)
        assertEquals(-128L, b.eval("127 + 1"))
        assertEquals("80", b.format(-128, Radix.HEX))
        assertEquals("11111111", b.format(-1, Radix.BIN))
        assertEquals(16L, ProgrammerCalc().eval("1 << 4"))
        assertEquals(-1L, ProgrammerCalc().eval("~0"))
    }
}
