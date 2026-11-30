package com.nibrascode.mathphysics.engine.symbolic

import com.nibrascode.mathphysics.engine.core.*
import com.nibrascode.mathphysics.engine.core.Expr.*
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ZERO
import com.nibrascode.mathphysics.engine.core.Expr.Companion.ONE
import com.nibrascode.mathphysics.engine.core.Expr.Companion.TWO
import com.nibrascode.mathphysics.engine.core.Expr.Companion.HALF
import com.nibrascode.mathphysics.engine.core.Expr.Companion.MINUS_ONE
import com.nibrascode.mathphysics.engine.core.Expr.Companion.PI
import com.nibrascode.mathphysics.engine.core.Expr.Companion.E
import com.nibrascode.mathphysics.engine.core.Expr.Companion.num
import com.nibrascode.mathphysics.engine.core.Expr.Companion.fn
import com.nibrascode.mathphysics.engine.core.Expr.Companion.sqrt
import java.math.BigInteger

/** Polynomial with exact rational coefficients; coef[i] multiplies x^i. */
class RPoly(coefs: List<Rational>) {
    val coef: List<Rational> = coefs.dropLastWhile { it.isZero }
    val degree get() = coef.size - 1
    val isZero get() = coef.isEmpty()
    fun lead() = coef.last()
    operator fun get(i: Int) = if (i < coef.size) coef[i] else Rational.ZERO
    fun eval(x: Rational): Rational { var r = Rational.ZERO; for (i in coef.indices.reversed()) r = r * x + coef[i]; return r }
    fun evalD(x: Double): Double { var r = 0.0; for (i in coef.indices.reversed()) r = r * x + coef[i].toDouble(); return r }
    fun derivative() = RPoly(coef.mapIndexed { i, c -> c * Rational.of(i.toLong()) }.drop(1))

    /** Divides by (x - r): returns quotient (remainder assumed 0). */
    fun deflate(r: Rational): RPoly {
        val n = degree
        val q = MutableList(n) { Rational.ZERO }
        var carry = Rational.ZERO
        for (i in n downTo 1) { carry = coef[i] + carry * r; q[i - 1] = carry }
        return RPoly(q)
    }

    fun toExpr(x: String): Expr = Simplifier.sum(coef.mapIndexed { i, c -> Simplifier.prod(listOf(Num(c), Simplifier.pow(Var(x), num(i.toLong())))) })

    override fun toString() = Printer.pretty(toExpr("x"))
}

data class PolyRoot(val value: Complex, val exact: Expr?, val multiplicity: Int = 1) {
    val isReal get() = value.im == 0.0
}

object Polynomials {

    /** Extracts symbolic polynomial coefficients of [e] in [x] (index = power), or null. */
    fun coefficients(e: Expr, x: String, maxDegree: Int = 64): List<Expr>? {
        val ex = try { Simplifier.expand(e) } catch (_: MathException) { return null }
        val terms = if (ex is Sum) ex.terms else listOf(ex)
        val map = HashMap<Int, MutableList<Expr>>()
        for (t in terms) {
            val factors = if (t is Prod) t.factors else listOf(t)
            var deg = 0
            val rest = ArrayList<Expr>()
            for (f in factors) {
                when {
                    f is Var && f.name == x -> deg += 1
                    f is Pow && f.base is Var && (f.base as Var).name == x && f.exp is Num -> {
                        val r = (f.exp as Num).value
                        if (!r.isInteger || r.signum < 0 || r.num.bitLength() > 10) return null
                        deg += r.num.toInt()
                    }
                    f.contains(x) -> return null
                    else -> rest.add(f)
                }
            }
            if (deg > maxDegree) return null
            map.getOrPut(deg) { ArrayList() }.add(if (rest.isEmpty()) ONE else Simplifier.prod(rest))
        }
        val maxD = map.keys.maxOrNull() ?: 0
        return (0..maxD).map { d -> map[d]?.let { Simplifier.sum(it) } ?: ZERO }
    }

    fun rationalPoly(e: Expr, x: String): RPoly? {
        val c = coefficients(e, x) ?: return null
        return RPoly(c.map { (it as? Num)?.value ?: return null })
    }

    /** Splits a rational expression into numerator / denominator (both polynomial-friendly). */
    fun together(e: Expr, x: String): Pair<Expr, Expr> = when (e) {
        is Sum -> {
            var n: Expr = ZERO; var d: Expr = ONE
            for (t in e.terms) {
                val (tn, td) = together(t, x)
                if (td == ONE) n = Sum(listOf(n, Prod(listOf(tn, d))))
                else if (d == ONE) { n = Sum(listOf(Prod(listOf(n, td)), tn)); d = td }
                else { n = Sum(listOf(Prod(listOf(n, td)), Prod(listOf(tn, d)))); d = Prod(listOf(d, td)) }
            }
            n to d
        }
        is Prod -> {
            val ns = ArrayList<Expr>(); val ds = ArrayList<Expr>()
            for (f in e.factors) { val (fn, fd) = together(f, x); ns.add(fn); if (fd != ONE) ds.add(fd) }
            Prod(ns) to (if (ds.isEmpty()) ONE else Prod(ds))
        }
        is Pow -> {
            val ex = e.exp
            if (ex is Num && ex.value.isInteger && ex.value.signum < 0 && e.base.contains(x)) {
                val (bn, bd) = together(e.base, x)
                val k = Num(-ex.value)
                (if (bd == ONE) ONE else Pow(bd, k)) to Pow(bn, k)
            } else if (ex is Num && ex.value.isInteger && ex.value.signum > 0) {
                val (bn, bd) = together(e.base, x)
                Pow(bn, ex) to (if (bd == ONE) ONE else Pow(bd, ex))
            } else e to ONE
        }
        else -> e to ONE
    }

