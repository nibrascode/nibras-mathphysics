package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.calculus.GraphTools
import com.nibrascode.mathphysics.ui.graph.analyse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos

class GraphToolsTest {
    @Test fun derivativeOverlayMatchesAnalyticDerivative() {
        val d = GraphTools.derivative(GraphTools.compile("sin(x)"))
        for (x in listOf(-3.0, -0.5, 0.0, 1.0, 2.5, 40.0)) assertEquals(cos(x), d(x), 1e-7)
        val p = GraphTools.derivative(GraphTools.compile("x^3 - 2x"))
        assertEquals(3 * 4.0 - 2, p(2.0), 1e-7)
        assertNotNull(GraphTools.derivativeText("x^2"))
    }

    @Test fun definiteIntegralIsSigned() {
        assertEquals(2.0, GraphTools.integral(GraphTools.compile("sin(x)"), 0.0, PI).value, 1e-10)
        assertEquals(0.0, GraphTools.integral(GraphTools.compile("sin(x)"), -PI, PI).value, 1e-10)
        assertEquals(-8.0 / 3, GraphTools.integral(GraphTools.compile("x^2"), 2.0, 0.0).value, 1e-10)
        assertEquals(PI / 2, GraphTools.bound("pi/2"), 1e-15)
        assertTrue(GraphTools.integral(GraphTools.compile("exp(-x^2)"), -5.0, 5.0).reliable)
    }

    @Test fun unknownVariablesAreRejected() {
        assertTrue(runCatching { GraphTools.compile("x + y") }.isFailure)
        assertTrue(runCatching { GraphTools.bound("1/0") }.isFailure)
    }

    @Test fun rootsExtremaIntersections() {
        val f = GraphTools.compile("x^2 - 4"); val g = GraphTools.compile("x")
        val a = analyse(listOf(0 to f, 1 to g), -10.0, 10.0)
        val roots = a.roots.filter { it.first == 0 }.map { it.second }.sorted()
        assertEquals(listOf(-2.0, 2.0).size, roots.size); assertEquals(-2.0, roots[0], 1e-9); assertEquals(2.0, roots[1], 1e-9)
        val min = a.extrema.single { it.first == 0 }; assertEquals(0.0, min.second, 1e-4); assertTrue(min.third)
        val xs = a.intersections.map { it.second }.sorted()
        assertEquals(2, xs.size); assertEquals((1 - kotlin.math.sqrt(17.0)) / 2, xs[0], 1e-9)
    }
}
