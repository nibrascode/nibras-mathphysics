package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.ar.ArModels
import com.nibrascode.mathphysics.engine.ar.TriBuilder
import com.nibrascode.mathphysics.engine.ar.TriMesh
import com.nibrascode.mathphysics.engine.science.Molecules
import com.nibrascode.mathphysics.engine.three.SolidKind
import com.nibrascode.mathphysics.engine.three.Solids
import com.nibrascode.mathphysics.engine.three.V3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class ArMeshTest {
    private fun params(k: SolidKind) = k.params.associateWith { if (it == "n") 6.0 else 1.0 + 0.3 * (k.params.indexOf(it)) }

    private fun checkFitted(m: TriMesh, size: Double) {
        assertTrue(m.vertexCount > 0 && m.vertexCount % 3 == 0)
        assertEquals(m.vertexCount * 3, m.normals.size); assertEquals(m.vertexCount * 4, m.colors.size)
        assertTrue(m.positions.all { it.isFinite() } && m.normals.all { it.isFinite() })
        val (lo, hi) = m.bounds()
        assertEquals(0.0, lo[1].toDouble(), 1e-5)                       // rests on the surface
        assertEquals(0.0, (lo[0] + hi[0]) / 2.0, 1e-5); assertEquals(0.0, (lo[2] + hi[2]) / 2.0, 1e-5) // centred on the anchor
        assertEquals(size, (0..2).maxOf { (hi[it] - lo[it]).toDouble() }, 1e-5)
        for (i in 0 until m.vertexCount) {
            val n = sqrt((0..2).sumOf { m.normals[3 * i + it].toDouble().let { v -> v * v } })
            assertEquals(1.0, n, 1e-4)
        }
        assertEquals(m.vertexCount * 10, m.interleaved().size)
    }

    @Test fun everySolidConvertsToAFittedTriangleMesh() {
        for (k in SolidKind.entries) {
            val mesh = Solids.mesh(k, params(k), 40)
            val t = ArModels.solid(mesh)
            checkFitted(t, ArModels.DEFAULT_SIZE)
        }
    }

    @Test fun flatNormalsPointOutwardForConvexSolids() {
        for (k in listOf(SolidKind.CUBE, SolidKind.CUBOID, SolidKind.SPHERE, SolidKind.CYLINDER, SolidKind.CONE, SolidKind.OCTAHEDRON, SolidKind.TETRAHEDRON)) {
            val t = ArModels.solid(Solids.mesh(k, params(k), 40))
            val (lo, hi) = t.bounds()
            val c = FloatArray(3) { (lo[it] + hi[it]) / 2 }
            var outward = 0
            for (tri in 0 until t.triangleCount) {
                val v = 9 * tri
                val fc = DoubleArray(3) { a -> (t.positions[v + a] + t.positions[v + 3 + a] + t.positions[v + 6 + a]) / 3.0 - c[a] }
                val d = (0..2).sumOf { a -> fc[a] * t.normals[v + a] }
                if (d > 0) outward++
            }
            assertEquals("$k", t.triangleCount, outward)
        }
    }

    @Test fun zUpBecomesYUp() {
        // a tall thin box in app space (z is height) must stand upright in AR (y is height)
        val t = ArModels.solid(Solids.mesh(SolidKind.CUBOID, mapOf("a" to 1.0, "b" to 1.0, "c" to 4.0)))
        val (lo, hi) = t.bounds()
        assertEquals(ArModels.DEFAULT_SIZE, (hi[1] - lo[1]).toDouble(), 1e-5)
        assertEquals(ArModels.DEFAULT_SIZE / 4, (hi[0] - lo[0]).toDouble(), 1e-5)
    }

    @Test fun everyMoleculeHasAtomsAndBondsInCpkColours() {
        for (m in Molecules.all) {
            val t = ArModels.molecule(m)
            checkFitted(t, ArModels.DEFAULT_SIZE)
            val colours = (0 until t.vertexCount).map { i -> Triple(t.colors[4 * i], t.colors[4 * i + 1], t.colors[4 * i + 2]) }.toSet()
            for (e in m.atoms.map { it.element }.toSet()) {
                val rgba = ArModels.rgba(e.color)
                assertTrue("${m.id} ${e.symbol}", colours.any { abs(it.first - rgba[0]) < 1e-6 && abs(it.second - rgba[1]) < 1e-6 && abs(it.third - rgba[2]) < 1e-6 })
            }
        }
    }

    @Test fun sphereAndCylinderAreClosedAndSmooth() {
        val b = TriBuilder(); b.sphere(V3(0.0, 0.0, 0.0), 1.0, floatArrayOf(1f, 0f, 0f, 1f), seg = 16)
        val s = b.build(2.0)
        // smooth sphere normals are radial: n ≈ (p − centre)/r with centre (0, 1, 0)
        for (i in 0 until s.vertexCount) {
            val p = V3(s.positions[3 * i].toDouble(), s.positions[3 * i + 1] - 1.0, s.positions[3 * i + 2].toDouble())
            assertEquals(1.0, p.norm, 1e-5)
            assertEquals(1.0, p dot V3(s.normals[3 * i].toDouble(), s.normals[3 * i + 1].toDouble(), s.normals[3 * i + 2].toDouble()), 1e-4)
        }
        val c = TriBuilder().apply { cylinder(V3(0.0, 0.0, 0.0), V3(0.0, 0.0, 1.0), 0.1, floatArrayOf(1f, 1f, 1f, 1f), seg = 12) }.build(1.0)
        assertEquals(24, c.triangleCount)
    }
}
