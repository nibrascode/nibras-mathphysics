package com.nibrascode.mathphysics

import androidx.compose.ui.graphics.Color
import com.nibrascode.mathphysics.engine.three.*
import com.nibrascode.mathphysics.ui.three.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.*

class Render3DTest {
    private val cam = Camera(yaw = 0.7, pitch = 0.45, distance = 9.0)
    private val params = mapOf(
        SolidKind.CUBE to mapOf("a" to 2.0), SolidKind.CUBOID to mapOf("a" to 2.0, "b" to 1.5, "c" to 1.2), SolidKind.SPHERE to mapOf("r" to 1.0),
        SolidKind.HEMISPHERE to mapOf("r" to 1.0), SolidKind.CYLINDER to mapOf("r" to 1.0, "h" to 2.0), SolidKind.CONE to mapOf("r" to 1.0, "h" to 2.0),
        SolidKind.FRUSTUM to mapOf("R" to 1.6, "r" to 1.0, "h" to 2.0), SolidKind.PYRAMID to mapOf("a" to 2.0, "b" to 1.5, "h" to 2.0),
        SolidKind.PRISM to mapOf("n" to 6.0, "a" to 1.0, "h" to 2.0), SolidKind.TETRAHEDRON to mapOf("a" to 2.0), SolidKind.OCTAHEDRON to mapOf("a" to 2.0),
        SolidKind.TORUS to mapOf("R" to 2.0, "r" to 0.8), SolidKind.ELLIPSOID to mapOf("a" to 1.5, "b" to 1.0, "c" to 0.8), SolidKind.CAPSULE to mapOf("r" to 0.8, "h" to 1.5),
    )

    @Test fun everySolidFacePointsOutwardSoCullingIsSafe() {
        for ((kind, p) in params) {
            val m = Solids.mesh(kind, p, 48)
            val (lo, hi) = m.bounds(); val centre = (lo + hi) * 0.5
            m.faces.forEach { f ->
                val n = Normals.raw(m, f.idx)
                if (n.norm < 1e-12) return@forEach
                val c = f.idx.fold(V3.ZERO) { a, i -> a + m.vertices[i] } * (1.0 / f.idx.size)
                val ref = if (kind == SolidKind.TORUS) { val R = p["R"]!!; val k = hypot(c.x, c.y).coerceAtLeast(1e-9); V3(c.x / k * R, c.y / k * R, 0.0) } else centre
                assertTrue("$kind face points inward", (n dot (c - ref)) > -1e-9)
            }
        }
    }

    @Test fun cullingDrawsAboutHalfTheFacesAndListIsSortedFarToNear() {
        val m = Solids.mesh(SolidKind.SPHERE, mapOf("r" to 1.0), 64)
        val open = Render3D.build(Scene(meshes = listOf(SceneMesh(m, Color.Red))), cam, 1000f, 800f, 2.5f)
        val culled = Render3D.build(Scene(meshes = listOf(SceneMesh(m, Color.Red, closed = true))), cam, 1000f, 800f, 2.5f)
        assertEquals(m.faces.size, open.items.size)
        assertTrue(culled.items.size in (m.faces.size * 0.4).toInt()..(m.faces.size * 0.62).toInt())
        assertTrue(culled.items.zipWithNext().all { it.first.depth >= it.second.depth })
    }

    @Test fun lightingHasDiffuseFalloffSpecularAndStaysInGamut() {
        val key = Lighting.key(cam); val fill = Lighting.fill(cam)
        val v = (Lighting.eye(cam)).unit()
        val base = Color(0xFF5C8DD6)
        val lit = Lighting.shade(base, key, v, key, fill, Material.MATTE)
        val away = Lighting.shade(base, -key, -key, key, fill, Material.MATTE) // facing away from the key light
        assertTrue(Lighting.luminance(lit) > Lighting.luminance(away) + 0.2f)
        val h = (key + v).unit()
        val glossy = Lighting.shade(base, h, v, key, fill, Material.GLOSSY); val matte = Lighting.shade(base, h, v, key, fill, Material.MATTE)
        assertTrue(Lighting.luminance(glossy) > Lighting.luminance(matte))
        for (c in listOf(lit, away, glossy, matte)) for (x in listOf(c.red, c.green, c.blue)) assertTrue(x in 0f..1f)
        // the key light sits above the floor and the eye formula matches the camera transform
        assertTrue(key.z > 0.7)
        assertEquals(0.0, cam.toView(Lighting.eye(cam)).norm, 1e-9)
    }

