package com.nibrascode.mathphysics.engine.ar

import com.nibrascode.mathphysics.engine.science.Element
import com.nibrascode.mathphysics.engine.science.Molecule
import com.nibrascode.mathphysics.engine.three.Mesh
import com.nibrascode.mathphysics.engine.three.V3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * A triangle soup ready for a GL vertex buffer: 3 floats of position, 3 of normal and 4 of colour
 * per vertex, in AR world orientation (y up, metres). Built at runtime from the app's own meshes,
 * so no glTF/GLB assets ship with the APK.
 */
class TriMesh(val positions: FloatArray, val normals: FloatArray, val colors: FloatArray) {
    val vertexCount: Int get() = positions.size / 3
    val triangleCount: Int get() = vertexCount / 3

    fun bounds(): Pair<FloatArray, FloatArray> {
        val lo = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE); val hi = floatArrayOf(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (i in 0 until vertexCount) for (k in 0..2) { val v = positions[3 * i + k]; if (v < lo[k]) lo[k] = v; if (v > hi[k]) hi[k] = v }
        return lo to hi
    }

    /** Interleaved position, normal, colour (10 floats per vertex). */
    fun interleaved(): FloatArray {
        val out = FloatArray(vertexCount * 10)
        for (i in 0 until vertexCount) {
            System.arraycopy(positions, 3 * i, out, 10 * i, 3); System.arraycopy(normals, 3 * i, out, 10 * i + 3, 3); System.arraycopy(colors, 4 * i, out, 10 * i + 6, 4)
        }
        return out
    }
}

/** Collects triangles in the app's z-up model space, then converts to y-up and fits a size. */
class TriBuilder {
    private val p = ArrayList<V3>(); private val n = ArrayList<V3>(); private val c = ArrayList<FloatArray>()

    fun tri(a: V3, b: V3, d: V3, na: V3, nb: V3, nd: V3, rgba: FloatArray) {
        p.add(a); p.add(b); p.add(d); n.add(na.unit()); n.add(nb.unit()); n.add(nd.unit()); repeat(3) { c.add(rgba) }
    }

    /** Flat-shaded triangle; normal from the winding (counter-clockwise = front). */
    fun flat(a: V3, b: V3, d: V3, rgba: FloatArray) {
        val nn = (b - a) cross (d - a)
        if (nn.norm < 1e-12) return
        tri(a, b, d, nn, nn, nn, rgba)
    }

    /** Every polygon face of [mesh], fan-triangulated and flat-shaded; flipped if the mesh is wound inward. */
    fun mesh(mesh: Mesh, rgba: FloatArray) {
        val outward = mesh.volume() >= 0
        for (f in mesh.faces) {
            if (f.idx.size < 3) continue
            val vs = f.idx.map { mesh.vertices[it] }
            if (vs.any { !it.isFinite }) continue
            for (k in 1 until vs.size - 1) if (outward) flat(vs[0], vs[k], vs[k + 1], rgba) else flat(vs[0], vs[k + 1], vs[k], rgba)
        }
    }

    fun sphere(centre: V3, r: Double, rgba: FloatArray, seg: Int = 18) {
        val rings = seg / 2
        fun pt(i: Int, j: Int): V3 { val th = PI * i / rings; val ph = 2 * PI * j / seg; return V3(sin(th) * cos(ph), sin(th) * sin(ph), cos(th)) }
        for (i in 0 until rings) for (j in 0 until seg) {
            val a = pt(i, j); val b = pt(i + 1, j); val d = pt(i + 1, j + 1); val e = pt(i, j + 1)
            if (i != 0) tri(centre + a * r, centre + b * r, centre + e * r, a, b, e, rgba)
            if (i != rings - 1) tri(centre + e * r, centre + b * r, centre + d * r, e, b, d, rgba)
        }
    }

