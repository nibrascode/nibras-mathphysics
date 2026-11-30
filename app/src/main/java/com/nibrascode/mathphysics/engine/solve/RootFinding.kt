package com.nibrascode.mathphysics.engine.solve

import kotlin.math.*

object RootFinding {

    /** Brent's method on a bracket [a, b] with f(a)·f(b) ≤ 0. */
    fun brent(f: (Double) -> Double, a0: Double, b0: Double, tol: Double = 1e-14, maxIter: Int = 200): Double? {
        var a = a0; var b = b0
        var fa = f(a); var fb = f(b)
        if (fa.isNaN() || fb.isNaN()) return null
        if (fa == 0.0) return a
        if (fb == 0.0) return b
        if (fa * fb > 0) return null
        var c = a; var fc = fa; var d = b - a; var e = d
        repeat(maxIter) {
            if (fb * fc > 0) { c = a; fc = fa; d = b - a; e = d }
            if (abs(fc) < abs(fb)) { a = b; b = c; c = a; fa = fb; fb = fc; fc = fa }
            val tol1 = 2 * 2.2e-16 * abs(b) + 0.5 * tol
            val xm = 0.5 * (c - b)
            if (abs(xm) <= tol1 || fb == 0.0) return b
            if (abs(e) >= tol1 && abs(fa) > abs(fb)) {
                val s = fb / fa
                var p: Double; var q: Double
                if (a == c) { p = 2 * xm * s; q = 1 - s } else {
                    val qq = fa / fc; val r = fb / fc
                    p = s * (2 * xm * qq * (qq - r) - (b - a) * (r - 1))
                    q = (qq - 1) * (r - 1) * (s - 1)
                }
                if (p > 0) q = -q
                p = abs(p)
                if (2 * p < min(3 * xm * q - abs(tol1 * q), abs(e * q))) { e = d; d = p / q } else { d = xm; e = d }
            } else { d = xm; e = d }
            a = b; fa = fb
            b += if (abs(d) > tol1) d else if (xm > 0) tol1 else -tol1
            fb = f(b)
            if (fb.isNaN()) return null
        }
        return b
    }

    data class Iteration(val n: Int, val x: Double, val fx: Double)

    fun newton(f: (Double) -> Double, df: (Double) -> Double, x0: Double, tol: Double = 1e-13, maxIter: Int = 60): Pair<Double?, List<Iteration>> {
        val log = ArrayList<Iteration>()
        var x = x0
        for (i in 0 until maxIter) {
            val fx = f(x); log.add(Iteration(i, x, fx))
            if (!fx.isFinite()) return null to log
            if (abs(fx) < 1e-300) return x to log
            val d = df(x)
            if (d == 0.0 || !d.isFinite()) return null to log
            val nx = x - fx / d
            if (abs(nx - x) <= tol * max(1.0, abs(nx))) { log.add(Iteration(i + 1, nx, f(nx))); return nx to log }
            x = nx
        }
        return null to log
    }

    fun bisection(f: (Double) -> Double, a0: Double, b0: Double, tol: Double = 1e-12, maxIter: Int = 200): Pair<Double?, List<Iteration>> {
        val log = ArrayList<Iteration>()
        var a = a0; var b = b0; var fa = f(a)
        if (fa * f(b) > 0) return null to log
        for (i in 0 until maxIter) {
            val m = (a + b) / 2; val fm = f(m)
            log.add(Iteration(i, m, fm))
            if (fm == 0.0 || (b - a) / 2 < tol * max(1.0, abs(m))) return m to log
            if (fa * fm < 0) b = m else { a = m; fa = fm }
        }
        return (a + b) / 2 to log
    }

