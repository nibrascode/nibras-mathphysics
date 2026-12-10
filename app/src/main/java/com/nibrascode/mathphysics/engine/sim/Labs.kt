package com.nibrascode.mathphysics.engine.sim

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Inclined-plane lab: a block launched along a slope of length [length] from [s0] with speed [v0]
 * (s and v are measured up the slope). Kinetic friction opposes the motion; at rest the block stays
 * if tan θ ≤ μs. Motion stops at either end of the slope. Exact, piecewise-constant acceleration.
 */
class InclineRun(
    val m: Double, val angleRad: Double, val muS: Double, val muK: Double,
    val v0: Double, val s0: Double, val length: Double, val g: Double = 9.80665,
) {
    init { require(m > 0 && length > 0 && muS >= 0 && muK >= 0 && s0 in 0.0..length) }

    enum class Phase { UP, DOWN, STUCK, AT_END }
    data class State(val t: Double, val s: Double, val v: Double, val a: Double, val phase: Phase, val heat: Double) {
        fun kinetic(m: Double) = m * v * v / 2
    }
    private data class Seg(val t0: Double, val s0: Double, val v0: Double, val a: Double, val phase: Phase, val heat0: Double, val t1: Double)

    val aUp = -g * (sin(angleRad) + muK * cos(angleRad))
    val aDown = -g * (sin(angleRad) - muK * cos(angleRad))
    /** Does a block at rest stay at rest? */
    val holds get() = tan(angleRad) <= muS + 1e-12
    val frictionForce = muK * m * g * cos(angleRad)

    private val segs: List<Seg> = buildList {
        var t = 0.0; var s = s0; var v = v0; var q = 0.0
        repeat(4) {
            if (s <= 0.0 && v <= 0.0 || s >= length && v > 0.0) { add(Seg(t, s.coerceIn(0.0, length), 0.0, 0.0, Phase.AT_END, q, Double.POSITIVE_INFINITY)); return@buildList }
            when {
                v > 0 -> {
                    val tStop = if (aUp < -1e-12) -v / aUp else Double.POSITIVE_INFINITY
                    val sStop = if (tStop.isFinite()) s + v * tStop + aUp * tStop * tStop / 2 else Double.POSITIVE_INFINITY
                    val tHit = if (sStop > length) hitTime(s, v, aUp, length) else Double.POSITIVE_INFINITY
                    val dt = min(tStop, tHit)
                    add(Seg(t, s, v, aUp, Phase.UP, q, t + dt))
                    val s1 = s + v * dt + aUp * dt * dt / 2; q += frictionForce * abs(s1 - s)
                    v = if (dt == tHit) v + aUp * dt else 0.0; s = if (dt == tHit) length else s1; t += dt
                    if (dt == tHit) { add(Seg(t, s, 0.0, 0.0, Phase.AT_END, q, Double.POSITIVE_INFINITY)); return@buildList }
                }
                v < 0 || !holds -> {
                    if (v == 0.0 && aDown >= 0) { add(Seg(t, s, 0.0, 0.0, Phase.STUCK, q, Double.POSITIVE_INFINITY)); return@buildList }
                    if (aDown >= 0) {
                        // moving down but friction wins: decelerates to rest, then stays (aDown ≥ 0 ⇒ tan θ ≤ μk ≤ μs)
                        val tStop = -v / aDown
                        val sStop = s + v * tStop + aDown * tStop * tStop / 2
                        if (sStop >= 0) {
                            add(Seg(t, s, v, aDown, Phase.DOWN, q, t + tStop)); q += frictionForce * abs(sStop - s); t += tStop; s = sStop; v = 0.0
                            add(Seg(t, s, 0.0, 0.0, Phase.STUCK, q, Double.POSITIVE_INFINITY)); return@buildList
                        }
                    }
                    val tHit = hitTime(s, v, aDown, 0.0)
                    add(Seg(t, s, v, aDown, Phase.DOWN, q, t + tHit)); q += frictionForce * s; t += tHit; v = 0.0; s = 0.0
                    add(Seg(t, s, 0.0, 0.0, Phase.AT_END, q, Double.POSITIVE_INFINITY)); return@buildList
                }
                else -> { add(Seg(t, s, 0.0, 0.0, Phase.STUCK, q, Double.POSITIVE_INFINITY)); return@buildList }
            }
        }
    }

    /** Earliest t > 0 with s + v t + a t²/2 = target. */
    private fun hitTime(s: Double, v: Double, a: Double, target: Double): Double {
        val c = s - target
        if (abs(a) < 1e-15) return -c / v
        val disc = v * v - 2 * a * c
        val r = sqrt(max(0.0, disc))
        return listOf((-v + r) / a, (-v - r) / a).filter { it > 1e-12 }.minOrNull() ?: 0.0
    }

    /** Time at which the block comes to its final rest (or reaches an end). */
    val tEnd: Double get() = segs.last().t0

    fun at(t: Double): State {
        val sg = segs.last { it.t0 <= t || it === segs.first() }
        val dt = (min(t, sg.t1) - sg.t0).coerceAtLeast(0.0)
        val s = (sg.s0 + sg.v0 * dt + sg.a * dt * dt / 2).coerceIn(0.0, length)
        val v = if (sg.phase == Phase.STUCK || sg.phase == Phase.AT_END) 0.0 else sg.v0 + sg.a * dt
        return State(t, s, v, sg.a, sg.phase, sg.heat0 + frictionForce * abs(s - sg.s0))
    }

    fun potential(s: Double) = m * g * s * sin(angleRad)
    val initialEnergy get() = m * v0 * v0 / 2 + potential(s0)
}

