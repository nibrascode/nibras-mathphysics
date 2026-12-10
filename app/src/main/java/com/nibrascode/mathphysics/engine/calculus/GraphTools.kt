package com.nibrascode.mathphysics.engine.calculus

import com.nibrascode.mathphysics.engine.core.AngleMode
import com.nibrascode.mathphysics.engine.core.Compiler
import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.core.EvalContext
import com.nibrascode.mathphysics.engine.core.Evaluator
import com.nibrascode.mathphysics.engine.core.MathException
import com.nibrascode.mathphysics.engine.core.Parser
import com.nibrascode.mathphysics.engine.core.Printer
import com.nibrascode.mathphysics.engine.core.variables
import com.nibrascode.mathphysics.engine.symbolic.Derivative
import kotlin.math.abs
import kotlin.math.max

/** Helpers for the function plotter: derivative overlays and shaded definite integrals. */
object GraphTools {
    /** Compiles y = f(x) typed by the user (only the variable x is allowed). */
    fun compile(text: String, angle: AngleMode = AngleMode.RAD): (Double) -> Double {
        val e = Parser.parseExpr(text)
        val extra = e.variables() - setOf("x")
        if (extra.isNotEmpty()) throw MathException(ErrorCode.UNKNOWN_VARIABLE, extra.first())
        val g = Compiler.compile(e, listOf("x"), angle)
        val buf = DoubleArray(1)
        return { x -> buf[0] = x; g(buf) }
    }

    /** Numeric derivative (5-point central difference), used for the f′ overlay on any function. */
    fun derivative(f: (Double) -> Double): (Double) -> Double = { x ->
        val h = 1e-3 * max(1.0, abs(x))
        (-f(x + 2 * h) + 8 * f(x + h) - 8 * f(x - h) + f(x - 2 * h)) / (12 * h)
    }

    /** Symbolic derivative as text when the CAS can do it (shown in the legend), else null. */
    fun derivativeText(text: String): String? = runCatching { Printer.pretty(Derivative.derive(Parser.parseExpr(text), "x")) }.getOrNull()

    /** A bound such as "0", "-pi/2" or "2e3". */
    fun bound(text: String): Double {
        val v = Evaluator.eval(Parser.parseExpr(text), EvalContext())
        if (!v.isFinite()) throw MathException(ErrorCode.INVALID_INPUT, text)
        return v
    }

    data class Area(val a: Double, val b: Double, val value: Double, val error: Double, val reliable: Boolean)

    /** Signed area ∫ₐᵇ f(x) dx (adaptive Gauss–Kronrod). */
    fun integral(f: (Double) -> Double, a: Double, b: Double): Area {
        val r = NumericIntegrator.integrate(f, a, b)
        if (!r.value.isFinite()) throw MathException(ErrorCode.DOMAIN)
        return Area(a, b, r.value, r.errorEstimate, r.converged)
    }
}
