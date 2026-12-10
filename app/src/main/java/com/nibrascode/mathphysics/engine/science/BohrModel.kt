package com.nibrascode.mathphysics.engine.science

import com.nibrascode.mathphysics.engine.three.V3
import kotlin.math.PI
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Geometry for an animated Bohr atom. Not to scale: shell radii grow linearly with n (true Bohr radii grow as n²) so
 * seven shells fit on screen. Inner electrons circle fastest, as in the Bohr model (there ω ∝ 1/n³; softened here to
 * ω ∝ n^-1.5 so the outer shells still move visibly).
 */
object BohrModel {
    const val NUCLEUS_MAX_BALLS = 36

    fun shellRadius(n: Int): Double = 1.0 + 0.62 * n

    /** Tilt of shell n's orbit plane about the x axis, alternating so the shells read as 3D rings. */
    fun shellTilt(n: Int): Double = if (n == 1) 0.0 else (if (n % 2 == 0) 1 else -1) * 0.18 * (1 + (n - 2) % 3) / 2.0

    fun angularSpeed(n: Int): Double = 2.4 / sqrt((n * n * n).toDouble())

    fun pointOnShell(n: Int, angle: Double): V3 {
        val r = shellRadius(n); val tilt = shellTilt(n)
        val x = r * cos(angle); val y = r * sin(angle)
        return V3(x, y * cos(tilt), y * sin(tilt))
    }

    /** Points of shell n's circle (closed). */
    fun shellPath(n: Int, segments: Int = 96): List<V3> = (0..segments).map { pointOnShell(n, 2 * PI * it / segments) }

    /** (shell n, position) of every electron at time t (seconds); electrons on one shell are evenly spaced. */
    fun electrons(shells: List<Int>, t: Double): List<Pair<Int, V3>> = shells.flatMapIndexed { i, count ->
        val n = i + 1
        (0 until count).map { k -> n to pointOnShell(n, angularSpeed(n) * t + 2 * PI * k / count + 0.7 * n) }
    }

    /**
     * Nucleons packed in a ball (golden-spiral layers). Heavy nuclei are shown with at most [NUCLEUS_MAX_BALLS] balls in
     * the right proton:neutron proportion. Returns (isProton, position).
     */
    fun nucleus(protons: Int, neutrons: Int, maxBalls: Int = NUCLEUS_MAX_BALLS): List<Pair<Boolean, V3>> {
        val total = protons + neutrons
        val shown = total.coerceAtMost(maxBalls).coerceAtLeast(1)
        val pShown = if (total <= maxBalls) protons else Math.round(shown.toDouble() * protons / total).toInt().coerceIn(1, shown)
        val packR = BALL_RADIUS * cbrt(shown.toDouble()) * 0.95
        val golden = PI * (3 - sqrt(5.0))
        val pts = (0 until shown).map { i ->
            if (shown == 1) V3.ZERO else {
                val f = (i + 0.5) / shown
                val rr = packR * cbrt(f)
                val zz = 1 - 2 * ((i * 0.618034) % 1.0)
                val rho = sqrt((1 - zz * zz).coerceAtLeast(0.0))
                V3(rr * rho * cos(golden * i), rr * rho * sin(golden * i), rr * zz)
            }
        }
        // interleave protons and neutrons so both colours show on the surface
        val step = shown.toDouble() / pShown
        val protonIdx = (0 until pShown).map { (it * step).toInt() }.toSet()
        return pts.mapIndexed { i, p -> (i in protonIdx) to p }
    }

    const val BALL_RADIUS = 0.2
}
