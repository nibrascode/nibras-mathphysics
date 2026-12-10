package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.three.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.*

class ThreeDTest {
    private fun m(kind: SolidKind, vararg p: Pair<String, Double>) = Solids.measures(kind, mapOf(*p))

    @Test fun solidFormulasReferenceValues() {
        m(SolidKind.CUBE, "a" to 3.0).let { assertEquals(27.0, it.volume, 1e-12); assertEquals(54.0, it.surfaceArea, 1e-12) }
        m(SolidKind.CUBOID, "a" to 2.0, "b" to 3.0, "c" to 4.0).let { assertEquals(24.0, it.volume, 1e-12); assertEquals(52.0, it.surfaceArea, 1e-12); assertEquals(sqrt(29.0), it.extra["d"]!!, 1e-12) }
        m(SolidKind.SPHERE, "r" to 2.0).let { assertEquals(33.510321638291124, it.volume, 1e-12); assertEquals(50.26548245743669, it.surfaceArea, 1e-12) }
        m(SolidKind.HEMISPHERE, "r" to 1.0).let { assertEquals(2 * PI / 3, it.volume, 1e-12); assertEquals(3 * PI, it.surfaceArea, 1e-12) }
        m(SolidKind.CYLINDER, "r" to 1.0, "h" to 2.0).let { assertEquals(2 * PI, it.volume, 1e-12); assertEquals(6 * PI, it.surfaceArea, 1e-12) }
        m(SolidKind.CONE, "r" to 3.0, "h" to 4.0).let { assertEquals(12 * PI, it.volume, 1e-12); assertEquals(24 * PI, it.surfaceArea, 1e-12); assertEquals(5.0, it.extra["l"]!!, 1e-12) }
        m(SolidKind.FRUSTUM, "R" to 3.0, "r" to 3.0, "h" to 2.0).let { assertEquals(18 * PI, it.volume, 1e-12) } // degenerates to a cylinder
        m(SolidKind.PYRAMID, "a" to 6.0, "b" to 6.0, "h" to 4.0).let { assertEquals(48.0, it.volume, 1e-12); assertEquals(96.0, it.surfaceArea, 1e-12) } // slant 5
        m(SolidKind.PRISM, "n" to 4.0, "a" to 2.0, "h" to 5.0).let { assertEquals(20.0, it.volume, 1e-12); assertEquals(48.0, it.surfaceArea, 1e-12) }
        m(SolidKind.PRISM, "n" to 3.0, "a" to 2.0, "h" to 1.0).let { assertEquals(sqrt(3.0), it.volume, 1e-12) }
        m(SolidKind.TETRAHEDRON, "a" to 2.0).let { assertEquals(8 / (6 * sqrt(2.0)), it.volume, 1e-12); assertEquals(4 * sqrt(3.0), it.surfaceArea, 1e-12) }
        m(SolidKind.OCTAHEDRON, "a" to 1.0).let { assertEquals(sqrt(2.0) / 3, it.volume, 1e-12) }
        m(SolidKind.TORUS, "R" to 3.0, "r" to 1.0).let { assertEquals(6 * PI * PI, it.volume, 1e-12); assertEquals(12 * PI * PI, it.surfaceArea, 1e-12) }
        m(SolidKind.CAPSULE, "r" to 1.0, "h" to 2.0).let { assertEquals(PI * (4.0 / 3 + 2), it.volume, 1e-12); assertEquals(8 * PI, it.surfaceArea, 1e-12) }
        // ellipsoid: sphere case and a reference value (a,b,c) = (3,2,1): S ≈ 48.88214630 (Carlson elliptic integrals)
        assertEquals(4 * PI, Solids.ellipsoidArea(1.0, 1.0, 1.0), 1e-6)
        assertEquals(48.88214630, Solids.ellipsoidArea(3.0, 2.0, 1.0), 1e-5)
    }

    @Test fun meshVolumesMatchFormulas() {
        // exact polyhedra
        for ((kind, p) in listOf(
            SolidKind.CUBOID to mapOf("a" to 2.0, "b" to 3.0, "c" to 4.0),
            SolidKind.PYRAMID to mapOf("a" to 6.0, "b" to 4.0, "h" to 5.0),
            SolidKind.PRISM to mapOf("n" to 6.0, "a" to 1.5, "h" to 2.0),
            SolidKind.TETRAHEDRON to mapOf("a" to 2.0),
            SolidKind.OCTAHEDRON to mapOf("a" to 1.3)
        )) {
            val mesh = Solids.mesh(kind, p)
            val f = Solids.measures(kind, p)
            assertEquals("$kind volume", f.volume, mesh.volume(), 1e-9)
            assertEquals("$kind area", f.surfaceArea, mesh.surfaceArea(), 1e-9)
        }
        // curved solids converge with refinement (also proves faces are oriented outward)
        for ((kind, p) in listOf(
            SolidKind.SPHERE to mapOf("r" to 1.5), SolidKind.CYLINDER to mapOf("r" to 1.0, "h" to 3.0),
            SolidKind.CONE to mapOf("r" to 2.0, "h" to 1.0), SolidKind.TORUS to mapOf("R" to 3.0, "r" to 1.0),
            SolidKind.ELLIPSOID to mapOf("a" to 3.0, "b" to 2.0, "c" to 1.0), SolidKind.HEMISPHERE to mapOf("r" to 1.0),
            SolidKind.FRUSTUM to mapOf("R" to 2.0, "r" to 1.0, "h" to 2.0)
        )) {
            val v = Solids.measures(kind, p).volume
            val mesh = Solids.mesh(kind, p, seg = 256)
            assertEquals("$kind", v, mesh.volume(), 2e-3 * v)
        }
    }