    @Test fun smoothNormalsKeepCreasesAndRoundCurvedSurfaces() {
        val box = Meshes.box(1.0, 1.0, 1.0)
        val g = Normals.compute(box, smooth = true)
        // every corner normal of a box equals its face normal (90° creases stay sharp)
        box.faces.forEachIndexed { fi, f -> for (k in f.idx.indices) assertEquals(1.0, g.cornerNormal!![g.cornerStart[fi] + k] dot g.faceNormal[fi], 1e-9) }
        val s = Solids.mesh(SolidKind.SPHERE, mapOf("r" to 1.0), 32)
        val gs = Normals.compute(s, smooth = true)
        s.faces.forEachIndexed { fi, f -> for (k in f.idx.indices) { val p = s.vertices[f.idx[k]]; assertEquals(1.0, gs.cornerNormal!![gs.cornerStart[fi] + k] dot p.unit(), 0.02) } }
    }

    @Test fun shadowsFallOnTheFloorAwayFromTheLight() {
        val ball = SceneBall(V3(0.0, 0.0, 1.0), 0.3, Color.Red)
        val floor = Scenes3D.floor(-2.0, 2.0, -2.0, 2.0, 0.0)
        val dl = Render3D.build(Scene(balls = listOf(ball), floor = listOf(floor)), cam, 1000f, 800f, 2.5f)
        assertTrue(dl.shadows.isNotEmpty())
        assertTrue(dl.shadows.all { it.alpha in 0.01f..0.3f })
        val p = Shadows.onPlane(ball.center, Lighting.key(cam), 0.0)
        assertEquals(0.0, p.z, 1e-12)
        assertTrue(((p - V3(0.0, 0.0, 0.0)) dot Lighting.key(cam)) < 0) // shadow is displaced away from the light
        val hull = Shadows.hull(doubleArrayOf(0.0, 1.0, 1.0, 0.0, 0.5), doubleArrayOf(0.0, 0.0, 1.0, 1.0, 0.5))
        assertEquals(4, hull.size) // the interior point is dropped
        // no floor and no shadow plane: no shadows
        assertTrue(Render3D.build(Scene(balls = listOf(ball)), cam, 1000f, 800f, 2.5f).shadows.isEmpty())
    }

    @Test fun arrowsGetShadedConeHeadsAndLabels() {
        val dl = Render3D.build(Scene(arrows = listOf(SceneArrow(V3.ZERO, V3(1.5, 0.0, 0.0), Color.Blue, "v"))), cam, 1000f, 800f, 2.5f, Detail.FAST)
        assertTrue(dl.items.count { it is PolyOp } >= 3) // visible side of the culled cone head
        assertTrue(dl.items.count { it is SegOp } >= 5) // long shafts are split for correct depth order
        assertEquals("v", dl.labels.single().text)
    }

    @Test fun helpersMorphAndColour() {
        val a = Meshes.box(1.0, 1.0, 1.0); val b = Meshes.box(2.0, 2.0, 2.0)
        val mid = lerpMesh(a, b, 0.5)
        assertEquals(0.75, mid.vertices[6].x, 1e-12)
        assertTrue(lerpMesh(a, Meshes.pyramid(1.0, 1.0, 1.0), 0.5).vertices.size == 5) // different layout: no morph
        val s = Plot3D.surface("x*y", 1.0, 8).heightColored()
        assertTrue(s.faces.all { it.color != 0 })
        assertEquals(Color(0xFF2B4C9B), palette(HeightPalette, 0.0))
        assertEquals(0xFF336699.toInt(), Color(0xFF336699).toArgbInt())
        // the planet texture mixes ocean, land and ice faces
        assertTrue(Scenes3D.planet(1.0, 0.0).faces.map { it.color }.toSet().size == 3)
    }
}
