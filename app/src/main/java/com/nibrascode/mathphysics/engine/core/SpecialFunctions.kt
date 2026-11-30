package com.nibrascode.mathphysics.engine.core

import java.math.BigInteger
import kotlin.math.*

object SpecialFunctions {
    private val LANCZOS = doubleArrayOf(
        0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
        -176.61502916214059, 12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6,
        1.5056327351493116e-7
    )

    fun gamma(x: Double): Double {
        if (x == floor(x) && x <= 0) return Double.NaN
        if (x == floor(x) && x in 1.0..171.0) return factorial(x.toInt() - 1)
        if (x < 0.5) return PI / (sin(PI * x) * gamma(1 - x))
        val xx = x - 1
        var a = LANCZOS[0]
        val t = xx + 7.5
        for (i in 1 until 9) a += LANCZOS[i] / (xx + i)
        return sqrt(2 * PI) * t.pow(xx + 0.5) * exp(-t) * a
    }

    fun lnGamma(x: Double): Double {
        if (x <= 0) return Double.NaN
        if (x < 0.5) return ln(PI / abs(sin(PI * x))) - lnGamma(1 - x)
        val xx = x - 1
        var a = LANCZOS[0]
        val t = xx + 7.5
        for (i in 1 until 9) a += LANCZOS[i] / (xx + i)
        return 0.5 * ln(2 * PI) + (xx + 0.5) * ln(t) - t + ln(a)
    }

    private val factCache = DoubleArray(171).also { it[0] = 1.0; for (i in 1..170) it[i] = it[i - 1] * i }
    fun factorial(n: Int): Double = if (n < 0) Double.NaN else if (n > 170) Double.POSITIVE_INFINITY else factCache[n]

    fun bigFactorial(n: Int): BigInteger {
        if (n < 0) throw MathException(ErrorCode.DOMAIN, "n!")
        if (n > 5000) throw MathException(ErrorCode.NUMBER_TOO_LARGE)
        var r = BigInteger.ONE
        for (i in 2..n) r = r.multiply(BigInteger.valueOf(i.toLong()))
        return r
    }

    /** erf with ~1e-15 relative accuracy: Taylor series for |x| < 2.5, continued fraction for erfc otherwise. */
    fun erf(x: Double): Double {
        if (x.isNaN()) return x
        if (abs(x) < 2.5) {
            var sum = x; var term = x; val x2 = x * x
            var n = 0
            while (abs(term) > 1e-17 * abs(sum)) {
                n++
                term *= -x2 / n
                sum += term / (2 * n + 1)
                if (n > 200) break
            }
            return 2 / sqrt(PI) * sum
        }
        return if (x > 0) 1 - erfc(x) else erfc(-x) - 1
    }

    fun erfc(x: Double): Double {
        if (x < 2.5) return 1 - erf(x)
        // Lentz continued fraction: erfc(x) = exp(-x²)/√π · 1/(x + 1/2/(x + 1/(x + 3/2/(x + ...))))
        val tiny = 1e-300
        var f = x; var c = x; var d = 0.0
        for (i in 1..300) {
            val a = i / 2.0
            d = x + a * d; if (abs(d) < tiny) d = tiny
            c = x + a / c; if (abs(c) < tiny) c = tiny
            d = 1 / d
            val delta = c * d
            f *= delta
            if (abs(delta - 1) < 1e-16) break
        }
        return exp(-x * x) / sqrt(PI) / f
    }

    /** Regularized lower incomplete gamma P(a, x). */
    fun gammaP(a: Double, x: Double): Double {
        if (x <= 0) return 0.0
        if (x < a + 1) {
            var sum = 1 / a; var term = sum; var n = a
            repeat(1000) { n += 1; term *= x / n; sum += term; if (abs(term) < abs(sum) * 1e-16) return@repeat }
            return sum * exp(-x + a * ln(x) - lnGamma(a))
        }
        return 1 - gammaQcf(a, x)
    }

    private fun gammaQcf(a: Double, x: Double): Double {
        val tiny = 1e-300
        var b = x + 1 - a; var c = 1 / tiny; var d = 1 / b; var h = d
        for (i in 1..1000) {
            val an = -i * (i - a); b += 2
            d = an * d + b; if (abs(d) < tiny) d = tiny
            c = b + an / c; if (abs(c) < tiny) c = tiny
            d = 1 / d
            val del = d * c; h *= del
            if (abs(del - 1) < 1e-16) break
        }
        return exp(-x + a * ln(x) - lnGamma(a)) * h
    }

    /** Regularized incomplete beta I_x(a, b). */
    fun betaI(a: Double, b: Double, x: Double): Double {
        if (x <= 0) return 0.0
        if (x >= 1) return 1.0
        val bt = exp(lnGamma(a + b) - lnGamma(a) - lnGamma(b) + a * ln(x) + b * ln(1 - x))
        return if (x < (a + 1) / (a + b + 2)) bt * betaCf(a, b, x) / a else 1 - bt * betaCf(b, a, 1 - x) / b
    }

    private fun betaCf(a: Double, b: Double, x: Double): Double {
        val tiny = 1e-300
        val qab = a + b; val qap = a + 1; val qam = a - 1
        var c = 1.0; var d = 1 - qab * x / qap
        if (abs(d) < tiny) d = tiny
        d = 1 / d; var h = d
        for (m in 1..1000) {
            val m2 = 2 * m
            var aa = m * (b - m) * x / ((qam + m2) * (a + m2))
            d = 1 + aa * d; if (abs(d) < tiny) d = tiny
            c = 1 + aa / c; if (abs(c) < tiny) c = tiny
            d = 1 / d; h *= d * c
            aa = -(a + m) * (qab + m) * x / ((a + m2) * (qap + m2))
            d = 1 + aa * d; if (abs(d) < tiny) d = tiny
            c = 1 + aa / c; if (abs(c) < tiny) c = tiny
            d = 1 / d
            val del = d * c; h *= del
            if (abs(del - 1) < 1e-16) break
        }
        return h
    }
}
