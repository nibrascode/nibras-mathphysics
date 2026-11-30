package com.nibrascode.mathphysics.engine.calculus

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.symbolic.Polynomials
import com.nibrascode.mathphysics.engine.symbolic.Simplifier
import kotlin.math.*

data class OdeSolution(val xs: DoubleArray, val ys: Array<DoubleArray>, val steps: List<Step>, val method: String)

object OdeSolver {

    /**
     * Solves y⁽ⁿ⁾ = f(x, y, y', …) given as an expression in x, y, y1 (= y'), y2 (= y''), …
     * using classical RK4 with a fixed step, or adaptive Dormand–Prince 5(4).
     */
    fun solve(rhs: Expr, order: Int, x0: Double, y0: DoubleArray, xEnd: Double, steps: Int = 200, adaptive: Boolean = true, angle: AngleMode = AngleMode.RAD): OdeSolution {
        require(order in 1..4 && y0.size == order)
        val names = listOf("x", "y") + (1 until order).map { "y$it" }
        val g = Compiler.compile(Simplifier.simplify(rhs), names, angle)
        val buf = DoubleArray(order + 1)
        val f: (Double, DoubleArray) -> DoubleArray = { x, y ->
            buf[0] = x; for (i in 0 until order) buf[i + 1] = y[i]
            DoubleArray(order) { i -> if (i < order - 1) y[i + 1] else g(buf) }
        }
        return if (adaptive) dopri(f, x0, y0, xEnd, steps) else rk4(f, x0, y0, xEnd, steps)
    }

    fun rk4(f: (Double, DoubleArray) -> DoubleArray, x0: Double, y0: DoubleArray, xEnd: Double, n: Int): OdeSolution {
        val h = (xEnd - x0) / n
        val xs = DoubleArray(n + 1); val ys = Array(n + 1) { DoubleArray(y0.size) }
        xs[0] = x0; ys[0] = y0.copyOf()
        var y = y0.copyOf()
        for (i in 0 until n) {
            val x = x0 + i * h
            val k1 = f(x, y)
            val k2 = f(x + h / 2, DoubleArray(y.size) { y[it] + h / 2 * k1[it] })
            val k3 = f(x + h / 2, DoubleArray(y.size) { y[it] + h / 2 * k2[it] })
            val k4 = f(x + h, DoubleArray(y.size) { y[it] + h * k3[it] })
            y = DoubleArray(y.size) { y[it] + h / 6 * (k1[it] + 2 * k2[it] + 2 * k3[it] + k4[it]) }
            xs[i + 1] = x + h; ys[i + 1] = y.copyOf()
            if (y.any { !it.isFinite() }) return OdeSolution(xs.copyOf(i + 2), ys.copyOf(i + 2).map { it!! }.toTypedArray(), listOf(Step(StepKind.RK_STEP, "RK4, h = ${NumberFormatter.format(h, 6)}"), Step(StepKind.LIMIT_DNE)), "RK4")
        }
        return OdeSolution(xs, ys, listOf(Step(StepKind.RK_STEP, "RK4, h = ${NumberFormatter.format(h, 6)}")), "RK4")
    }

