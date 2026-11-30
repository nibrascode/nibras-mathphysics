package com.nibrascode.mathphysics.engine.sim

import kotlin.math.*

/**
 * Pure-Kotlin physics simulation models. Each model exposes an exact analytic solution where one exists
 * and a numerical integrator (RK4 / velocity Verlet) for the general case, so the UI can animate either
 * and tests can compare them.
 */
data class Vec2(val x: Double, val y: Double) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Double) = Vec2(x * s, y * s)
    val norm get() = hypot(x, y)
}

/** Classic RK4 step for a state vector. */
fun rk4(y: DoubleArray, t: Double, h: Double, f: (Double, DoubleArray) -> DoubleArray): DoubleArray {
    val n = y.size
    val k1 = f(t, y)
    val y2 = DoubleArray(n) { y[it] + h / 2 * k1[it] }
    val k2 = f(t + h / 2, y2)
    val y3 = DoubleArray(n) { y[it] + h / 2 * k2[it] }
    val k3 = f(t + h / 2, y3)
    val y4 = DoubleArray(n) { y[it] + h * k3[it] }
    val k4 = f(t + h, y4)
    return DoubleArray(n) { y[it] + h / 6 * (k1[it] + 2 * k2[it] + 2 * k3[it] + k4[it]) }
}

// ---------------------------------------------------------------- projectile & free fall
/**
 * Projectile launched with speed [v0] at [angleRad] from height [h0]. [dragK] is the quadratic drag
 * coefficient per unit mass (F/m = −k|v|v); 0 gives the exact parabolic solution.
 */
class Projectile(val v0: Double, val angleRad: Double, val h0: Double = 0.0, val g: Double = 9.80665, val dragK: Double = 0.0) {
    init { require(g > 0 && v0 >= 0 && h0 >= 0 && dragK >= 0) }
    val vx0 = v0 * cos(angleRad)
    val vy0 = v0 * sin(angleRad)

    /** Exact (no-drag) values. */
    val flightTimeExact: Double get() = (vy0 + sqrt(vy0 * vy0 + 2 * g * h0)) / g
    val rangeExact: Double get() = vx0 * flightTimeExact
    val maxHeightExact: Double get() = h0 + if (vy0 > 0) vy0 * vy0 / (2 * g) else 0.0
    fun positionExact(t: Double) = Vec2(vx0 * t, h0 + vy0 * t - g * t * t / 2)

    data class Sample(val t: Double, val pos: Vec2, val vel: Vec2)
    data class Result(val samples: List<Sample>, val flightTime: Double, val range: Double, val maxHeight: Double)

    /** Integrates until landing (y = 0) with RK4; landing time is refined by linear interpolation. */
    fun simulate(dt: Double = 1e-3, maxT: Double = 1e4): Result {
        val f = { _: Double, s: DoubleArray ->
            val sp = hypot(s[2], s[3])
            doubleArrayOf(s[2], s[3], -dragK * sp * s[2], -g - dragK * sp * s[3])
        }
        var s = doubleArrayOf(0.0, h0, vx0, vy0)
        var t = 0.0
        val out = ArrayList<Sample>()
        var maxH = h0
        out.add(Sample(0.0, Vec2(s[0], s[1]), Vec2(s[2], s[3])))
        val every = max(1, (0.01 / dt).toInt())
        var i = 0
        while (t < maxT) {
            val nxt = rk4(s, t, dt, f)
            if (nxt[1] < 0 && t > 0) {
                val frac = s[1] / (s[1] - nxt[1])
                val tl = t + frac * dt
                val xl = s[0] + frac * (nxt[0] - s[0])
                out.add(Sample(tl, Vec2(xl, 0.0), Vec2(nxt[2], nxt[3])))
                return Result(out, tl, xl, maxH)
            }
            s = nxt; t += dt; i++
            maxH = max(maxH, s[1])
            if (i % every == 0) out.add(Sample(t, Vec2(s[0], s[1]), Vec2(s[2], s[3])))
            if (h0 == 0.0 && vy0 <= 0.0) break
        }
        return Result(out, t, s[0], maxH)
    }
}

/** Free fall from rest at height [h0]; optional quadratic drag gives terminal velocity √(g/k). */
class FreeFall(val h0: Double, val g: Double = 9.80665, val dragK: Double = 0.0) {
    val fallTimeExact get() = sqrt(2 * h0 / g)
    val impactSpeedExact get() = sqrt(2 * g * h0)
    val terminalVelocity get() = if (dragK > 0) sqrt(g / dragK) else Double.POSITIVE_INFINITY
    /** Exact closed form with quadratic drag: v(t) = vt·tanh(g t / vt), fallen distance = vt²/g·ln cosh(g t/vt). */
    fun velocity(t: Double) = if (dragK == 0.0) g * t else terminalVelocity * tanh(g * t / terminalVelocity)
    fun fallen(t: Double) = if (dragK == 0.0) g * t * t / 2 else terminalVelocity.pow(2) / g * ln(cosh(g * t / terminalVelocity))
    fun height(t: Double) = max(0.0, h0 - fallen(t))
    /** Time to reach the ground (exact for both cases). */
    val fallTime: Double get() = if (dragK == 0.0) fallTimeExact else {
        val vt = terminalVelocity
        vt / g * acosh(exp(h0 * g / (vt * vt)))
    }
}