    /** All rational roots (exact) via the rational root theorem; returns roots and the remaining polynomial. */
    fun rationalRoots(p0: RPoly): Pair<List<Pair<Rational, Int>>, RPoly> {
        var p = p0
        val roots = ArrayList<Pair<Rational, Int>>()
        // zero roots
        var zeroMult = 0
        while (p.degree > 0 && p[0].isZero) { p = RPoly(p.coef.drop(1)); zeroMult++ }
        if (zeroMult > 0) roots.add(Rational.ZERO to zeroMult)
        if (p.degree < 1) return roots to p
        // integer coefficients
        var l = BigInteger.ONE
        for (c in p.coef) l = l.divide(l.gcd(c.den)).multiply(c.den)
        val ints = p.coef.map { (it * Rational.of(l)).num }
        val a0 = ints.first().abs(); val an = ints.last().abs()
        if (a0.bitLength() > 40 || an.bitLength() > 40) return roots to p
        val pDiv = NumberTheory.divisors(a0.toLong()); val qDiv = NumberTheory.divisors(an.toLong())
        if (pDiv.size * qDiv.size > 20000) return roots to p
        val candidates = LinkedHashSet<Rational>()
        for (pp in pDiv) for (qq in qDiv) { candidates.add(Rational.of(pp, qq)); candidates.add(Rational.of(-pp, qq)) }
        for (c in candidates.sorted()) {
            var mult = 0
            while (p.degree >= 1 && p.eval(c).isZero) { p = p.deflate(c); mult++ }
            if (mult > 0) roots.add(c to mult)
            if (p.degree < 1) break
        }
        return roots to p
    }

    /** Numerical roots of a polynomial with real coefficients (Aberth–Ehrlich + Newton polishing). */
    fun numericRoots(coef: DoubleArray): List<Complex> {
        var c = coef.toList().dropLastWhile { it == 0.0 }
        val n = c.size - 1
        if (n < 1) return emptyList()
        if (n == 1) return listOf(Complex(-c[0] / c[1]))
        val lead = c[n]
        val a = c.map { it / lead }
        fun p(z: Complex): Pair<Complex, Complex> {
            var v = Complex(a[n]); var dv = Complex.ZERO
            for (i in n - 1 downTo 0) { dv = dv * z + v; v = v * z + Complex(a[i]) }
            return v to dv
        }
        // initial guesses on a circle with Cauchy bound radius
        val radius = 1 + (0 until n).maxOf { Math.abs(a[it]) }.coerceAtMost(1e6)
        val r0 = Math.min(radius, 1e3).coerceAtLeast(0.5)
        val z = Array(n) { k -> Complex.polar(r0 * (0.5 + 0.5 * (k + 1) / n), 2 * Math.PI * k / n + 0.4) }
        for (iter in 0 until 500) {
            var maxStep = 0.0
            for (k in 0 until n) {
                val (v, dv) = p(z[k])
                if (v.abs == 0.0) continue
                val ratio = v / dv
                var sum = Complex.ZERO
                for (j in 0 until n) if (j != k) { val diff = z[k] - z[j]; if (diff.abs > 0) sum += Complex.ONE / diff }
                val w = ratio / (Complex.ONE - ratio * sum)
                if (!w.isFinite) continue
                z[k] = z[k] - w
                maxStep = Math.max(maxStep, w.abs / Math.max(1.0, z[k].abs))
            }
            if (maxStep < 1e-15) break
        }
        // polish with Newton and clean imaginary parts
        return z.map { root ->
            var r = root
            repeat(3) { val (v, dv) = p(r); if (dv.abs > 0) { val nr = r - v / dv; if (nr.isFinite) r = nr } }
            val tol = 1e-9 * Math.max(1.0, r.abs)
            if (Math.abs(r.im) < tol) {
                // verify real candidate
                Complex(r.re)
            } else r.cleaned()
        }.sortedWith(compareBy({ it.re }, { it.im }))
    }

    /** Groups near-equal numerical roots into multiplicities. */
    fun groupRoots(roots: List<Complex>, tol: Double = 1e-6): List<Pair<Complex, Int>> {
        val out = ArrayList<Pair<Complex, Int>>()
        for (r in roots) {
            val idx = out.indexOfFirst { (it.first - r).abs < tol * Math.max(1.0, r.abs) }
            if (idx >= 0) {
                val (v, m) = out[idx]
                out[idx] = Complex((v.re * m + r.re) / (m + 1), (v.im * m + r.im) / (m + 1)) to m + 1
            } else out.add(r to 1)
        }
        return out
    }

    /** Exact roots of a quadratic a x² + b x + c (a ≠ 0) as expressions; complex roots use constant i. */
    fun quadraticExact(a: Rational, b: Rational, c: Rational): Pair<Rational, List<Expr>> {
        val disc = b * b - Rational.of(4) * a * c
        val twoA = Rational.TWO * a
        val center = Num(-b / twoA)
        if (disc.isZero) return disc to listOf(center)
        val sqrtAbs = Simplifier.pow(Num(disc.abs()), HALF)
        val part = Simplifier.prod(listOf(Num(Rational.ONE / twoA.abs()), sqrtAbs))
        val imag = if (disc.signum < 0) Simplifier.prod(listOf(part, Const("i"))) else part
        val r1 = Simplifier.sum(listOf(center, Simplifier.prod(listOf(MINUS_ONE, imag))))
        val r2 = Simplifier.sum(listOf(center, imag))
        return disc to listOf(r1, r2)
    }
}