    @Test fun invalidDimensionsRejected() {
        val ex = runCatching { m(SolidKind.TORUS, "R" to 1.0, "r" to 2.0) }.exceptionOrNull()
        assertTrue(ex != null)
        assertTrue(runCatching { m(SolidKind.CUBE, "a" to -1.0) }.isFailure)
        assertTrue(runCatching { m(SolidKind.PRISM, "n" to 2.5, "a" to 1.0, "h" to 1.0) }.isFailure)
    }

    @Test fun projectionAndCamera() {
        val cam = Camera(yaw = 0.0, pitch = 0.0, distance = 5.0)
        val c = cam.project(V3.ZERO)!!
        assertEquals(0.0, c.x, 1e-12); assertEquals(0.0, c.y, 1e-12); assertEquals(5.0, c.z, 1e-12)
        // world z is screen up; x is screen right
        assertTrue(cam.project(V3(0.0, 0.0, 1.0))!!.y > 0)
        assertTrue(cam.project(V3(1.0, 0.0, 0.0))!!.x > 0)
        val faces = Renderer.project(Solids.mesh(SolidKind.CUBE, mapOf("a" to 1.0)), Camera())
        assertEquals(6, faces.size)
        assertTrue(faces.zipWithNext().all { it.first.depth >= it.second.depth })
    }

    @Test fun positivePitchLooksFromAbove() {
        val cam = Camera(yaw = 0.0, pitch = 0.5, distance = 5.0)
        // the top of an object is nearer than its bottom, and the far side of the floor rises on screen
        assertTrue(cam.project(V3(0.0, 0.0, 1.0))!!.z < cam.project(V3(0.0, 0.0, -1.0))!!.z)
        assertTrue(cam.project(V3(0.0, 1.0, 0.0))!!.y > cam.project(V3(0.0, -1.0, 0.0))!!.y)
    }

    @Test fun surfacesAndCurves() {
        val s = Plot3D.surface("x^2 + y^2", 1.0, 10)
        assertEquals(121, s.vertices.size)
        assertEquals(2.0, s.bounds().second.z, 1e-12)
        val holes = Plot3D.surface("1/(x*y)", 1.0, 10) // poles at the axes become holes, not crashes
        assertTrue(holes.faces.size < 100)
        val helix = Plot3D.parametricCurve("cos(t)", "sin(t)", "t", 0.0, 2 * PI, 100)
        assertEquals(2 * PI, helix.last().z, 1e-12)
        assertTrue(helix.all { abs(hypot(it.x, it.y) - 1) < 1e-12 })
        val sphere = Plot3D.parametricSurface("sin(v)cos(u)", "sin(v)sin(u)", "cos(v)", 0.0 to 2 * PI, 0.0 to PI, 64)
        assertEquals(4 * PI / 3, sphere.volume(), 0.01)
        assertTrue(runCatching { Plot3D.surface("x + q", 1.0) }.isFailure)
    }

    @Test fun physics3d() {
        // dipole: field on the perpendicular bisector is antiparallel to the dipole moment
        val ch = listOf(PointCharge(1.0, V3(0.0, 0.0, 0.5)), PointCharge(-1.0, V3(0.0, 0.0, -0.5)))
        val e = Fields3D.field(ch, V3(1.0, 0.0, 0.0))
        assertEquals(0.0, e.x, 1e-12); assertTrue(e.z < 0)
        val lines = Fields3D.fieldLines(ch, perCharge = 8)
        assertEquals(8, lines.size)
        assertTrue(lines.any { l -> (l.last() - ch[1].pos).norm < 0.2 }) // lines end on the negative charge

        // Kepler: perihelion distance a(1−e), orbit plane rotated by inclination
        val pts = Orbit3D.points(2.0, 0.5, 0.3, 0.0, 0.0, 720)
        assertEquals(1.0, pts.minOf { it.norm }, 1e-9)
        assertEquals(3.0, pts.maxOf { it.norm }, 1e-4)
        assertEquals(1.0, Orbit3D.positionAt(2.0, 0.5, 0.3, 0.0, 0.0, 0.0).norm, 1e-9)

        // spherical pendulum conserves energy and L_z
        val sp = SphericalPendulum(1.0, 9.81)
        var s = doubleArrayOf(0.8, 0.0, 0.0, 2.0)
        val e0 = sp.energyPerMass(s); val l0 = sp.lz(s)
        repeat(5000) { s = sp.step(s, 1e-3) }
        assertEquals(e0, sp.energyPerMass(s), 1e-7)
        assertEquals(l0, sp.lz(s), 1e-7)
        assertEquals(1.0, sp.position(s).norm, 1e-12)

        val r = ForceDiagram.resultant(listOf(Force3("F1", V3(3.0, 0.0, 0.0)), Force3("F2", V3(0.0, 4.0, 0.0))))
        assertEquals(5.0, r.norm, 1e-12)
        val (a, b, g) = ForceDiagram.directionAngles(V3(1.0, 1.0, 1.0))
        assertEquals(acos(1 / sqrt(3.0)), a, 1e-12); assertEquals(a, b, 1e-12); assertEquals(a, g, 1e-12)
    }
}
