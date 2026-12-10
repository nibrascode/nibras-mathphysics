package com.nibrascode.mathphysics.engine.science

import kotlin.math.*

/** Two coherent point sources at (±d/2, 0) on a water-like surface (circular waves, amplitude ∝ 1/√r). */
class TwoSourceInterference(val wavelength: Double, val separation: Double, val phase: Double = 0.0, val frequency: Double = 1.0) {
    init { require(wavelength > 0 && separation >= 0) }
    private val k = 2 * PI / wavelength
    private val w = 2 * PI * frequency
    private fun r1(x: Double, y: Double) = hypot(x + separation / 2, y)
    private fun r2(x: Double, y: Double) = hypot(x - separation / 2, y)
    private fun att(r: Double) = 1 / sqrt(max(r, 0.25 * wavelength) / wavelength)

    /** Surface height at time [t]. */
    fun height(x: Double, y: Double, t: Double): Double {
        val a = r1(x, y); val b = r2(x, y)
        return att(a) * cos(k * a - w * t) + att(b) * cos(k * b - w * t + phase)
    }
    /** Time-averaged amplitude of the superposition (0 on nodal lines when both amplitudes are equal). */
    fun amplitude(x: Double, y: Double): Double {
        val a = r1(x, y); val b = r2(x, y); val A = att(a); val B = att(b)
        val dphi = k * (b - a) + phase
        return sqrt(A * A + B * B + 2 * A * B * cos(dphi))
    }
    /** Path difference r₂ − r₁ in wavelengths. */
    fun order(x: Double, y: Double) = (r2(x, y) - r1(x, y)) / wavelength
    /** Number of antinodal (constructive) lines for in-phase sources: |Δr| = mλ ≤ d. */
    val maximaCount: Int get() = 2 * floor(separation / wavelength + 1e-9).toInt() + 1
    /** Number of nodal (destructive) lines: |Δr| = (m + ½)λ < d. */
    val minimaCount: Int get() = 2 * floor(separation / wavelength + 0.5 - 1e-9).toInt().coerceAtLeast(0)
}

enum class OpticKind(val mirror: Boolean, val converging: Boolean) {
    CONVERGING_LENS(false, true), DIVERGING_LENS(false, false), CONCAVE_MIRROR(true, true), CONVEX_MIRROR(true, false)
}

data class OpticImage(
    /** Signed focal length (positive for converging elements). */
    val f: Double,
    /** Image distance (real-is-positive); infinite when the object is at the focal point. */
    val di: Double,
    val magnification: Double,
    val imageHeight: Double,
) {
    val atInfinity get() = !di.isFinite()
    val real get() = di.isFinite() && di > 0
    val upright get() = magnification > 0
    val enlarged get() = abs(magnification) > 1 + 1e-9
    val reduced get() = abs(magnification) < 1 - 1e-9
}

/** Thin lenses and spherical mirrors (paraxial): 1/f = 1/dₒ + 1/dᵢ, m = −dᵢ/dₒ, mirror f = R/2. */
object RayOptics {
    fun image(kind: OpticKind, focal: Double, dObject: Double, hObject: Double): OpticImage {
        require(focal > 0 && dObject > 0)
        val f = if (kind.converging) focal else -focal
        val di = if (abs(dObject - f) < 1e-12) Double.POSITIVE_INFINITY else 1 / (1 / f - 1 / dObject)
        val m = if (di.isFinite()) -di / dObject else Double.POSITIVE_INFINITY
        return OpticImage(f, di, m, if (di.isFinite()) m * hObject else Double.POSITIVE_INFINITY)
    }
    /** Height at which the ray aimed through the near focal point crosses the element (it then leaves parallel). */
    fun focalRayHeight(f: Double, dObject: Double, hObject: Double) = -hObject * f / (dObject - f)
}