// ---------------------------------------------------------------- Newton's laws
/**
 * Block of mass [m] on an incline of [angleRad] with kinetic/static friction, pushed by [force] along the
 * slope (positive = up the slope). Returns the acceleration along the slope (positive = up).
 */
class InclineBlock(val m: Double, val angleRad: Double, val muS: Double, val muK: Double, val force: Double = 0.0, val g: Double = 9.80665) {
    val weight get() = m * g
    val normal get() = m * g * cos(angleRad)
    val gravityAlong get() = -m * g * sin(angleRad)
    /** Net applied force along slope before friction. */
    val drive get() = force + gravityAlong
    val staticLimit get() = muS * normal
    val moves get() = abs(drive) > staticLimit
    val friction get() = if (!moves) -drive else -sign(drive) * muK * normal
    val acceleration get() = if (!moves) 0.0 else (drive + friction) / m
    fun position(t: Double) = acceleration * t * t / 2
    fun velocity(t: Double) = acceleration * t
}

/** Atwood machine: two masses over an ideal pulley. */
class Atwood(val m1: Double, val m2: Double, val g: Double = 9.80665) {
    val acceleration get() = (m2 - m1) * g / (m1 + m2)
    val tension get() = 2 * m1 * m2 * g / (m1 + m2)
}

// ---------------------------------------------------------------- pendulum
class Pendulum(val length: Double, val theta0: Double, val g: Double = 9.80665, val damping: Double = 0.0) {
    val omega0 get() = sqrt(g / length)
    val smallAnglePeriod get() = 2 * PI * sqrt(length / g)
    /** Exact large-amplitude period (undamped): T = T0 / AGM(1, cos(θ0/2)). */
    val exactPeriod get() = smallAnglePeriod / agm(1.0, cos(theta0 / 2))
    fun smallAngle(t: Double) = theta0 * cos(omega0 * t)

    /** RK4 integration of θ'' = −(g/L) sin θ − bθ'. Returns (t, θ, ω) samples. */
    fun simulate(tEnd: Double, dt: Double = 1e-3): List<DoubleArray> {
        var s = doubleArrayOf(theta0, 0.0)
        var t = 0.0
        val out = ArrayList<DoubleArray>()
        val f = { _: Double, y: DoubleArray -> doubleArrayOf(y[1], -g / length * sin(y[0]) - damping * y[1]) }
        out.add(doubleArrayOf(t, s[0], s[1]))
        while (t < tEnd - 1e-12) { s = rk4(s, t, dt, f); t += dt; out.add(doubleArrayOf(t, s[0], s[1])) }
        return out
    }

    /** Energy per unit mass: ½L²ω² + gL(1 − cos θ). */
    fun energy(theta: Double, omega: Double) = 0.5 * length * length * omega * omega + g * length * (1 - cos(theta))

    companion object {
        fun agm(a0: Double, b0: Double): Double {
            var a = a0; var b = b0
            repeat(60) { if (abs(a - b) <= 1e-16 * a) return a; val an = (a + b) / 2; b = sqrt(a * b); a = an }
            return a
        }
    }
}

// ---------------------------------------------------------------- spring (damped oscillator)
/** Mass–spring–damper m x'' + c x' + k x = 0, exact solution for all three damping regimes. */
class SpringOscillator(val m: Double, val k: Double, val c: Double, val x0: Double, val v0: Double = 0.0) {
    init { require(m > 0 && k > 0 && c >= 0) }
    val omega0 get() = sqrt(k / m)
    val zeta get() = c / (2 * sqrt(k * m))
    val regime get() = when {
        abs(zeta - 1) < 1e-12 -> Regime.CRITICAL
        zeta < 1 -> Regime.UNDERDAMPED
        else -> Regime.OVERDAMPED
    }
    val period get() = 2 * PI / omega0
    val dampedOmega get() = if (zeta < 1) omega0 * sqrt(1 - zeta * zeta) else 0.0

    fun position(t: Double): Double {
        val w0 = omega0; val z = zeta
        return when (regime) {
            Regime.UNDERDAMPED -> {
                val wd = dampedOmega
                exp(-z * w0 * t) * (x0 * cos(wd * t) + (v0 + z * w0 * x0) / wd * sin(wd * t))
            }
            Regime.CRITICAL -> exp(-w0 * t) * (x0 + (v0 + w0 * x0) * t)
            Regime.OVERDAMPED -> {
                val s = w0 * sqrt(z * z - 1)
                val r1 = -z * w0 + s; val r2 = -z * w0 - s
                val a = (v0 - r2 * x0) / (r1 - r2); val b = x0 - a
                a * exp(r1 * t) + b * exp(r2 * t)
            }
        }
    }

    fun velocity(t: Double, h: Double = 1e-6) = (position(t + h) - position(t - h)) / (2 * h)
    fun energy(t: Double): Double { val x = position(t); val v = velocity(t); return 0.5 * k * x * x + 0.5 * m * v * v }
    enum class Regime { UNDERDAMPED, CRITICAL, OVERDAMPED }
}

