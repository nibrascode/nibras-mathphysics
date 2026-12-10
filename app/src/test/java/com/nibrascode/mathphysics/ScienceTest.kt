package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.science.*
import com.nibrascode.mathphysics.engine.three.V3
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class ScienceTest {
    private fun angle(m: Molecule, pattern: String) = m.angleSummary().first { it.first == pattern }.second

    @Test fun moleculeGeometry() {
        assertEquals(104.5, angle(Molecules.H2O, "H–O–H"), 0.1)
        assertEquals(109.47, angle(Molecules.CH4, "H–C–H"), 0.01)
        assertEquals(106.7, angle(Molecules.NH3, "H–N–H"), 0.05)
        assertEquals(180.0, angle(Molecules.CO2, "O–C–O"), 1e-9)
        assertEquals(120.0, angle(Molecules.C6H6, "C–C–C"), 1e-6)
        assertEquals(121.3, angle(Molecules.C2H4, "C–C–H"), 0.01)
        assertEquals(180.0, angle(Molecules.C2H2, "C–C–H"), 1e-9)
        assertEquals(0.9572, Molecules.H2O.length(Molecules.H2O.bonds[0]), 1e-9)
        assertEquals(1.51, Molecules.C2H5OH.length(Molecules.C2H5OH.bonds[0]), 0.01)
        assertEquals(18.015, Molecules.H2O.molarMass, 0.001)
        assertEquals(46.069, Molecules.C2H5OH.molarMass, 0.01)
        assertTrue(Molecules.O2.angleSummary().isEmpty())
        for (m in Molecules.all) {
            // every bond has a chemically sensible length and no two atoms overlap
            m.bonds.forEach { assertTrue(m.id, m.length(it) in 0.9..1.7) }
            for (i in m.atoms.indices) for (j in i + 1 until m.atoms.size) assertTrue(m.id, (m.atoms[i].pos - m.atoms[j].pos).norm > 0.7)
        }
    }

    @Test fun magneticFields() {
        val i = 5.0
        assertEquals(2e-7 * i / 0.05, Magnetism.wireB(i, 0.05), 1e-12)
        // a single loop: B at the centre = μ0 I / (2R)
        val loop = Magnetism.loopField(V3.ZERO, 0.1, 0.0, 2.0, 400)
        assertEquals(MU0 * 2.0 / 0.2, loop.z, 1e-9)
        // a long, dense solenoid approaches μ0 n I at its centre
        val b = Magnetism.solenoidField(V3.ZERO, 0.01, 0.5, 200, 1.0, 48).z
        assertEquals(Magnetism.solenoidB(200 / 0.5, 1.0), b, Magnetism.solenoidB(400.0, 1.0) * 0.01)
        // field lines of a loop close on themselves
        val line = Magnetism.traceLine({ p -> Magnetism.loopField(p, 1.0, 0.0, 1.0, 64) }, V3(0.5, 0.0, 0.0), 0.02, 4000, 10.0)
        assertTrue((line.last() - line.first()).norm < 1e-9)
    }

    @Test fun dcCircuits() {
        assertEquals(60.0, DcCircuit.equivalent(listOf(10.0, 20.0, 30.0), false), 1e-12)
        assertEquals(5.454545, DcCircuit.equivalent(listOf(10.0, 20.0, 30.0), true), 1e-5)
        val s = DcCircuit.analyze(12.0, listOf(100.0, 200.0), false)
        assertEquals(0.04, s.totalCurrent, 1e-12); assertEquals(8.0, s.parts[1].voltage, 1e-12); assertEquals(0.48, s.totalPower, 1e-12)
        val p = DcCircuit.analyze(12.0, listOf(100.0, 200.0), true)
        assertEquals(0.18, p.totalCurrent, 1e-12); assertEquals(p.parts.sumOf { it.power }, p.totalPower, 1e-12)
        fun close(a: DoubleArray, b: DoubleArray) = a.indices.forEach { assertEquals(b[it], a[it], 1e-9) }
        val ref = doubleArrayOf(12.0, 0.5, 24.0, 6.0)
        close(DcCircuit.ohm(12.0, 0.5, null, null), ref); close(DcCircuit.ohm(12.0, null, 24.0, null), ref); close(DcCircuit.ohm(12.0, null, null, 6.0), ref)
        close(DcCircuit.ohm(null, 0.5, 24.0, null), ref); close(DcCircuit.ohm(null, 0.5, null, 6.0), ref); close(DcCircuit.ohm(null, null, 24.0, 6.0), ref)
        assertTrue(runCatching { DcCircuit.ohm(12.0, null, null, null) }.isFailure)
        assertTrue(runCatching { DcCircuit.equivalent(listOf(0.0), false) }.isFailure)
    }

    @Test fun interference() {
        val w = TwoSourceInterference(1.0, 3.0)
        // on the perpendicular bisector the path difference is 0 → constructive, amplitude = 2 × single amplitude
        assertEquals(0.0, w.order(0.0, 4.0), 1e-12)
        val r = hypot(1.5, 4.0)
        assertEquals(2 / sqrt(r), w.amplitude(0.0, 4.0), 1e-9)
        assertEquals(7, w.maximaCount); assertEquals(6, w.minimaCount)
        assertEquals(5, TwoSourceInterference(1.0, 2.5).maximaCount); assertEquals(6, TwoSourceInterference(1.0, 2.6).minimaCount)
        // with antiphase sources the bisector is a nodal line
        assertEquals(0.0, TwoSourceInterference(1.0, 3.0, PI).amplitude(0.0, 4.0), 1e-12)
    }

    @Test fun rayOptics() {
        val a = RayOptics.image(OpticKind.CONVERGING_LENS, 10.0, 30.0, 2.0)
        assertEquals(15.0, a.di, 1e-12); assertEquals(-0.5, a.magnification, 1e-12); assertTrue(a.real && !a.upright && a.reduced)
        val b = RayOptics.image(OpticKind.CONVERGING_LENS, 10.0, 5.0, 2.0)
        assertEquals(-10.0, b.di, 1e-12); assertTrue(!b.real && b.upright && b.enlarged)
        val c = RayOptics.image(OpticKind.DIVERGING_LENS, 10.0, 10.0, 2.0)
        assertEquals(-5.0, c.di, 1e-12); assertTrue(!c.real && c.upright && c.reduced)
        val d = RayOptics.image(OpticKind.CONCAVE_MIRROR, 10.0, 20.0, 2.0)
        assertEquals(20.0, d.di, 1e-12); assertEquals(-1.0, d.magnification, 1e-12); assertTrue(d.real && !d.enlarged && !d.reduced)
        val e = RayOptics.image(OpticKind.CONVEX_MIRROR, 10.0, 10.0, 2.0)
        assertTrue(!e.real && e.upright && e.reduced)
        assertTrue(RayOptics.image(OpticKind.CONCAVE_MIRROR, 10.0, 10.0, 2.0).atInfinity)
        // the focal ray crosses the lens at the image height (it leaves parallel)
        assertEquals(a.imageHeight, RayOptics.focalRayHeight(a.f, 30.0, 2.0), 1e-12)
    }
}
