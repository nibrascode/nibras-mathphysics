package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.ui.math.parseMatrix
import com.nibrascode.mathphysics.ui.math.parseRational
import com.nibrascode.mathphysics.ui.tools.formatBig
import com.nibrascode.mathphysics.ui.tools.normalizeOcr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class UiLogicTest {
    @Test fun ocrNormalization() {
        assertEquals("2*x^2 - 3 = 5", normalizeOcr("2×x² − 3 = 5"))
        assertEquals("sqrt(16) + sqrt(x+1)", normalizeOcr("√16 + √(x+1)"))
        assertEquals("a/b\nc", normalizeOcr("  a÷b \n\n c "))
    }

    @Test fun rationalInputs() {
        assertEquals("2/3", parseRational("2/3").toString())
        assertEquals("5/4", parseRational("1.25").toString())
        assertNull(parseRational("sqrt(2)"))
        assertNull(parseRational(""))
    }

    @Test fun matrixParsing() {
        val m = parseMatrix("1 2\n3 4")
        assertEquals("-2", m.determinant().toString())
    }

    @Test fun bigFormatting() {
        assertEquals("0.001", formatBig(BigDecimal("0.001"), 10))
        assertEquals("1.234568×10^20", formatBig(BigDecimal("123456789012345678901"), 7))
    }
}