    /** Dormand–Prince 5(4) with step-size control; output resampled to [nOut] equal intervals. */
    fun dopri(f: (Double, DoubleArray) -> DoubleArray, x0: Double, y0: DoubleArray, xEnd: Double, nOut: Int, tol: Double = 1e-10): OdeSolution {
        val c = doubleArrayOf(0.0, 1.0 / 5, 3.0 / 10, 4.0 / 5, 8.0 / 9, 1.0, 1.0)
        val a = arrayOf(
            doubleArrayOf(), doubleArrayOf(1.0 / 5), doubleArrayOf(3.0 / 40, 9.0 / 40),
            doubleArrayOf(44.0 / 45, -56.0 / 15, 32.0 / 9),
            doubleArrayOf(19372.0 / 6561, -25360.0 / 2187, 64448.0 / 6561, -212.0 / 729),
            doubleArrayOf(9017.0 / 3168, -355.0 / 33, 46732.0 / 5247, 49.0 / 176, -5103.0 / 18656),
            doubleArrayOf(35.0 / 384, 0.0, 500.0 / 1113, 125.0 / 192, -2187.0 / 6784, 11.0 / 84)
        )
        val b5 = doubleArrayOf(35.0 / 384, 0.0, 500.0 / 1113, 125.0 / 192, -2187.0 / 6784, 11.0 / 84, 0.0)
        val b4 = doubleArrayOf(5179.0 / 57600, 0.0, 7571.0 / 16695, 393.0 / 640, -92097.0 / 339200, 187.0 / 2100, 1.0 / 40)
        val dir = sign(xEnd - x0)
        val outX = DoubleArray(nOut + 1) { x0 + (xEnd - x0) * it / nOut }
        val outY = Array(nOut + 1) { DoubleArray(y0.size) }
        outY[0] = y0.copyOf()
        var nextOut = 1
        var x = x0; var y = y0.copyOf()
        var h = (xEnd - x0) / 100
        var accepted = 0
        var guard = 0
        while (dir * (xEnd - x) > 1e-15 * max(1.0, abs(xEnd)) && guard++ < 200000) {
            if (dir * (x + h - xEnd) > 0) h = xEnd - x
            val k = arrayOfNulls<DoubleArray>(7)
            for (s in 0 until 7) {
                val ys = DoubleArray(y.size) { i -> var v = y[i]; for (j in 0 until s) v += h * a[s][j] * k[j]!![i]; v }
                k[s] = f(x + c[s] * h, ys)
            }
            val y5 = DoubleArray(y.size) { i -> var v = y[i]; for (s in 0 until 7) v += h * b5[s] * k[s]!![i]; v }
            val y4 = DoubleArray(y.size) { i -> var v = y[i]; for (s in 0 until 7) v += h * b4[s] * k[s]!![i]; v }
            var err = 0.0
            for (i in y.indices) { val sc = tol + tol * max(abs(y[i]), abs(y5[i])); err = max(err, abs(y5[i] - y4[i]) / sc) }
            if (!err.isFinite()) break
            if (err <= 1) {
                val xNew = x + h
                // Hermite (cubic) interpolation for output points inside the step
                val f0 = k[0]!!; val f1 = f(xNew, y5)
                while (nextOut <= nOut && dir * (outX[nextOut] - xNew) <= 1e-15 * max(1.0, abs(xNew))) {
                    val t = (outX[nextOut] - x) / h
                    val h00 = 2 * t * t * t - 3 * t * t + 1; val h10 = t * t * t - 2 * t * t + t
                    val h01 = -2 * t * t * t + 3 * t * t; val h11 = t * t * t - t * t
                    outY[nextOut] = DoubleArray(y.size) { i -> h00 * y[i] + h10 * h * f0[i] + h01 * y5[i] + h11 * h * f1[i] }
                    nextOut++
                }
                x = xNew; y = y5; accepted++
            }
            val factor = if (err == 0.0) 5.0 else min(5.0, max(0.2, 0.9 * err.pow(-0.2)))
            h *= factor
            if (abs(h) < 1e-14 * max(1.0, abs(x))) break
        }
        val n = nextOut
        val steps = listOf(Step(StepKind.RK_STEP, "Dormand–Prince 5(4), tol = 1e-10, $accepted steps"))
        return OdeSolution(outX.copyOf(n), outY.copyOf(n).map { it!! }.toTypedArray(), if (n <= nOut) steps + Step(StepKind.LIMIT_DNE) else steps, "DOPRI5")
    }

    /**
     * Closed-form general solution of a·y'' + b·y' + c·y = 0 with constant coefficients,
     * from the characteristic equation a r² + b r + c = 0.
     */
    fun secondOrderHomogeneous(a: Double, b: Double, c: Double): Pair<String, List<Step>> {
        if (a == 0.0) throw MathException(ErrorCode.INVALID_INPUT)
        val steps = ArrayList<Step>()
        steps.add(Step(StepKind.CHARACTERISTIC_EQUATION, "${f(a)}r² + ${f(b)}r + ${f(c)} = 0"))
        val d = b * b - 4 * a * c
        val sol: String
        if (abs(d) < 1e-14 * max(1.0, b * b)) {
            val r = -b / (2 * a)
            steps.add(Step(StepKind.DISCRIMINANT_ZERO, "r = ${f(r)}"))
            sol = "y = (C₁ + C₂x)·e^(${f(r)}x)"
        } else if (d > 0) {
            val r1 = (-b - sqrt(d)) / (2 * a); val r2 = (-b + sqrt(d)) / (2 * a)
            steps.add(Step(StepKind.DISCRIMINANT_POSITIVE, "r₁ = ${f(r1)}, r₂ = ${f(r2)}"))
            sol = "y = C₁·e^(${f(r1)}x) + C₂·e^(${f(r2)}x)"
        } else {
            val al = -b / (2 * a); val be = sqrt(-d) / (2 * abs(a))
            steps.add(Step(StepKind.DISCRIMINANT_NEGATIVE, "r = ${f(al)} ± ${f(be)}i"))
            sol = "y = e^(${f(al)}x)·(C₁cos(${f(be)}x) + C₂sin(${f(be)}x))"
        }
        steps.add(Step(StepKind.GENERAL_SOLUTION, sol))
        return sol to steps
    }

    private fun f(v: Double) = NumberFormatter.format(v, 8)
}
