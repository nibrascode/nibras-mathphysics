package com.nibrascode.mathphysics.engine.core

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/** Exact rational number p/q with q > 0 and gcd(p, q) = 1. */
class Rational private constructor(val num: BigInteger, val den: BigInteger) : Comparable<Rational> {

    companion object {
        val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = Rational(BigInteger.ONE, BigInteger.ONE)
        val TWO = Rational(BigInteger.TWO, BigInteger.ONE)
        val HALF = Rational(BigInteger.ONE, BigInteger.TWO)
        val MINUS_ONE = Rational(BigInteger.ONE.negate(), BigInteger.ONE)
        /** Guard against pathological growth of exact arithmetic. */
        const val MAX_BITS = 4096

        fun of(n: Long, d: Long = 1): Rational = of(BigInteger.valueOf(n), BigInteger.valueOf(d))

        fun of(n: BigInteger, d: BigInteger = BigInteger.ONE): Rational {
            if (d.signum() == 0) throw MathException(ErrorCode.DIVISION_BY_ZERO)
            var nn = n; var dd = d
            if (dd.signum() < 0) { nn = nn.negate(); dd = dd.negate() }
            val g = nn.gcd(dd)
            if (g != BigInteger.ONE && g.signum() != 0) { nn = nn.divide(g); dd = dd.divide(g) }
            if (nn.signum() == 0) dd = BigInteger.ONE
            if (nn.bitLength() > MAX_BITS || dd.bitLength() > MAX_BITS) throw MathException(ErrorCode.NUMBER_TOO_LARGE)
            return Rational(nn, dd)
        }

        /** Parses a decimal literal like "12.5", "1e-3", "3.2E+5" exactly. */
        fun parseDecimal(text: String): Rational {
            val bd = BigDecimal(text)
            return of(bd)
        }

        fun of(bd: BigDecimal): Rational {
            val s = bd.stripTrailingZeros()
            return if (s.scale() <= 0) of(s.toBigIntegerExact(), BigInteger.ONE)
            else of(s.unscaledValue(), BigInteger.TEN.pow(s.scale()))
        }

        /** Converts a finite double to the nearest "nice" rational (exact binary value is avoided). */
        fun fromDouble(d: Double): Rational? {
            if (!d.isFinite()) return null
            return of(BigDecimal(d.toString()))
        }

        /** Best rational approximation with denominator <= maxDen (continued fractions). */
        fun approximate(x: Double, maxDen: Long = 1_000_000, tol: Double = 1e-12): Rational? {
            if (!x.isFinite()) return null
            var h0 = 0L; var h1 = 1L; var k0 = 1L; var k1 = 0L
            var v = x
            repeat(64) {
                val a = Math.floor(v)
                if (Math.abs(a) > 1e15) return null
                val al = a.toLong()
                val h2 = al * h1 + h0; val k2 = al * k1 + k0
                if (k2 > maxDen || k2 <= 0) return null
                h0 = h1; h1 = h2; k0 = k1; k1 = k2
                val approx = h1.toDouble() / k1.toDouble()
                if (Math.abs(approx - x) <= tol * Math.max(1.0, Math.abs(x))) return of(h1, k1)
                val frac = v - a
                if (frac == 0.0) return of(h1, k1)
                v = 1.0 / frac
            }
            return null
        }
    }

    val isInteger get() = den == BigInteger.ONE
    val isZero get() = num.signum() == 0
    val isOne get() = num == BigInteger.ONE && den == BigInteger.ONE
    val signum get() = num.signum()

    operator fun plus(o: Rational) = of(num * o.den + o.num * den, den * o.den)
    operator fun minus(o: Rational) = of(num * o.den - o.num * den, den * o.den)
    operator fun times(o: Rational) = of(num * o.num, den * o.den)
    operator fun div(o: Rational): Rational {
        if (o.isZero) throw MathException(ErrorCode.DIVISION_BY_ZERO)
        return of(num * o.den, den * o.num)
    }
    operator fun unaryMinus() = Rational(num.negate(), den)
    fun abs() = if (num.signum() < 0) -this else this
    fun inverse() = ONE / this

