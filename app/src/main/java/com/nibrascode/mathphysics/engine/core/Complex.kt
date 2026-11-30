package com.nibrascode.mathphysics.engine.core

import kotlin.math.*

data class Complex(val re: Double, val im: Double = 0.0) {
    companion object {
        val ZERO = Complex(0.0); val ONE = Complex(1.0); val I = Complex(0.0, 1.0)
        fun polar(r: Double, theta: Double) = Complex(r * cos(theta), r * sin(theta))
    }

    val abs: Double get() = hypot(re, im)
    val arg: Double get() = atan2(im, re)
    val isReal get() = im == 0.0
    val isFinite get() = re.isFinite() && im.isFinite()

    operator fun plus(o: Complex) = Complex(re + o.re, im + o.im)
    operator fun minus(o: Complex) = Complex(re - o.re, im - o.im)
    operator fun times(o: Complex) = Complex(re * o.re - im * o.im, re * o.im + im * o.re)
    operator fun times(k: Double) = Complex(re * k, im * k)
    operator fun unaryMinus() = Complex(-re, -im)
    operator fun div(o: Complex): Complex {
        if (o.re == 0.0 && o.im == 0.0) throw MathException(ErrorCode.DIVISION_BY_ZERO)
        // Smith's algorithm for numerical robustness
        return if (abs(o.re) >= abs(o.im)) {
            val r = o.im / o.re; val d = o.re + o.im * r
            Complex((re + im * r) / d, (im - re * r) / d)
        } else {
            val r = o.re / o.im; val d = o.re * r + o.im
            Complex((re * r + im) / d, (im * r - re) / d)
        }
    }
    fun conj() = Complex(re, -im)

    fun exp(): Complex { val e = kotlin.math.exp(re); return Complex(e * cos(im), e * sin(im)) }
    fun ln(): Complex {
        if (re == 0.0 && im == 0.0) throw MathException(ErrorCode.DOMAIN, "ln(0)")
        return Complex(kotlin.math.ln(abs), arg)
    }
    fun sqrt(): Complex {
        if (re == 0.0 && im == 0.0) return ZERO
        val r = abs
        val a = kotlin.math.sqrt((r + abs(re)) / 2)
        return if (re >= 0) Complex(a, im / (2 * a)) else Complex(abs(im) / (2 * a), if (im >= 0) a else -a)
    }
    fun pow(o: Complex): Complex {
        if (o.isReal && o.re == Math.rint(o.re) && abs(o.re) <= 64) return powInt(o.re.toInt())
        if (re == 0.0 && im == 0.0) {
            if (o.re > 0) return ZERO
            throw MathException(ErrorCode.DIVISION_BY_ZERO)
        }
        return (ln() * o).exp()
    }
    fun powInt(n: Int): Complex {
        if (n < 0) return ONE / powInt(-n)
        var result = ONE; var b = this; var e = n
        while (e > 0) { if (e and 1 == 1) result *= b; b *= b; e = e shr 1 }
        return result
    }
    fun sin() = Complex(kotlin.math.sin(re) * cosh(im), kotlin.math.cos(re) * sinh(im))
    fun cos() = Complex(kotlin.math.cos(re) * cosh(im), -kotlin.math.sin(re) * sinh(im))
    fun tan() = sin() / cos()
    fun sinh() = Complex(kotlin.math.sinh(re) * kotlin.math.cos(im), kotlin.math.cosh(re) * kotlin.math.sin(im))
    fun cosh() = Complex(kotlin.math.cosh(re) * kotlin.math.cos(im), kotlin.math.sinh(re) * kotlin.math.sin(im))
    fun tanh() = sinh() / cosh()
    /** asin z = -i ln(iz + sqrt(1 - z^2)) */
    fun asin(): Complex = -I * ((I * this) + (ONE - this * this).sqrt()).ln()
    fun acos(): Complex = Complex(PI / 2) - asin()
    /** atan z = i/2 [ln(1 - iz) - ln(1 + iz)] */
    fun atan(): Complex = (I * 0.5) * ((ONE - I * this).ln() - (ONE + I * this).ln())

    /** n distinct n-th roots. */
    fun roots(n: Int): List<Complex> {
        require(n >= 1)
        val r = abs.pow(1.0 / n); val t = arg
        return (0 until n).map { k -> polar(r, (t + 2 * PI * k) / n).cleaned() }
    }

    /** Snaps tiny round-off parts (relative 1e-14) to zero. */
    fun cleaned(): Complex {
        val scale = max(abs(re), abs(im))
        val eps = 1e-13 * max(scale, 1e-300)
        return Complex(if (abs(re) < eps) 0.0 else re, if (abs(im) < eps) 0.0 else im)
    }
}