    fun cylinder(from: V3, to: V3, r: Double, rgba: FloatArray, seg: Int = 12) {
        val axis = to - from
        if (axis.norm < 1e-9) return
        val w = axis.unit()
        val u = (w cross (if (abs(w.z) < 0.9) V3(0.0, 0.0, 1.0) else V3(1.0, 0.0, 0.0))).unit(); val v = w cross u
        for (j in 0 until seg) {
            val a0 = 2 * PI * j / seg; val a1 = 2 * PI * (j + 1) / seg
            val n0 = u * cos(a0) + v * sin(a0); val n1 = u * cos(a1) + v * sin(a1)
            tri(from + n0 * r, from + n1 * r, to + n1 * r, n0, n1, n1, rgba)
            tri(from + n0 * r, to + n1 * r, to + n0 * r, n0, n1, n0, rgba)
        }
    }

    /**
     * Converts to AR orientation (app z-up → y-up: (x, y, z) ↦ (x, z, −y)), scales so the largest
     * extent is [size] metres, centres it horizontally and rests it on y = 0.
     */
    fun build(size: Double): TriMesh {
        require(p.isNotEmpty()) { "empty mesh" }
        fun conv(v: V3) = V3(v.x, v.z, -v.y)
        val q = p.map(::conv); val nq = n.map(::conv)
        val lo = V3(q.minOf { it.x }, q.minOf { it.y }, q.minOf { it.z }); val hi = V3(q.maxOf { it.x }, q.maxOf { it.y }, q.maxOf { it.z })
        val ext = max(hi.x - lo.x, max(hi.y - lo.y, hi.z - lo.z)).coerceAtLeast(1e-9)
        val s = size / ext
        val off = V3(-(lo.x + hi.x) / 2, -lo.y, -(lo.z + hi.z) / 2)
        val pos = FloatArray(q.size * 3); val nor = FloatArray(q.size * 3); val col = FloatArray(q.size * 4)
        q.forEachIndexed { i, v -> val w = (v + off) * s; pos[3 * i] = w.x.toFloat(); pos[3 * i + 1] = w.y.toFloat(); pos[3 * i + 2] = w.z.toFloat() }
        nq.forEachIndexed { i, v -> nor[3 * i] = v.x.toFloat(); nor[3 * i + 1] = v.y.toFloat(); nor[3 * i + 2] = v.z.toFloat() }
        c.forEachIndexed { i, rgba -> System.arraycopy(rgba, 0, col, 4 * i, 4) }
        return TriMesh(pos, nor, col)
    }
}

object ArModels {
    /** Default real-world size of a placed model: about the size of a mug. */
    const val DEFAULT_SIZE = 0.18

    fun rgba(argb: Long): FloatArray = floatArrayOf(((argb shr 16) and 0xFF) / 255f, ((argb shr 8) and 0xFF) / 255f, (argb and 0xFF) / 255f, 1f)

    fun solid(mesh: Mesh, argb: Long = 0xFFD4A64A, size: Double = DEFAULT_SIZE): TriMesh = TriBuilder().apply { mesh(mesh, rgba(argb)) }.build(size)

    /** Ball-and-stick model with the same radii and CPK colours as the 3D molecule view. */
    fun molecule(m: Molecule, size: Double = DEFAULT_SIZE): TriMesh {
        val b = TriBuilder()
        fun r(e: Element) = 0.16 + e.covalent * 0.32
        m.atoms.forEach { a -> b.sphere(a.pos, r(a.element), rgba(a.element.color)) }
        m.bonds.forEach { bond ->
            val pa = m.atoms[bond.a].pos; val pb = m.atoms[bond.b].pos; val mid = (pa + pb) * 0.5
            val rad = if (bond.order == 1) 0.075 else 0.06
            b.cylinder(pa, mid, rad, rgba(m.atoms[bond.a].element.color)); b.cylinder(mid, pb, rad, rgba(m.atoms[bond.b].element.color))
        }
        return b.build(size)
    }
}