// ---------------------------------------------------------------- circuits
object Circuits {
    fun series(vararg r: Double) = r.sum()
    fun parallel(vararg r: Double): Double { require(r.all { it > 0 }); return 1 / r.sumOf { 1 / it } }

    /** RC charging: V_C(t) = V(1 − e^{−t/RC}); discharging from V: V e^{−t/RC}. */
    class RC(val r: Double, val c: Double, val v: Double) {
        val tau get() = r * c
        fun charging(t: Double) = v * (1 - exp(-t / tau))
        fun discharging(t: Double) = v * exp(-t / tau)
        fun current(t: Double) = v / r * exp(-t / tau)
    }

    /** RL step response: i(t) = (V/R)(1 − e^{−tR/L}). */
    class RL(val r: Double, val l: Double, val v: Double) {
        val tau get() = l / r
        fun current(t: Double) = v / r * (1 - exp(-t / tau))
    }

    /** Series RLC driven by an AC source of amplitude [v] and frequency [f]. */
    class RlcAc(val r: Double, val l: Double, val c: Double, val v: Double, val f: Double) {
        val omega get() = 2 * PI * f
        val xl get() = omega * l
        val xc get() = 1 / (omega * c)
        val impedance get() = hypot(r, xl - xc)
        val phase get() = atan2(xl - xc, r)
        val current get() = v / impedance
        val resonance get() = 1 / (2 * PI * sqrt(l * c))
        val qFactor get() = sqrt(l / c) / r
        val power get() = 0.5 * current * current * r
    }
}

// ---------------------------------------------------------------- waves
/** Sinusoidal travelling wave y = A sin(kx − ωt + φ). */
data class Wave(val amplitude: Double, val wavelength: Double, val frequency: Double, val phase: Double = 0.0, val direction: Int = 1) {
    val k get() = 2 * PI / wavelength
    val omega get() = 2 * PI * frequency
    val speed get() = wavelength * frequency
    fun y(x: Double, t: Double) = amplitude * sin(k * x - direction * omega * t + phase)
}

object Waves {
    fun superpose(waves: List<Wave>, x: Double, t: Double) = waves.sumOf { it.y(x, t) }
    /** Standing wave of two identical counter-propagating waves: 2A sin(kx) cos(ωt). */
    fun standing(a: Double, wavelength: Double, f: Double, x: Double, t: Double) = 2 * a * sin(2 * PI / wavelength * x) * cos(2 * PI * f * t)
    /** Beat frequency of two close frequencies. */
    fun beat(f1: Double, f2: Double) = abs(f1 - f2)
    /** n-th harmonic frequency of a string of length L fixed at both ends. */
    fun stringHarmonic(n: Int, length: Double, speed: Double) = n * speed / (2 * length)
}

// ---------------------------------------------------------------- planetary orbits
/**
 * Test body orbiting a central mass with gravitational parameter [mu] (= GM), integrated with velocity
 * Verlet (symplectic, so energy stays bounded). Kepler's laws give the exact period for comparison.
 */
class Orbit(val mu: Double, val r0: Vec2, val v0: Vec2) {
    val energy0 get() = specificEnergy(r0, v0)
    val semiMajorAxis get() = -mu / (2 * energy0)
    val bound get() = energy0 < 0
    val keplerPeriod get() = if (bound) 2 * PI * sqrt(semiMajorAxis.pow(3) / mu) else Double.POSITIVE_INFINITY
    val angularMomentum get() = r0.x * v0.y - r0.y * v0.x
    val eccentricity get() = sqrt(max(0.0, 1 + 2 * energy0 * angularMomentum * angularMomentum / (mu * mu)))

    fun specificEnergy(r: Vec2, v: Vec2) = 0.5 * (v.x * v.x + v.y * v.y) - mu / r.norm

    private fun acc(r: Vec2): Vec2 { val d = r.norm; return r * (-mu / (d * d * d)) }

    data class State(val t: Double, val r: Vec2, val v: Vec2)

    fun simulate(tEnd: Double, dt: Double): List<State> {
        var r = r0; var v = v0; var a = acc(r); var t = 0.0
        val out = ArrayList<State>()
        out.add(State(t, r, v))
        while (t < tEnd - 1e-12) {
            r = r + v * dt + a * (dt * dt / 2)
            val an = acc(r)
            v = v + (a + an) * (dt / 2)
            a = an; t += dt
            out.add(State(t, r, v))
        }
        return out
    }

    /** Measures the period numerically as the time between successive upward crossings of the x-axis. */
    fun measuredPeriod(dt: Double): Double {
        val states = simulate(keplerPeriod * 2.2, dt)
        val crossings = ArrayList<Double>()
        for (i in 1 until states.size) {
            val a = states[i - 1]; val b = states[i]
            if (a.r.y < 0 && b.r.y >= 0 && b.r.x > 0) crossings.add(a.t + (-a.r.y) / (b.r.y - a.r.y) * dt)
        }
        return if (crossings.size >= 2) crossings[1] - crossings[0] else Double.NaN
    }
}