/** Head-on collision of two bodies with coefficient of restitution e (1 elastic, 0 perfectly inelastic). */
object Collisions {
    fun after1D(m1: Double, u1: Double, m2: Double, u2: Double, e: Double): Pair<Double, Double> {
        val p = m1 * u1 + m2 * u2; val mt = m1 + m2
        return (p + m2 * e * (u2 - u1)) / mt to (p + m1 * e * (u1 - u2)) / mt
    }

    fun kineticLoss1D(m1: Double, u1: Double, m2: Double, u2: Double, e: Double) = 0.5 * m1 * m2 / (m1 + m2) * (1 - e * e) * (u1 - u2) * (u1 - u2)

    /** Two carts of widths w1, w2 on a frictionless track; cart 1 starts at x1 left of cart 2 at x2. */
    class Track(val m1: Double, val u1: Double, val m2: Double, val u2: Double, val e: Double, val x1: Double, val x2: Double, val w1: Double, val w2: Double) {
        val after = after1D(m1, u1, m2, u2, e)
        /** Time of contact, or null if they never meet. */
        val tContact: Double? = run {
            val gap = x2 - x1 - (w1 + w2) / 2
            if (u1 - u2 <= 1e-12) null else gap / (u1 - u2)
        }
        fun positions(t: Double): Pair<Double, Double> {
            val tc = tContact
            if (tc == null || t <= tc) return (x1 + u1 * t) to (x2 + u2 * t)
            val c1 = x1 + u1 * tc; val c2 = x2 + u2 * tc
            return (c1 + after.first * (t - tc)) to (c2 + after.second * (t - tc))
        }
        fun velocities(t: Double) = if (tContact == null || t <= tContact) u1 to u2 else after
    }

    data class Puck(val m: Double, val r: Double, val x: Double, val y: Double, val vx: Double, val vy: Double) {
        fun at(t: Double) = copy(x = x + vx * t, y = y + vy * t)
        val px get() = m * vx; val py get() = m * vy
        val kinetic get() = m * (vx * vx + vy * vy) / 2
    }

