package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import org.junit.Assert.*
import org.junit.Test

class ParserTest {
    private fun ev(s: String, mode: AngleMode = AngleMode.RAD) = Evaluator.eval(Parser.parseExpr(s), EvalContext(mode))
    private fun simp(s: String) = Printer.plain(Simplifier.simplify(Parser.parseExpr(s)))

    @Test fun precedence() {
        assertEquals(14.0, ev("2+3*4"), 0.0)
        assertEquals(-4.0, ev("-2^2"), 0.0)
        assertEquals(512.0, ev("2^3^2"), 0.0)
        assertEquals(0.125, ev("2^-3"), 0.0)
        assertEquals(6.0, ev("2(3)"), 0.0)
        assertEquals(720.0, ev("3!!"), 0.0)
        assertEquals(0.5, ev("50%"), 0.0)
        assertEquals(1.5e-3, ev("1.5e-3"), 0.0)
        assertEquals(5.0, ev("|3-8|"), 0.0)
        assertEquals(2 * Math.PI, ev("2pi"), 1e-15)
        assertEquals(-2.0, ev("cbrt(-8)"), 1e-15)
        assertEquals(-2.0, ev("(-8)^(1/3)"), 1e-15)
        assertEquals(3.0, ev("log(2, 8)"), 1e-15)
        assertEquals(2.0, ev("√4"), 0.0)
        assertEquals(9.0, ev("3²"), 0.0)
        assertEquals(6.0, ev("2×3"), 0.0)
    }

    @Test fun trigModes() {
        assertEquals(0.0, ev("sin(180)", AngleMode.DEG), 0.0)
        assertEquals(0.5, ev("sin(30)", AngleMode.DEG), 0.0)
        assertEquals(0.0, ev("sin(pi)"), 0.0)
        assertEquals(0.0, ev("cos(pi/2)"), 0.0)
        assertEquals(1.0, ev("sin(pi/2)^2+cos(pi/2)^2"), 1e-15)
        assertEquals(1e-16, ev("sin(1e-16)"), 1e-30)
        assertEquals(45.0, ev("atan(1)", AngleMode.DEG), 1e-12)
    }

    @Test fun simplification() {
        assertEquals("2*x", simp("x+x"))
        assertEquals("x^2", simp("x*x"))
        assertEquals("2*sqrt(2)", simp("sqrt(8)"))
        assertEquals("3*sqrt(2)", simp("sqrt(8)+sqrt(2)"))
        assertEquals("1/2", simp("sin(pi/6)"))
        assertEquals("sqrt(6)", simp("sqrt(2)*sqrt(3)"))
        assertEquals("0", simp("x-x"))
    }
}