    fun secant(f: (Double) -> Double, x0: Double, x1: Double, tol: Double = 1e-13, maxIter: Int = 100): Pair<Double?, List<Iteration>> {
        val log = ArrayList<Iteration>()
        var a = x0; var b = x1; var fa = f(a); var fb = f(b)
        for (i in 0 until maxIter) {
            log.add(Iteration(i, b, fb))
            if (fb == 0.0) return b to log
            val denom = fb - fa
            if (denom == 0.0 || !denom.isFinite()) return null to log
            val c = b - fb * (b - a) / denom
            if (abs(c - b) <= tol * max(1.0, abs(c))) { log.add(Iteration(i + 1, c, f(c))); return c to log }
            a = b; fa = fb; b = c; fb = f(b)
        }
        return null to log
    }

    /** Sample points dense near zero and sparse far away: x = sinh(t)·scale. */
    fun samplePoints(from: Double, to: Double, n: Int): DoubleArray {
        val ta = asinh(from); val tb = asinh(to)
        val lin = DoubleArray(n) { from + (to - from) * it / (n - 1) }
        val nonlin = DoubleArray(n) { sinh(ta + (tb - ta) * it / (n - 1)) }
        return (lin + nonlin).sorted().distinct().toDoubleArray()
    }

    data class ScanResult(val roots: List<Double>, val poles: List<Double>)

    /**
     * Finds real roots of f in [from, to] by scanning for sign changes (refined with Brent) and for
     * touching zeros (local minima of |f| refined by golden-section search). Sign changes across
     * poles/discontinuities are reported separately and are not roots.
     */
    fun scan(f: (Double) -> Double, from: Double, to: Double, n: Int = 3000): ScanResult {
        val xs = samplePoints(from, to, n)
        val ys = DoubleArray(xs.size) { f(xs[it]) }
        val roots = ArrayList<Double>(); val poles = ArrayList<Double>()
        fun addRoot(r: Double) {
            if (roots.none { abs(it - r) <= 1e-9 * max(1.0, abs(r)) }) roots.add(r)
        }
        for (i in 0 until xs.size - 1) {
            val y0 = ys[i]; val y1 = ys[i + 1]
            if (!y0.isFinite() || !y1.isFinite()) continue
            if (y0 == 0.0) { addRoot(xs[i]); continue }
            if (y0 * y1 < 0) {
                val r = brent(f, xs[i], xs[i + 1]) ?: continue
                val fr = f(r)
                val scale = max(abs(y0), abs(y1))
                if (fr.isFinite() && abs(fr) <= 1e-6 * max(1.0, scale) && abs(fr) < 1e-3) addRoot(r) else poles.add(r)
            }
        }
        if (ys.last() == 0.0) addRoot(xs.last())
        // touching roots: local minima of |f|
        for (i in 1 until xs.size - 1) {
            val a = abs(ys[i - 1]); val b = abs(ys[i]); val c = abs(ys[i + 1])
            if (!(a.isFinite() && b.isFinite() && c.isFinite())) continue
            if (b <= a && b <= c && b < 1e-2 * max(1.0, max(a, c)) && ys[i - 1] * ys[i + 1] > 0) {
                val m = goldenMin({ abs(f(it)) }, xs[i - 1], xs[i + 1])
                val fm = f(m)
                if (fm.isFinite() && abs(fm) < 1e-10 * max(1.0, max(a, c))) addRoot(m)
            }
        }
        roots.sort()
        return ScanResult(roots, poles)
    }

    fun goldenMin(f: (Double) -> Double, a0: Double, b0: Double, iters: Int = 200): Double {
        val g = (sqrt(5.0) - 1) / 2
        var a = a0; var b = b0
        var c = b - g * (b - a); var d = a + g * (b - a)
        var fc = f(c); var fd = f(d)
        repeat(iters) {
            if (abs(b - a) < 1e-15 * max(1.0, abs(a))) return (a + b) / 2
            if (fc < fd) { b = d; d = c; fd = fc; c = b - g * (b - a); fc = f(c) }
            else { a = c; c = d; fc = fd; d = a + g * (b - a); fd = f(d) }
        }
        return (a + b) / 2
    }
}