    /** Two discs on an air table (2D); the impulse acts along the line of centres at contact. */
    class Table(val a: Puck, val b: Puck, val e: Double) {
        val tContact: Double? = run {
            val dx = b.x - a.x; val dy = b.y - a.y; val dvx = b.vx - a.vx; val dvy = b.vy - a.vy; val r = a.r + b.r
            val qa = dvx * dvx + dvy * dvy; val qb = 2 * (dx * dvx + dy * dvy); val qc = dx * dx + dy * dy - r * r
            if (qa < 1e-15) null else {
                val disc = qb * qb - 4 * qa * qc
                if (disc < 0) null else ((-qb - sqrt(disc)) / (2 * qa)).takeIf { it >= 0 }
            }
        }
        /** States just after the collision (positions at contact), or null if they miss. */
        val after: Pair<Puck, Puck>? = tContact?.let { tc ->
            val pa = a.at(tc); val pb = b.at(tc)
            val nx0 = pb.x - pa.x; val ny0 = pb.y - pa.y; val n = hypot(nx0, ny0); val nx = nx0 / n; val ny = ny0 / n
            val vrel = (pa.vx - pb.vx) * nx + (pa.vy - pb.vy) * ny
            if (vrel <= 0) null else {
                val j = (1 + e) * vrel / (1 / a.m + 1 / b.m)
                pa.copy(vx = pa.vx - j / a.m * nx, vy = pa.vy - j / a.m * ny) to pb.copy(vx = pb.vx + j / b.m * nx, vy = pb.vy + j / b.m * ny)
            }
        }
        fun at(t: Double): Pair<Puck, Puck> {
            val tc = tContact; val af = after
            if (tc == null || af == null || t <= tc) return a.at(t) to b.at(t)
            return af.first.at(t - tc) to af.second.at(t - tc)
        }
        /** Angle between the two outgoing directions (90° for equal masses, elastic, one at rest). */
        val separationDeg: Double? get() = after?.let { (p, q) ->
            val d = (p.vx * q.vx + p.vy * q.vy) / (hypot(p.vx, p.vy) * hypot(q.vx, q.vy))
            if (d.isNaN()) null else Math.toDegrees(kotlin.math.acos(d.coerceIn(-1.0, 1.0)))
        }
    }
}

/**
 * Two bodies (heat capacities C = m·c) joined by a rod of conductance G = k·A/L, insulated from the
 * surroundings. Lumped model (each body has one uniform temperature, the rod stores no heat):
 * dΔT/dt = −ΔT/τ with τ = C₁C₂ / (G(C₁+C₂)), so both approach T_eq = (C₁T₁+C₂T₂)/(C₁+C₂) exponentially.
 */
class ThermalContact(
    val m1: Double, val c1: Double, val t1: Double,
    val m2: Double, val c2: Double, val t2: Double,
    val k: Double, val area: Double, val rodLength: Double,
) {
    init { require(m1 > 0 && c1 > 0 && m2 > 0 && c2 > 0 && k > 0 && area > 0 && rodLength > 0) }
    val cap1 = m1 * c1; val cap2 = m2 * c2
    val conductance = k * area / rodLength
    val equilibrium = (cap1 * t1 + cap2 * t2) / (cap1 + cap2)
    val tau = cap1 * cap2 / (conductance * (cap1 + cap2))
    fun temp1(t: Double) = equilibrium + (t1 - equilibrium) * exp(-t / tau)
    fun temp2(t: Double) = equilibrium + (t2 - equilibrium) * exp(-t / tau)
    /** Heat that has flowed from body 1 into body 2 by time t. */
    fun heat(t: Double) = cap1 * (t1 - temp1(t))
    /** Heat flow rate through the rod (W), Fourier's law P = G·ΔT. */
    fun power(t: Double) = conductance * (temp1(t) - temp2(t))
    /** Total heat exchanged until equilibrium. */
    val totalHeat get() = cap1 * (t1 - equilibrium)
    /** Steady-state temperature along the rod at fraction x (0 at body 1, 1 at body 2): linear profile. */
    fun rodTemp(t: Double, x: Double) = temp1(t) + (temp2(t) - temp1(t)) * x
    /** Time until the temperature difference has fallen to [fraction] of its start value. */
    fun timeToFraction(fraction: Double) = -tau * kotlin.math.ln(fraction)
}
