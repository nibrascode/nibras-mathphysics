package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.core.Rational
import com.nibrascode.mathphysics.engine.linalg.LinearAlgebra
import com.nibrascode.mathphysics.engine.linalg.LinearSolution
import com.nibrascode.mathphysics.engine.linalg.Vectors
import com.nibrascode.mathphysics.engine.stats.Statistics
import com.nibrascode.mathphysics.ui.math.parseMatrix
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sqrt

class MatrixVectorStatsTest {
    private fun r(n: Long, d: Long = 1) = Rational.of(n, d)
    private fun v(vararg x: Long) = x.map { r(it) }

    @Test fun solveUniqueInfiniteNone() {
        val s = LinearAlgebra.solve(parseMatrix("2 1 -1\n-3 -1 2\n-2 1 2"), v(8, -11, -3)) as LinearSolution.Unique
        assertEquals(v(2, 3, -1), s.x)
        val frac = LinearAlgebra.solve(parseMatrix("3 2\n1 2"), v(1, 1)) as LinearSolution.Unique
        assertEquals(listOf(r(0), r(1, 2)), frac.x)
        val inf = LinearAlgebra.solve(parseMatrix("1 1\n2 2"), v(2, 4)) as LinearSolution.Infinite
        assertEquals(1, inf.basis.size)
        assertTrue(LinearAlgebra.solve(parseMatrix("1 1\n1 1"), v(1, 2)) is LinearSolution.None)
    }

    @Test fun sixBySixLimitAndOps() {
        val m6 = parseMatrix((0 until 6).joinToString("\n") { i -> (0 until 6).joinToString(" ") { j -> if (i == j) "2" else if (j == i + 1) "1" else "0" } })
        assertEquals(r(64), m6.determinant()); assertEquals(6, m6.rank())
        assertTrue((m6 * m6.inverse()).toStrings().withIndex().all { (i, row) -> row.withIndex().all { (j, x) -> x == if (i == j) "1" else "0" } })
        assertTrue(runCatching { parseMatrix((0 until 7).joinToString("\n") { "1 2" }) }.isFailure)
        assertEquals(listOf(listOf("1", "3"), listOf("2", "4")), parseMatrix("1 2\n3 4").transpose().toStrings())
        assertEquals(listOf(listOf("19", "22"), listOf("43", "50")), (parseMatrix("1 2\n3 4") * parseMatrix("5 6\n7 8")).toStrings())
        assertEquals(1, parseMatrix("1 2\n2 4").rank())
        assertEquals("1 0\n0 1", LinearAlgebra.gridText(LinearAlgebra.cells("1\n0 1", 2, 2)))
    }

    @Test fun vectors() {
        val a = doubleArrayOf(1.0, 0.0, 0.0); val b = doubleArrayOf(0.0, 1.0, 0.0)
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 1.0), Vectors.cross(a, b), 0.0)
        assertEquals(PI / 2, Vectors.angle(a, b), 1e-12)
        assertEquals(sqrt(14.0), Vectors.norm(doubleArrayOf(1.0, 2.0, 3.0)), 1e-12)
        assertArrayEquals(doubleArrayOf(1.0, 0.0, 0.0), Vectors.projection(doubleArrayOf(1.0, 5.0, 0.0), a), 1e-12)
        assertEquals(32.0, Vectors.dot(doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(4.0, 5.0, 6.0)), 0.0)
    }

    @Test fun statistics() {
        val s = Statistics.summary(Statistics.parse("2, 4, 4, 4, 5, 5, 7, 9"))
        assertEquals(5.0, s.mean, 1e-12); assertEquals(4.5, s.median, 1e-12); assertEquals(listOf(4.0), s.modes)
        assertEquals(4.0, s.varPop, 1e-12); assertEquals(2.0, s.sdPop, 1e-12)
        assertEquals(32.0 / 7, s.varSample!!, 1e-12)
        val g = Statistics.linearRegression(doubleArrayOf(1.0, 2.0, 3.0, 4.0), doubleArrayOf(3.0, 5.0, 7.0, 9.0))
        assertEquals(2.0, g.slope, 1e-12); assertEquals(1.0, g.intercept, 1e-12); assertEquals(1.0, g.r2, 1e-12)
    }
}