    fun pow(e: Int): Rational {
        if (e == 0) return ONE
        if (Math.abs(e) > 100_000) throw MathException(ErrorCode.NUMBER_TOO_LARGE)
        val estBits = Math.max(num.bitLength(), den.bitLength()).toLong() * Math.abs(e)
        if (estBits > MAX_BITS) throw MathException(ErrorCode.NUMBER_TOO_LARGE)
        return if (e > 0) of(num.pow(e), den.pow(e)) else {
            if (isZero) throw MathException(ErrorCode.DIVISION_BY_ZERO)
            of(den.pow(-e), num.pow(-e))
        }
    }

    /** Exact k-th root if it exists (e.g. 8/27 -> 2/3 for k = 3), else null. */
    fun root(k: Int): Rational? {
        if (k <= 0) return null
        if (num.signum() < 0 && k % 2 == 0) return null
        val n = iroot(num.abs(), k) ?: return null
        val d = iroot(den, k) ?: return null
        return of(if (num.signum() < 0) n.negate() else n, d)
    }

    fun toDouble(): Double {
        val nd = num.toDouble(); val dd = den.toDouble()
        if (nd.isFinite() && dd.isFinite() && nd != 0.0 && dd != 0.0) return nd / dd
        return BigDecimal(num).divide(BigDecimal(den), MathContext.DECIMAL64).toDouble()
    }

    fun toBigDecimal(mc: MathContext = MathContext.DECIMAL128): BigDecimal =
        BigDecimal(num).divide(BigDecimal(den), mc)

    fun floor(): BigInteger {
        val qr = num.divideAndRemainder(den)
        return if (qr[1].signum() < 0) qr[0] - BigInteger.ONE else qr[0]
    }

    override fun compareTo(other: Rational): Int = (num * other.den).compareTo(other.num * den)
    override fun equals(other: Any?) = other is Rational && other.num == num && other.den == den
    override fun hashCode() = num.hashCode() * 31 + den.hashCode()
    override fun toString() = if (isInteger) num.toString() else "$num/$den"

    /** Mixed number such as "2 1/3" (or "-2 1/3"). */
    fun toMixedString(): String {
        if (isInteger || num.abs() < den) return toString()
        val whole = num.abs().divide(den)
        val rem = num.abs().mod(den)
        val sign = if (num.signum() < 0) "-" else ""
        return "$sign$whole $rem/$den"
    }

    /** True when the decimal expansion terminates (denominator only has factors 2 and 5). */
    fun hasTerminatingDecimal(): Boolean {
        var d = den
        val two = BigInteger.TWO; val five = BigInteger.valueOf(5)
        while (d.mod(two).signum() == 0) d = d.divide(two)
        while (d.mod(five).signum() == 0) d = d.divide(five)
        return d == BigInteger.ONE
    }

    fun toDecimalString(maxDigits: Int = 30): String {
        val bd = BigDecimal(num).divide(BigDecimal(den), MathContext(maxDigits, RoundingMode.HALF_EVEN))
        return bd.stripTrailingZeros().toPlainStringSafe()
    }
}

private fun BigDecimal.toPlainStringSafe(): String =
    if (Math.abs(scale()) > 40 || precision() - scale() > 40) toString() else toPlainString()

/** Integer k-th root if exact. */
fun iroot(n: BigInteger, k: Int): BigInteger? {
    if (n.signum() < 0) return null
    if (n.signum() == 0 || n == BigInteger.ONE) return n
    if (k == 1) return n
    if (k == 2) { val r = n.sqrt(); return if (r * r == n) r else null }
    // Newton on BigInteger
    var x = BigInteger.ONE.shiftLeft(n.bitLength() / k + 1)
    val kb = BigInteger.valueOf(k.toLong()); val km1 = BigInteger.valueOf(k - 1L)
    while (true) {
        val y = (km1 * x + n.divide(x.pow(k - 1))).divide(kb)
        if (y >= x) break
        x = y
    }
    return if (x.pow(k) == n) x else null
}
