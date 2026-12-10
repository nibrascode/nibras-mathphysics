package com.nibrascode.mathphysics.engine.science

import com.nibrascode.mathphysics.engine.core.ErrorCode
import com.nibrascode.mathphysics.engine.core.MathException
import com.nibrascode.mathphysics.engine.three.V3
import kotlin.math.*

const val MU0 = 1.25663706212e-6 // vacuum permeability, N/A²

/** Magnetic fields of a straight wire and a finite solenoid (Biot–Savart). SI units. */
object Magnetism {
    /** |B| at distance [r] from a long straight wire carrying [current]. */
    fun wireB(current: Double, r: Double): Double { require(r > 0); return MU0 * abs(current) / (2 * PI * r) }
    /** Ideal (long) solenoid interior field with [turnsPerMetre]. */
    fun solenoidB(turnsPerMetre: Double, current: Double) = MU0 * turnsPerMetre * current

    /** Field of a circular loop of radius [radius] in the plane z = [z0] (axis = z), current counter-clockwise seen from +z. */
    fun loopField(p: V3, radius: Double, z0: Double, current: Double, segments: Int = 48): V3 {
        var b = V3.ZERO
        val dphi = 2 * PI / segments
        for (k in 0 until segments) {
            val phi = (k + 0.5) * dphi
            val src = V3(radius * cos(phi), radius * sin(phi), z0)
            val dl = V3(-sin(phi), cos(phi), 0.0) * (radius * dphi)
            val r = p - src; val rn = r.norm
            if (rn < 1e-9) continue
            b += (dl cross r) * (MU0 * current / (4 * PI * rn * rn * rn))
        }
        return b
    }

    /** Finite solenoid along z centred on the origin: [turns] loops spread over [length]. */
    fun solenoidField(p: V3, radius: Double, length: Double, turns: Int, current: Double, segments: Int = 36): V3 {
        var b = V3.ZERO
        for (i in 0 until turns) {
            val z = if (turns == 1) 0.0 else -length / 2 + length * i / (turns - 1)
            b += loopField(p, radius, z, current, segments)
        }
        return b
    }

    /** Field line through [start] traced with RK4 along the unit field direction; stops on closure or after [maxSteps]. */
    fun traceLine(field: (V3) -> V3, start: V3, step: Double, maxSteps: Int, box: Double): List<V3> {
        val pts = arrayListOf(start)
        var p = start
        fun dir(x: V3): V3 = field(x).unit()
        for (i in 0 until maxSteps) {
            val k1 = dir(p); val k2 = dir(p + k1 * (step / 2)); val k3 = dir(p + k2 * (step / 2)); val k4 = dir(p + k3 * step)
            val n = p + (k1 + k2 * 2.0 + k3 * 2.0 + k4) * (step / 6)
            if (!n.isFinite || abs(n.x) > box || abs(n.y) > box || abs(n.z) > box) break
            pts += n; p = n
            if (i > 20 && (p - start).norm < step * 1.5) { pts += start; break }
        }
        return pts
    }
}

/** Resistor network in series or parallel driven by an ideal source. */
data class ResistorResult(val r: Double, val current: Double, val voltage: Double, val power: Double)
data class CircuitResult(val equivalent: Double, val totalCurrent: Double, val totalPower: Double, val parts: List<ResistorResult>)

object DcCircuit {
    fun equivalent(rs: List<Double>, parallel: Boolean): Double {
        if (rs.isEmpty() || rs.any { !(it > 0) || !it.isFinite() }) throw MathException(ErrorCode.ZERO_NOT_ALLOWED, "R")
        return if (parallel) 1 / rs.sumOf { 1 / it } else rs.sum()
    }

    fun analyze(voltage: Double, rs: List<Double>, parallel: Boolean): CircuitResult {
        val req = equivalent(rs, parallel)
        val i = voltage / req
        val parts = rs.map { r -> if (parallel) ResistorResult(r, voltage / r, voltage, voltage * voltage / r) else ResistorResult(r, i, i * r, i * i * r) }
        return CircuitResult(req, i, voltage * i, parts)
    }

    /** Ohm's law and power: give any two of V, I, R, P (others null); returns all four. */
    fun ohm(v: Double?, i: Double?, r: Double?, p: Double?): DoubleArray {
        val known = listOfNotNull(v, i, r, p).size
        if (known < 2) throw MathException(ErrorCode.MISSING_VALUE, "2")
        return when {
            v != null && i != null -> doubleArrayOf(v, i, v / i, v * i)
            v != null && r != null -> doubleArrayOf(v, v / r, r, v * v / r)
            v != null && p != null -> doubleArrayOf(v, p / v, v * v / p, p)
            i != null && r != null -> doubleArrayOf(i * r, i, r, i * i * r)
            i != null && p != null -> doubleArrayOf(p / i, i, p / (i * i), p)
            else -> { val rr = r!!; val pp = p!!; if (pp / rr < 0) throw MathException(ErrorCode.NO_SOLUTION); val ii = sqrt(pp / rr); doubleArrayOf(ii * rr, ii, rr, pp) }
        }.also { a -> if (a.any { !it.isFinite() }) throw MathException(ErrorCode.DIVISION_BY_ZERO) }
    }
}
