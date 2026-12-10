package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.sim.Collisions
import com.nibrascode.mathphysics.engine.sim.InclineRun
import com.nibrascode.mathphysics.engine.sim.ThermalContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class LabsTest {
    private val g = 9.80665

    @Test fun inclineConservesEnergyIncludingFrictionHeat() {
        val rnd = Random(7)
        repeat(400) {
            val th = Math.toRadians(rnd.nextDouble(0.0, 60.0)); val muS = rnd.nextDouble(0.0, 1.0); val muK = rnd.nextDouble(0.0, muS)
            val L = rnd.nextDouble(1.0, 12.0); val s0 = rnd.nextDouble(0.0, L); val v0 = rnd.nextDouble(-8.0, 8.0); val m = rnd.nextDouble(0.2, 20.0)
            val run = InclineRun(m, th, muS, muK, v0, s0, L)
            val tMax = if (run.tEnd.isFinite()) run.tEnd * 1.2 + 0.1 else 5.0
            for (k in 0..60) {
                val st = run.at(tMax * k / 60)
                val e = st.kinetic(m) + run.potential(st.s) + st.heat
                // energy is exact while moving or held by static friction; hitting an end stop absorbs the kinetic energy
                if (st.phase == InclineRun.Phase.AT_END) assertTrue(e <= run.initialEnergy + 1e-9 * (1 + run.initialEnergy))
                else assertEquals("k=$k $st", run.initialEnergy, e, 1e-9 * (1 + run.initialEnergy))
                assertTrue(st.s in 0.0..L)
            }
        }
    }

    @Test fun inclineEnergyIsExactBeforeTheEnds() {
        val run = InclineRun(2.0, Math.toRadians(30.0), 0.2, 0.15, 6.0, 1.0, 100.0)
        for (k in 0 until 50) {
            val st = run.at(run.tEnd * k / 50)
            assertEquals(run.initialEnergy, st.kinetic(2.0) + run.potential(st.s) + st.heat, 1e-9)
        }
    }

    @Test fun frictionlessSlideMatchesTextbook() {
        val th = Math.toRadians(30.0); val L = 5.0
        val run = InclineRun(1.0, th, 0.0, 0.0, 0.0, L, L)
        assertEquals(sqrt(2 * L / (g * sin(th))), run.tEnd, 1e-9)
        assertEquals(InclineRun.Phase.AT_END, run.at(run.tEnd + 1).phase)
    }

    @Test fun launchedBlockStopsAndStaysWhenStaticFrictionHolds() {
        val th = Math.toRadians(20.0); val muS = 0.5; val muK = 0.4; val v0 = 3.0
        val run = InclineRun(1.0, th, muS, muK, v0, 0.0, 50.0)
        val d = v0 * v0 / (2 * g * (sin(th) + muK * cos(th)))
        val end = run.at(run.tEnd + 5)
        assertEquals(InclineRun.Phase.STUCK, end.phase)
        assertEquals(d, end.s, 1e-9)
        assertEquals(v0 / (g * (sin(th) + muK * cos(th))), run.tEnd, 1e-9)
    }

    @Test fun launchedBlockSlidesBackWhenTheSlopeIsTooSteep() {
        val th = Math.toRadians(40.0); val run = InclineRun(1.0, th, 0.3, 0.2, 4.0, 0.0, 50.0)
        val top = 16.0 / (2 * g * (sin(th) + 0.2 * cos(th)))
        val tUp = 4.0 / (g * (sin(th) + 0.2 * cos(th)))
        assertEquals(InclineRun.Phase.DOWN, run.at(tUp + 0.01).phase)
        val tDown = sqrt(2 * top / (g * (sin(th) - 0.2 * cos(th))))
        assertEquals(tUp + tDown, run.tEnd, 1e-9)
        // back at the bottom with less speed than it was launched with
        val vBottom = (g * (sin(th) - 0.2 * cos(th))) * tDown
        assertTrue(vBottom < 4.0)
        assertEquals(2 * 0.2 * g * cos(th) * top, run.at(run.tEnd).heat, 1e-9)
    }

    @Test fun blockAtRestHoldsOrSlides() {
        assertEquals(InclineRun.Phase.STUCK, InclineRun(1.0, Math.toRadians(25.0), 0.5, 0.4, 0.0, 2.0, 5.0).at(3.0).phase)
        assertEquals(InclineRun.Phase.DOWN, InclineRun(1.0, Math.toRadians(35.0), 0.5, 0.4, 0.0, 2.0, 5.0).at(0.1).phase)
        // flat and frictionless: glides to the top end at constant speed
        val flat = InclineRun(1.0, 0.0, 0.0, 0.0, 2.0, 0.0, 6.0)
        assertEquals(3.0, flat.tEnd, 1e-12)
    }

    @Test fun oneDimensionalCollisionsConserveMomentum() {
        val rnd = Random(3)
        repeat(500) {
            val m1 = rnd.nextDouble(0.1, 10.0); val m2 = rnd.nextDouble(0.1, 10.0); val u1 = rnd.nextDouble(-5.0, 5.0); val u2 = rnd.nextDouble(-5.0, 5.0); val e = rnd.nextDouble()
            val (v1, v2) = Collisions.after1D(m1, u1, m2, u2, e)
            assertEquals(m1 * u1 + m2 * u2, m1 * v1 + m2 * v2, 1e-9)
            assertEquals(-e * (u1 - u2), v1 - v2, 1e-9)
            val lost = 0.5 * m1 * u1 * u1 + 0.5 * m2 * u2 * u2 - 0.5 * m1 * v1 * v1 - 0.5 * m2 * v2 * v2
            assertEquals(Collisions.kineticLoss1D(m1, u1, m2, u2, e), lost, 1e-9)
            assertTrue(lost >= -1e-12)
        }
        assertEquals(0.0 to 3.0, Collisions.after1D(1.0, 3.0, 1.0, 0.0, 1.0))           // equal masses swap velocities
        val (a, b) = Collisions.after1D(2.0, 3.0, 1.0, 0.0, 0.0); assertEquals(2.0, a, 1e-12); assertEquals(2.0, b, 1e-12) // they stick
    }

    @Test fun cartsMeetAtTheComputedTime() {
        val tr = Collisions.Track(1.0, 2.0, 2.0, -1.0, 0.5, -3.0, 1.0, 0.6, 0.6)
        val tc = tr.tContact!!
        val (x1, x2) = tr.positions(tc)
        assertEquals(0.6, x2 - x1, 1e-12)
        val (y1, y2) = tr.positions(tc + 1.0)
        assertEquals(x1 + tr.after.first, y1, 1e-12); assertEquals(x2 + tr.after.second, y2, 1e-12)
        assertNull(Collisions.Track(1.0, 1.0, 1.0, 2.0, 1.0, -3.0, 1.0, 0.6, 0.6).tContact)
    }

    @Test fun twoDimensionalCollisionsConserveMomentumAndElasticEnergy() {
        val rnd = Random(11)
        var hits = 0
        repeat(400) {
            val a = Collisions.Puck(rnd.nextDouble(0.2, 5.0), 0.3, -3.0, rnd.nextDouble(-0.7, 0.7), rnd.nextDouble(0.5, 4.0), rnd.nextDouble(-0.3, 0.3))
            val b = Collisions.Puck(rnd.nextDouble(0.2, 5.0), 0.35, 0.0, 0.0, rnd.nextDouble(-1.0, 1.0), rnd.nextDouble(-0.3, 0.3))
            val e = if (it % 2 == 0) 1.0 else rnd.nextDouble()
            val tb = Collisions.Table(a, b, e)
            val (p, q) = tb.after ?: return@repeat
            hits++
            assertEquals(a.px + b.px, p.px + q.px, 1e-9); assertEquals(a.py + b.py, p.py + q.py, 1e-9)
            if (e == 1.0) assertEquals(a.kinetic + b.kinetic, p.kinetic + q.kinetic, 1e-9) else assertTrue(p.kinetic + q.kinetic <= a.kinetic + b.kinetic + 1e-12)
            val (pa, pb) = tb.at(tb.tContact!!)
            assertEquals(a.r + b.r, hypot(pb.x - pa.x, pb.y - pa.y), 1e-9)
        }
        assertTrue(hits > 150)
    }

    @Test fun glancingElasticHitOfEqualMassesSeparatesAtRightAngles() {
        val tb = Collisions.Table(Collisions.Puck(1.0, 0.3, -3.0, 0.25, 2.0, 0.0), Collisions.Puck(1.0, 0.3, 0.0, 0.0, 0.0, 0.0), 1.0)
        assertEquals(90.0, tb.separationDeg!!, 1e-9)
        // head-on reduces to the 1D result
        val head = Collisions.Table(Collisions.Puck(2.0, 0.3, -3.0, 0.0, 3.0, 0.0), Collisions.Puck(1.0, 0.3, 0.0, 0.0, 0.0, 0.0), 0.6).after!!
        val (v1, v2) = Collisions.after1D(2.0, 3.0, 1.0, 0.0, 0.6)
        assertEquals(v1, head.first.vx, 1e-12); assertEquals(v2, head.second.vx, 1e-12)
        // offset larger than the two radii: a miss
        assertNull(Collisions.Table(Collisions.Puck(1.0, 0.3, -3.0, 0.7, 2.0, 0.0), Collisions.Puck(1.0, 0.3, 0.0, 0.0, 0.0, 0.0), 1.0).after)
    }

    @Test fun thermalContactReachesTheCalorimetricEquilibrium() {
        // 1 kg water at 20 °C and 0.5 kg copper at 100 °C
        val tc = ThermalContact(1.0, 4182.0, 20.0, 0.5, 385.0, 100.0, 401.0, PI * 0.01 * 0.01, 0.2)
        assertEquals((4182.0 * 20 + 192.5 * 100) / (4182.0 + 192.5), tc.equilibrium, 1e-12)
        assertEquals(tc.equilibrium, tc.temp1(1e9), 1e-9); assertEquals(tc.equilibrium, tc.temp2(1e9), 1e-9)
        for (t in listOf(0.0, 10.0, 100.0, 1000.0, 1e4)) {
            assertEquals(tc.cap1 * 20 + tc.cap2 * 100, tc.cap1 * tc.temp1(t) + tc.cap2 * tc.temp2(t), 1e-6)  // energy is conserved
            // dT1/dt = P/C1 (heat flows from 2 into 1 here)
            val h = 1e-3; val d = (tc.temp1(t + h) - tc.temp1(t - h).let { if (t == 0.0) tc.temp1(0.0) else it }) / (if (t == 0.0) h else 2 * h)
            assertEquals(-tc.power(t) / tc.cap1, d, 1e-6 * (1 + abs(d)))
        }
        assertEquals(tc.tau * ln(2.0), tc.timeToFraction(0.5), 1e-9)
        assertEquals(tc.totalHeat, tc.heat(1e12), 1e-6)
        assertEquals(tc.temp1(50.0), tc.rodTemp(50.0, 0.0), 1e-12); assertEquals(tc.temp2(50.0), tc.rodTemp(50.0, 1.0), 1e-12)
    }
}
