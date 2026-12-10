package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.ocr.OcrMath
import com.nibrascode.mathphysics.engine.ocr.OcrMath.Kind
import org.junit.Assert.*
import org.junit.Test

class OcrMathTest {
    private fun n(s: String) = OcrMath.normalizeLine(s)

    @Test fun normalizesOperatorsAndSuperscripts() {
        assertEquals("x^2 - 5x + 6 = 0", n("x² − 5x + 6 = 0"))
        assertEquals("2^10 * 3", n("2¹⁰ × 3"))
        assertEquals("x^(-1) + y^3", n("x⁻¹ + y³"))
        assertEquals("a1 + a2 = 7", n("a₁ + a₂ = 7"))
        assertEquals("sqrt(16) + sqrt(x+1)", n("√16 + √(x+1)"))
        assertEquals("12 / 4 = 3", n("12 ÷ 4 = 3"))
        assertEquals("6/3", n("6 : 3"))
        assertEquals("3 * 4", n("3 x 4"))
        assertEquals("(1/2)x = 4", n("½x = 4"))
        assertEquals("(x+1)(x-1)", n("[x+1]{x–1}"))
    }

    @Test fun fixesDigitLetterConfusions() {
        assertEquals("105 + 20 = 125", n("1O5 + 2O = 125"))
        assertEquals("x = 11", n("x = l1"))
        assertEquals("2.5x = 10", n("2,5x = 1O"))
        // a real variable o or l is left alone when not between digits
        assertEquals("l + o = 3", n("l + o = 3"))
    }

    @Test fun stripsLabelsAndPunctuation() {
        assertEquals("2x + 3 = 7", n("1) 2x + 3 = 7."))
        assertEquals("x^2 = 9", n("Solve: x² = 9"))
        assertEquals("x - 4 = 0", n("b) x − 4 = 0"))
        assertEquals("1.5x = 3", n("1.5x = 3"))
    }

    @Test fun classifiesAndPicksBestLine() {
        assertEquals(Kind.EQUATION, OcrMath.classify("2x + 1 = 5"))
        assertEquals(Kind.EXPRESSION, OcrMath.classify("3*(4+5)"))
        assertEquals(Kind.OTHER, OcrMath.classify("Homework"))
        val a = OcrMath.analyze("Exercise 4\nSolve the equation\n3x − 7 = 11\npage 12")
        assertEquals("3x - 7 = 11", a.lines[a.best].text)
        assertTrue(a.system.isEmpty())
    }

    @Test fun detectsSystems() {
        val a = OcrMath.analyze("2x + 3y = 7\nx − y = 1")
        assertEquals(listOf("2x + 3y = 7", "x - y = 1"), a.system)
        // the same variable twice is not a system
        assertTrue(OcrMath.analyze("x + 1 = 2\n2x = 4").system.isEmpty())
        // nothing usable
        assertEquals(-1, OcrMath.analyze("Hello world").best)
    }
}
