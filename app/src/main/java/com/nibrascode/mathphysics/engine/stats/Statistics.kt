package com.nibrascode.mathphysics.engine.stats

import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.core.MathException
import com.nibrascode.mathphysics.engine.core.SpecialFunctions
import kotlin.math.*

data class Summary(
    val n: Int, val sum: Double, val mean: Double, val median: Double, val modes: List<Double>,
    val min: Double, val max: Double, val range: Double, val q1: Double, val q3: Double, val iqr: Double,
    val varPop: Double, val varSample: Double?, val sdPop: Double, val sdSample: Double?,
    val geometricMean: Double?, val harmonicMean: Double?, val skewness: Double?
)

data class Regression(val slope: Double, val intercept: Double, val r: Double, val r2: Double, val n: Int)

object Statistics {
    fun parse(text: String): DoubleArray {
        val parts = text.split(Regex("[\\s,;]+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) throw MathException(ErrorCode.EMPTY_INPUT)
        return parts.map { it.toDoubleOrNull() ?: throw MathException(ErrorCode.NOT_A_NUMBER, it) }.toDoubleArray()
    }

    /** Quantile with linear interpolation between order statistics (method 7, as in R/Excel). */
    fun quantile(sorted: DoubleArray, p: Double): Double {
        if (sorted.size == 1) return sorted[0]
        val h = (sorted.size - 1) * p
        val lo = floor(h).toInt(); val hi = ceil(h).toInt()
        return sorted[lo] + (h - lo) * (sorted[hi] - sorted[lo])
    }

    fun summary(data: DoubleArray): Summary {
        val n = data.size
        if (n == 0) throw MathException(ErrorCode.EMPTY_INPUT)
        val s = data.sorted().toDoubleArray()
        // Kahan summation
        var sum = 0.0; var comp = 0.0
        for (v in data) { val y = v - comp; val t = sum + y; comp = (t - sum) - y; sum = t }
        val mean = sum / n
        var m2 = 0.0; var m3 = 0.0
        for (v in data) { val d = v - mean; m2 += d * d; m3 += d * d * d }
        val varPop = m2 / n
        val varS = if (n > 1) m2 / (n - 1) else null
        val counts = data.groupBy { it }.mapValues { it.value.size }
        val maxC = counts.values.maxOrNull() ?: 0
        val modes = if (maxC <= 1) emptyList() else counts.filter { it.value == maxC }.keys.sorted()
        val q1 = quantile(s, 0.25); val q3 = quantile(s, 0.75)
        val geo = if (data.all { it > 0 }) exp(data.sumOf { ln(it) } / n) else null
        val har = if (data.all { it != 0.0 }) n / data.sumOf { 1 / it } else null
        val skew = if (n > 2 && varPop > 0) (m3 / n) / varPop.pow(1.5) else null
        return Summary(n, sum, mean, quantile(s, 0.5), modes, s.first(), s.last(), s.last() - s.first(), q1, q3, q3 - q1,
            varPop, varS, sqrt(varPop), varS?.let { sqrt(it) }, geo, har, skew)
    }

    fun linearRegression(x: DoubleArray, y: DoubleArray): Regression {
        if (x.size != y.size || x.size < 2) throw MathException(ErrorCode.INVALID_INPUT)
        val n = x.size
        val mx = x.average(); val my = y.average()
        var sxy = 0.0; var sxx = 0.0; var syy = 0.0
        for (i in 0 until n) { val dx = x[i] - mx; val dy = y[i] - my; sxy += dx * dy; sxx += dx * dx; syy += dy * dy }
        if (sxx == 0.0) throw MathException(ErrorCode.DIVISION_BY_ZERO)
        val slope = sxy / sxx
        val r = if (syy == 0.0) 1.0 else sxy / sqrt(sxx * syy)
        return Regression(slope, my - slope * mx, r, r * r, n)
    }
}

object Distributions {
    fun normalPdf(x: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        requirePositive(sigma)
        val z = (x - mu) / sigma
        return exp(-z * z / 2) / (sigma * sqrt(2 * PI))
    }

    fun normalCdf(x: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        requirePositive(sigma)
        val z = (x - mu) / (sigma * sqrt(2.0))
        return if (z < 0) 0.5 * SpecialFunctions.erfc(-z) else 0.5 * (1 + SpecialFunctions.erf(z))
    }

    /** Inverse standard normal CDF: Acklam's rational approximation refined by one Halley step. */
    fun normalInv(p: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        if (p <= 0 || p >= 1) throw MathException(ErrorCode.DOMAIN, "p")
        val a = doubleArrayOf(-3.969683028665376e+01, 2.209460984245205e+02, -2.759285104469687e+02, 1.383577518672690e+02, -3.066479806614716e+01, 2.506628277459239e+00)
        val b = doubleArrayOf(-5.447609879822406e+01, 1.615858368580409e+02, -1.556989798598866e+02, 6.680131188771972e+01, -1.328068155288572e+01)
        val c = doubleArrayOf(-7.784894002430293e-03, -3.223964580411365e-01, -2.400758277161838e+00, -2.549732539343734e+00, 4.374664141464968e+00, 2.938163982698783e+00)
        val d = doubleArrayOf(7.784695709041462e-03, 3.224671290700398e-01, 2.445134137142996e+00, 3.754408661907416e+00)
        val pl = 0.02425
        var x = when {
            p < pl -> { val q = sqrt(-2 * ln(p)); (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1) }
            p > 1 - pl -> { val q = sqrt(-2 * ln(1 - p)); -(((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1) }
            else -> { val q = p - 0.5; val r = q * q; (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q / (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1) }
        }
        val e = normalCdf(x) - p
        val u = e * sqrt(2 * PI) * exp(x * x / 2)
        x -= u / (1 + x * u / 2)
        return mu + sigma * x
    }

    fun binomialPmf(k: Int, n: Int, p: Double): Double {
        if (n < 0 || k < 0 || k > n || p < 0 || p > 1) throw MathException(ErrorCode.DOMAIN)
        if (p == 0.0) return if (k == 0) 1.0 else 0.0
        if (p == 1.0) return if (k == n) 1.0 else 0.0
        val lnC = SpecialFunctions.lnGamma(n + 1.0) - SpecialFunctions.lnGamma(k + 1.0) - SpecialFunctions.lnGamma(n - k + 1.0)
        return exp(lnC + k * ln(p) + (n - k) * ln(1 - p))
    }

    fun binomialCdf(k: Int, n: Int, p: Double): Double = (0..min(k, n)).sumOf { binomialPmf(it, n, p) }.coerceAtMost(1.0)

    fun poissonPmf(k: Int, lambda: Double): Double {
        if (k < 0 || lambda <= 0) throw MathException(ErrorCode.DOMAIN)
        return exp(k * ln(lambda) - lambda - SpecialFunctions.lnGamma(k + 1.0))
    }

    fun poissonCdf(k: Int, lambda: Double): Double = (0..k).sumOf { poissonPmf(it, lambda) }.coerceAtMost(1.0)

    fun geometricPmf(k: Int, p: Double): Double { if (k < 1 || p <= 0 || p > 1) throw MathException(ErrorCode.DOMAIN); return (1 - p).pow(k - 1) * p }

    fun exponentialCdf(x: Double, lambda: Double): Double { requirePositive(lambda); return if (x < 0) 0.0 else 1 - exp(-lambda * x) }

    fun uniformCdf(x: Double, a: Double, b: Double): Double { if (b <= a) throw MathException(ErrorCode.DOMAIN); return ((x - a) / (b - a)).coerceIn(0.0, 1.0) }

    /** Student t CDF with ν degrees of freedom. */
    fun studentTCdf(t: Double, nu: Double): Double {
        requirePositive(nu)
        val x = nu / (nu + t * t)
        val ib = SpecialFunctions.betaI(nu / 2, 0.5, x)
        return if (t >= 0) 1 - 0.5 * ib else 0.5 * ib
    }

    fun chiSquareCdf(x: Double, k: Double): Double { requirePositive(k); return if (x <= 0) 0.0 else SpecialFunctions.gammaP(k / 2, x / 2) }

    private fun requirePositive(v: Double) { if (!(v > 0)) throw MathException(ErrorCode.DOMAIN) }
}
