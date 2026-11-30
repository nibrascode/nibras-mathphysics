package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.sim.*
import kotlin.math.*
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class SimulationTest {
    @Test fun projectileNumericMatchesExact() {
        val p = Projectile(20.0, Math.toRadians(45.0), 0.0, 9.81)
        assertEquals(40.77471967380224, p.rangeExact, 1e-9) // v²/g
        assertEquals(10.19367991845056, p.maxHeightExact, 1e-9)
        val r = p.simulate(1e-4)
        assertEquals(p.rangeExact, r.range, 1e-3)
        assertEquals(p.flightTimeExact, r.flightTime, 1e-4)
        assertEquals(p.maxHeightExact, r.maxHeight, 1e-3)
    }

    @Test fun dragShortensRange() {
        val no = Projectile(30.0, 0.7, 2.0, 9.81).simulate()
        val drag = Projectile(30.0, 0.7, 2.0, 9.81, 0.02).simulate()
        assertTrue(drag.range < no.range)
    }

    @Test fun freeFall() {
        val f = FreeFall(80.0, 9.81)
        assertEquals(4.0385502187692, f.fallTimeExact, 1e-9)
        assertEquals(39.6181, f.impactSpeedExact, 1e-4)
        val d = FreeFall(80.0, 9.81, 0.01)
        assertEquals(sqrt(981.0), d.terminalVelocity, 1e-12)
        assertEquals(0.0, d.height(d.fallTime), 1e-9)
        assertTrue(d.fallTime > f.fallTimeExact)
    }

    @Test fun inclineAndAtwood() {
        val b = InclineBlock(2.0, Math.toRadians(30.0), 0.5, 0.4, 0.0, 9.81)
        // tan30 = 0.577 > μs = 0.5 → slides; a = −g(sinθ − μk cosθ)
        assertEquals(-9.81 * (0.5 - 0.4 * cos(Math.toRadians(30.0))), b.acceleration, 1e-12)
        val s = InclineBlock(2.0, Math.toRadians(20.0), 0.5, 0.4, 0.0, 9.81)
        assertEquals(0.0, s.acceleration, 0.0)
        val a = Atwood(3.0, 5.0, 9.81)
        assertEquals(2.4525, a.acceleration, 1e-12)
        assertEquals(36.7875, a.tension, 1e-12)
    }

    @Test fun pendulumPeriod() {
        val p = Pendulum(1.0, Math.toRadians(5.0), 9.81)
        assertEquals(2.006066680, p.smallAnglePeriod, 1e-8)
        val big = Pendulum(1.0, Math.toRadians(90.0), 9.81)
        // T = T0·1.18034060 for 90° amplitude
        assertEquals(1.1803405990, big.exactPeriod / big.smallAnglePeriod, 1e-9)
        // numerical: θ returns to θ0 after one exact period, energy conserved
        val s = big.simulate(big.exactPeriod, 1e-4)
        assertEquals(big.theta0, s.last()[1], 1e-5)
        val e0 = big.energy(s.first()[1], s.first()[2])
        assertTrue(s.all { abs(big.energy(it[1], it[2]) - e0) < 1e-8 })
    }

    @Test fun springRegimes() {
        val u = SpringOscillator(1.0, 4.0, 0.0, 0.1)
        assertEquals(PI, u.period, 1e-12)
        assertEquals(0.1 * cos(2 * 0.7), u.position(0.7), 1e-12)
        assertEquals(0.5 * 4 * 0.01, u.energy(1.3), 1e-9)
        val c = SpringOscillator(1.0, 4.0, 4.0, 0.1)
        assertTrue(SpringOscillator.Regime.CRITICAL == c.regime)
        val o = SpringOscillator(1.0, 4.0, 10.0, 0.1, 0.3)
        assertTrue(SpringOscillator.Regime.OVERDAMPED == o.regime)
        assertEquals(0.1, o.position(0.0), 1e-12)
        assertEquals(0.3, o.velocity(0.0), 1e-6)
        // compare against RK4 integration for an underdamped case
        val d = SpringOscillator(2.0, 8.0, 0.6, 0.2, -0.1)
        var y = doubleArrayOf(0.2, -0.1); var t = 0.0
        while (t < 3.0 - 1e-12) { y = rk4(y, t, 1e-3) { _, s -> doubleArrayOf(s[1], (-8.0 * s[0] - 0.6 * s[1]) / 2.0) }; t += 1e-3 }
        assertEquals(y[0], d.position(3.0), 1e-9)
    }

    @Test fun circuits() {
        assertEquals(2.0, Circuits.parallel(3.0, 6.0), 1e-12)
        val rc = Circuits.RC(1000.0, 1e-3, 5.0)
        assertEquals(1.0, rc.tau, 1e-12)
        assertEquals(5 * (1 - exp(-1.0)), rc.charging(1.0), 1e-12)
        val rlc = Circuits.RlcAc(10.0, 0.1, 1e-4, 10.0, 50.0)
        assertEquals(50.329212104487, rlc.resonance, 1e-9)
        val z = hypot(10.0, 2 * PI * 50 * 0.1 - 1 / (2 * PI * 50 * 1e-4))
        assertEquals(z, rlc.impedance, 1e-12)
    }

    @Test fun waves() {
        val w = Wave(1.0, 2.0, 5.0)
        assertEquals(10.0, w.speed, 1e-12)
        val a = Wave(1.0, 2.0, 5.0, 0.0, 1); val b = Wave(1.0, 2.0, 5.0, 0.0, -1)
        for (x in listOf(0.1, 0.37, 1.2)) for (t in listOf(0.0, 0.03, 0.11))
            assertEquals(Waves.standing(1.0, 2.0, 5.0, x, t), Waves.superpose(listOf(a, b), x, t), 1e-12)
        assertEquals(3.0, Waves.beat(440.0, 443.0), 1e-12)
        assertEquals(220.0, Waves.stringHarmonic(2, 0.5, 110.0), 1e-12)
    }

    @Test fun orbitMatchesKepler() {
        val mu = 1.0
        val o = Orbit(mu, Vec2(1.0, 0.0), Vec2(0.0, 1.2))
        assertTrue(o.bound)
        val e = o.eccentricity
        assertEquals(0.44, e, 1e-12)
        val tp = o.measuredPeriod(1e-4)
        assertEquals(o.keplerPeriod, tp, 1e-4 * o.keplerPeriod)
        val states = o.simulate(o.keplerPeriod, 1e-3)
        val e0 = o.energy0
        assertTrue(states.all { abs(o.specificEnergy(it.r, it.v) - e0) < 1e-5 })
    }
}
