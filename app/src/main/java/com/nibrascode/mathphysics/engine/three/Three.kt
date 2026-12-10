package com.nibrascode.mathphysics.engine.three

import com.nibrascode.mathphysics.engine.core.*
import kotlin.math.*

/**
 * Lightweight 3D toolkit: vectors, rotation, perspective projection, mesh generation for solids,
 * surfaces and curves, and a painter's-algorithm renderer model. Rendering itself happens on a
 * Compose Canvas in the UI layer; everything here is pure Kotlin and unit-testable.
 */
data class V3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Double) = V3(x * s, y * s, z * s)
    operator fun unaryMinus() = V3(-x, -y, -z)
    infix fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val norm get() = sqrt(x * x + y * y + z * z)
    fun unit(): V3 { val n = norm; return if (n == 0.0) this else this * (1 / n) }
    val isFinite get() = x.isFinite() && y.isFinite() && z.isFinite()
    companion object { val ZERO = V3(0.0, 0.0, 0.0); val X = V3(1.0, 0.0, 0.0); val Y = V3(0.0, 1.0, 0.0); val Z = V3(0.0, 0.0, 1.0) }
}

/** Camera orbiting the origin: [yaw] around the world z axis, [pitch] above the xy plane. */
data class Camera(val yaw: Double = 0.7, val pitch: Double = 0.45, val distance: Double = 6.0, val fov: Double = 0.9, val pan: Pair<Double, Double> = 0.0 to 0.0) {
    private val cy = cos(yaw); private val sy = sin(yaw); private val cp = cos(pitch); private val sp = sin(pitch)
    /** World → camera coordinates (camera looks along −z_cam; world z is up). */
    fun toView(p: V3): V3 {
        val x1 = p.x * cy + p.y * sy
        val y1 = -p.x * sy + p.y * cy
        // y1 points away from viewer before tilt; z is up. A positive pitch lifts the camera above the xy plane, so
        // points with larger z come nearer and far points (larger y1) rise on screen (1.0.x had the sign flipped and
        // showed every scene from below).
        val yv = p.z * cp + y1 * sp
        val zv = -(y1 * cp - p.z * sp)
        return V3(x1, yv, zv - distance)
    }
    /** Projects to normalized screen coordinates (−1..1 range for the visible square), plus depth. */
    fun project(p: V3): V3? {
        val v = toView(p)
        if (v.z >= -1e-3) return null
        val f = 1 / tan(fov / 2)
        return V3(v.x * f / -v.z + pan.first, v.y * f / -v.z + pan.second, -v.z)
    }
    fun rotated(dYaw: Double, dPitch: Double) = copy(yaw = yaw + dYaw, pitch = (pitch + dPitch).coerceIn(-1.5, 1.5))
    fun zoomed(factor: Double) = copy(distance = (distance / factor).coerceIn(1.5, 200.0))
}

data class Face(val idx: IntArray, val color: Int = 0)
data class Mesh(val vertices: List<V3>, val faces: List<Face>, val edges: List<Pair<Int, Int>> = emptyList()) {
    fun bounds(): Pair<V3, V3> {
        val f = vertices.filter { it.isFinite }
        if (f.isEmpty()) return V3.ZERO to V3.ZERO
        return V3(f.minOf { it.x }, f.minOf { it.y }, f.minOf { it.z }) to V3(f.maxOf { it.x }, f.maxOf { it.y }, f.maxOf { it.z })
    }
    /** Signed volume via the divergence theorem (faces must be consistently oriented outward). */
    fun volume(): Double = faces.sumOf { f ->
        var s = 0.0
        for (k in 1 until f.idx.size - 1) s += vertices[f.idx[0]] dot (vertices[f.idx[k]] cross vertices[f.idx[k + 1]])
        s
    } / 6.0
    fun surfaceArea(): Double = faces.sumOf { f ->
        var a = V3.ZERO
        for (k in 1 until f.idx.size - 1) a += (vertices[f.idx[k]] - vertices[f.idx[0]]) cross (vertices[f.idx[k + 1]] - vertices[f.idx[0]])
        a.norm / 2
    }
}

/** Screen-space polygon ready to paint (painter's algorithm: draw in list order). */
data class ProjectedFace(val points: List<V3>, val depth: Double, val shade: Double, val color: Int)

object Renderer {
    private val light = V3(-0.4, -0.5, 0.85).unit()

    fun project(mesh: Mesh, cam: Camera, cull: Boolean = false): List<ProjectedFace> {
        val out = ArrayList<ProjectedFace>(mesh.faces.size)
        val pv = mesh.vertices.map { if (it.isFinite) cam.project(it) else null }
        for (f in mesh.faces) {
            val pts = f.idx.map { pv[it] ?: break }
            if (pts.size != f.idx.size) continue
            val w = f.idx.map { mesh.vertices[it] }
            var n = V3.ZERO
            for (k in 1 until w.size - 1) n += (w[k] - w[0]) cross (w[k + 1] - w[0])
            n = n.unit()
            val centroid = w.fold(V3.ZERO) { a, b -> a + b } * (1.0 / w.size)
            val viewDir = cam.toView(centroid)
            if (cull) {
                // back-face if the screen-space winding is clockwise
                var area = 0.0
                for (k in pts.indices) { val a = pts[k]; val b = pts[(k + 1) % pts.size]; area += a.x * b.y - b.x * a.y }
                if (area < 0) continue
            }
            val shade = 0.35 + 0.65 * abs(n dot light)
            out.add(ProjectedFace(pts, -viewDir.z, shade, f.color))
        }
        out.sortByDescending { it.depth }
        return out
    }
}

// ------------------------------------------------------------------ solids
enum class SolidKind(val params: List<String>, val premium: Boolean = false) {
    CUBE(listOf("a")), CUBOID(listOf("a", "b", "c")), SPHERE(listOf("r")), HEMISPHERE(listOf("r")),
    CYLINDER(listOf("r", "h")), CONE(listOf("r", "h")), FRUSTUM(listOf("R", "r", "h")),
    PYRAMID(listOf("a", "b", "h")), PRISM(listOf("n", "a", "h")), TETRAHEDRON(listOf("a")),
    OCTAHEDRON(listOf("a")), TORUS(listOf("R", "r"), premium = true), ELLIPSOID(listOf("a", "b", "c"), premium = true),
    CAPSULE(listOf("r", "h"), premium = true)
}

data class SolidMeasures(
    val volume: Double, val surfaceArea: Double, val lateralArea: Double?, val baseArea: Double?,
    /** False when no elementary closed form exists (ellipsoid surface): computed numerically. */
    val exactArea: Boolean = true, val extra: Map<String, Double> = emptyMap()
)

object Solids {
    fun measures(kind: SolidKind, p: Map<String, Double>): SolidMeasures {
        fun g(k: String): Double { val v = p[k] ?: throw MathException(ErrorCode.MISSING_VALUE, k); if (!(v > 0) || !v.isFinite()) throw MathException(ErrorCode.ZERO_NOT_ALLOWED, k); return v }
        return when (kind) {
            SolidKind.CUBE -> { val a = g("a"); SolidMeasures(a * a * a, 6 * a * a, 4 * a * a, a * a, extra = mapOf("d" to a * sqrt(3.0))) }
            SolidKind.CUBOID -> { val a = g("a"); val b = g("b"); val c = g("c")
                SolidMeasures(a * b * c, 2 * (a * b + b * c + a * c), 2 * c * (a + b), a * b, extra = mapOf("d" to sqrt(a * a + b * b + c * c))) }
            SolidKind.SPHERE -> { val r = g("r"); SolidMeasures(4.0 / 3 * PI * r * r * r, 4 * PI * r * r, null, null) }
            SolidKind.HEMISPHERE -> { val r = g("r"); SolidMeasures(2.0 / 3 * PI * r * r * r, 3 * PI * r * r, 2 * PI * r * r, PI * r * r) }
            SolidKind.CYLINDER -> { val r = g("r"); val h = g("h"); SolidMeasures(PI * r * r * h, 2 * PI * r * (r + h), 2 * PI * r * h, PI * r * r) }
            SolidKind.CONE -> { val r = g("r"); val h = g("h"); val l = hypot(r, h)
                SolidMeasures(PI * r * r * h / 3, PI * r * (r + l), PI * r * l, PI * r * r, extra = mapOf("l" to l)) }
            SolidKind.FRUSTUM -> { val R = g("R"); val r = g("r"); val h = g("h"); val l = hypot(R - r, h)
                SolidMeasures(PI * h * (R * R + R * r + r * r) / 3, PI * (R + r) * l + PI * (R * R + r * r), PI * (R + r) * l, PI * R * R, extra = mapOf("l" to l)) }
            SolidKind.PYRAMID -> { val a = g("a"); val b = g("b"); val h = g("h")
                val sa = hypot(h, b / 2); val sb = hypot(h, a / 2) // slant heights of faces on sides a and b
                val lat = a * sa + b * sb
                SolidMeasures(a * b * h / 3, lat + a * b, lat, a * b, extra = mapOf("e" to sqrt(h * h + (a * a + b * b) / 4))) }
            SolidKind.PRISM -> { val n = g("n"); if (n < 3 || n != floor(n) || n > 100) throw MathException(ErrorCode.INVALID_INPUT, "n")
                val a = g("a"); val h = g("h"); val base = n * a * a / (4 * tan(PI / n))
                SolidMeasures(base * h, 2 * base + n * a * h, n * a * h, base) }
            SolidKind.TETRAHEDRON -> { val a = g("a"); SolidMeasures(a * a * a / (6 * sqrt(2.0)), sqrt(3.0) * a * a, null, sqrt(3.0) / 4 * a * a, extra = mapOf("h" to a * sqrt(2.0 / 3))) }
            SolidKind.OCTAHEDRON -> { val a = g("a"); SolidMeasures(sqrt(2.0) / 3 * a * a * a, 2 * sqrt(3.0) * a * a, null, null) }
            SolidKind.TORUS -> { val R = g("R"); val r = g("r"); if (r >= R) throw MathException(ErrorCode.INVALID_INPUT, "r < R")
                SolidMeasures(2 * PI * PI * R * r * r, 4 * PI * PI * R * r, null, null) }
            SolidKind.ELLIPSOID -> { val a = g("a"); val b = g("b"); val c = g("c")
                SolidMeasures(4.0 / 3 * PI * a * b * c, ellipsoidArea(a, b, c), null, null, exactArea = a == b && b == c) }
            SolidKind.CAPSULE -> { val r = g("r"); val h = g("h")
                SolidMeasures(PI * r * r * (4.0 / 3 * r + h), 2 * PI * r * (2 * r + h), 2 * PI * r * h, null) }
        }
    }

    /**
     * Ellipsoid surface area (no elementary closed form): midpoint rule in the periodic angle u (spectrally
     * accurate) and Richardson-extrapolated midpoint rule in v.
     */
    fun ellipsoidArea(a: Double, b: Double, c: Double): Double {
        fun area(nu: Int, nv: Int): Double {
            var s = 0.0
            for (j in 0 until nv) {
                val v = PI * (j + 0.5) / nv
                val sv = sin(v); val cv = cos(v)
                for (i in 0 until nu) {
                    val u = 2 * PI * (i + 0.5) / nu
                    val nx = b * c * sv * sv * cos(u); val ny = a * c * sv * sv * sin(u); val nz = a * b * sv * cv
                    s += sqrt(nx * nx + ny * ny + nz * nz)
                }
            }
            return s * (2 * PI / nu) * (PI / nv)
        }
        val s1 = area(256, 160); val s2 = area(256, 320)
        return (4 * s2 - s1) / 3
    }

    fun mesh(kind: SolidKind, p: Map<String, Double>, seg: Int = 32): Mesh = when (kind) {
        SolidKind.CUBE -> Meshes.box(p["a"]!!, p["a"]!!, p["a"]!!)
        SolidKind.CUBOID -> Meshes.box(p["a"]!!, p["b"]!!, p["c"]!!)
        SolidKind.SPHERE -> Meshes.parametric(seg, seg / 2, 0.0, 2 * PI, 0.0, PI) { u, v -> V3(sin(v) * cos(u), sin(v) * sin(u), cos(v)) * p["r"]!! }
        SolidKind.HEMISPHERE -> Meshes.merge(
            Meshes.parametric(seg, seg / 4, 0.0, 2 * PI, 0.0, PI / 2) { u, v -> V3(sin(v) * cos(u), sin(v) * sin(u), cos(v)) * p["r"]!! },
            Meshes.disk(p["r"]!!, 0.0, seg, down = true))
        SolidKind.CYLINDER -> Meshes.frustum(p["r"]!!, p["r"]!!, p["h"]!!, seg)
        SolidKind.CONE -> Meshes.frustum(p["r"]!!, 0.0, p["h"]!!, seg)
        SolidKind.FRUSTUM -> Meshes.frustum(p["R"]!!, p["r"]!!, p["h"]!!, seg)
        SolidKind.PYRAMID -> Meshes.pyramid(p["a"]!!, p["b"]!!, p["h"]!!)
        SolidKind.PRISM -> Meshes.prism(p["n"]!!.toInt(), p["a"]!!, p["h"]!!)
        SolidKind.TETRAHEDRON -> Meshes.tetrahedron(p["a"]!!)
        SolidKind.OCTAHEDRON -> Meshes.octahedron(p["a"]!!)
        SolidKind.TORUS -> Meshes.parametric(seg, seg / 2, 0.0, 2 * PI, 0.0, 2 * PI) { u, v ->
            val R = p["R"]!!; val r = p["r"]!!; V3((R + r * cos(v)) * cos(u), (R + r * cos(v)) * sin(u), -r * sin(v)) }
        SolidKind.ELLIPSOID -> Meshes.parametric(seg, seg / 2, 0.0, 2 * PI, 0.0, PI) { u, v -> V3(p["a"]!! * sin(v) * cos(u), p["b"]!! * sin(v) * sin(u), p["c"]!! * cos(v)) }
        SolidKind.CAPSULE -> {
            val r = p["r"]!!; val h = p["h"]!!
            Meshes.parametric(seg, seg, 0.0, 2 * PI, 0.0, PI) { u, v ->
                val z = if (v < PI / 2) h / 2 + r * cos(v) else -h / 2 + r * cos(v)
                V3(r * sin(v) * cos(u), r * sin(v) * sin(u), z)
            }
        }
    }
}

object Meshes {
    fun merge(vararg ms: Mesh): Mesh {
        val v = ArrayList<V3>(); val f = ArrayList<Face>(); val e = ArrayList<Pair<Int, Int>>()
        for (m in ms) { val o = v.size; v.addAll(m.vertices); m.faces.forEach { f.add(Face(IntArray(it.idx.size) { k -> it.idx[k] + o }, it.color)) }; m.edges.forEach { e.add(it.first + o to it.second + o) } }
        return Mesh(v, f, e)
    }

    /** Axis-aligned box centred at the origin, outward-oriented faces. */
    fun box(a: Double, b: Double, c: Double): Mesh {
        val x = a / 2; val y = b / 2; val z = c / 2
        val v = listOf(V3(-x, -y, -z), V3(x, -y, -z), V3(x, y, -z), V3(-x, y, -z), V3(-x, -y, z), V3(x, -y, z), V3(x, y, z), V3(-x, y, z))
        val f = listOf(intArrayOf(0, 3, 2, 1), intArrayOf(4, 5, 6, 7), intArrayOf(0, 1, 5, 4), intArrayOf(1, 2, 6, 5), intArrayOf(2, 3, 7, 6), intArrayOf(3, 0, 4, 7)).map { Face(it) }
        return Mesh(v, f, listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 4 to 5, 5 to 6, 6 to 7, 7 to 4, 0 to 4, 1 to 5, 2 to 6, 3 to 7))
    }

    fun disk(r: Double, z: Double, seg: Int, down: Boolean): Mesh {
        val v = ArrayList<V3>(); v.add(V3(0.0, 0.0, z))
        for (i in 0 until seg) { val t = 2 * PI * i / seg; v.add(V3(r * cos(t), r * sin(t), z)) }
        val f = (0 until seg).map { i -> val a = 1 + i; val b = 1 + (i + 1) % seg; Face(if (down) intArrayOf(0, b, a) else intArrayOf(0, a, b)) }
        return Mesh(v, f)
    }

    /** Frustum (cylinder when R1 = R2, cone when R2 = 0) from z = −h/2 to h/2. */
    fun frustum(r1: Double, r2: Double, h: Double, seg: Int): Mesh {
        val v = ArrayList<V3>(); val f = ArrayList<Face>()
        for (i in 0 until seg) { val t = 2 * PI * i / seg; v.add(V3(r1 * cos(t), r1 * sin(t), -h / 2)); v.add(V3(r2 * cos(t), r2 * sin(t), h / 2)) }
        for (i in 0 until seg) { val j = (i + 1) % seg; f.add(Face(intArrayOf(2 * i, 2 * j, 2 * j + 1, 2 * i + 1))) }
        var m = Mesh(v, f, (0 until seg step max(1, seg / 8)).map { 2 * it to 2 * it + 1 })
        m = merge(m, disk(r1, -h / 2, seg, down = true))
        if (r2 > 0) m = merge(m, disk(r2, h / 2, seg, down = false))
        return m
    }

    fun pyramid(a: Double, b: Double, h: Double): Mesh {
        val x = a / 2; val y = b / 2; val z0 = -h / 3
        val v = listOf(V3(-x, -y, z0), V3(x, -y, z0), V3(x, y, z0), V3(-x, y, z0), V3(0.0, 0.0, z0 + h))
        val f = listOf(intArrayOf(0, 3, 2, 1), intArrayOf(0, 1, 4), intArrayOf(1, 2, 4), intArrayOf(2, 3, 4), intArrayOf(3, 0, 4)).map { Face(it) }
        return Mesh(v, f, listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 0 to 4, 1 to 4, 2 to 4, 3 to 4))
    }

    /** Right prism over a regular n-gon with side [a]. */
    fun prism(n: Int, a: Double, h: Double): Mesh {
        val R = a / (2 * sin(PI / n))
        val v = ArrayList<V3>()
        for (i in 0 until n) { val t = 2 * PI * i / n; v.add(V3(R * cos(t), R * sin(t), -h / 2)) }
        for (i in 0 until n) { val t = 2 * PI * i / n; v.add(V3(R * cos(t), R * sin(t), h / 2)) }
        val f = ArrayList<Face>()
        f.add(Face(IntArray(n) { n - 1 - it }))
        f.add(Face(IntArray(n) { n + it }))
        for (i in 0 until n) { val j = (i + 1) % n; f.add(Face(intArrayOf(i, j, n + j, n + i))) }
        val e = (0 until n).flatMap { i -> val j = (i + 1) % n; listOf(i to j, n + i to n + j, i to n + i) }
        return Mesh(v, f, e)
    }

    fun tetrahedron(a: Double): Mesh {
        val s = a / (2 * sqrt(2.0))
        val v = listOf(V3(s, s, s), V3(s, -s, -s), V3(-s, s, -s), V3(-s, -s, s))
        val f = listOf(intArrayOf(0, 1, 2), intArrayOf(0, 3, 1), intArrayOf(0, 2, 3), intArrayOf(1, 3, 2)).map { Face(it) }
        return Mesh(v, f, listOf(0 to 1, 0 to 2, 0 to 3, 1 to 2, 1 to 3, 2 to 3))
    }

    fun octahedron(a: Double): Mesh {
        val s = a / sqrt(2.0)
        val v = listOf(V3(s, 0.0, 0.0), V3(-s, 0.0, 0.0), V3(0.0, s, 0.0), V3(0.0, -s, 0.0), V3(0.0, 0.0, s), V3(0.0, 0.0, -s))
        val f = listOf(intArrayOf(0, 2, 4), intArrayOf(2, 1, 4), intArrayOf(1, 3, 4), intArrayOf(3, 0, 4), intArrayOf(2, 0, 5), intArrayOf(1, 2, 5), intArrayOf(3, 1, 5), intArrayOf(0, 3, 5)).map { Face(it) }
        return Mesh(v, f)
    }

    /** Grid surface P(u, v), quads oriented by (∂u × ∂v). Non-finite points produce holes. */
    fun parametric(nu: Int, nv: Int, u0: Double, u1: Double, v0: Double, v1: Double, p: (Double, Double) -> V3): Mesh {
        val v = ArrayList<V3>((nu + 1) * (nv + 1))
        for (j in 0..nv) for (i in 0..nu) v.add(p(u0 + (u1 - u0) * i / nu, v0 + (v1 - v0) * j / nv))
        val f = ArrayList<Face>()
        for (j in 0 until nv) for (i in 0 until nu) {
            val a = j * (nu + 1) + i; val b = a + 1; val c = a + nu + 2; val d = a + nu + 1
            if (v[a].isFinite && v[b].isFinite && v[c].isFinite && v[d].isFinite) f.add(Face(intArrayOf(a, d, c, b)))
        }
        return Mesh(v, f)
    }

    /** Surface z = f(x, y) on a square domain, with heights coloured by the UI. */
    fun surface(f: (Double, Double) -> Double, xr: Pair<Double, Double>, yr: Pair<Double, Double>, n: Int = 40, zClip: Double = 1e6): Mesh =
        parametric(n, n, xr.first, xr.second, yr.first, yr.second) { x, y ->
            val z = f(x, y); V3(x, y, if (z.isFinite() && abs(z) <= zClip) z else Double.NaN)
        }

    fun curve(p: (Double) -> V3, t0: Double, t1: Double, n: Int = 400): List<V3> = (0..n).map { p(t0 + (t1 - t0) * it / n) }

    /** Open cylinder (no caps) of radius [r] from [a] to [b]: used for bonds, wires and sticks. */
    fun cylinderBetween(a: V3, b: V3, r: Double, seg: Int = 12): Mesh {
        val d = b - a; val len = d.norm
        if (len < 1e-12) return Mesh(emptyList(), emptyList())
        val w = d * (1 / len)
        val ref = if (abs(w.z) < 0.9) V3.Z else V3.X
        val u = (w cross ref).unit(); val v = w cross u
        val verts = ArrayList<V3>(); val faces = ArrayList<Face>()
        for (i in 0 until seg) { val t = 2 * PI * i / seg; val o = u * (r * cos(t)) + v * (r * sin(t)); verts += a + o; verts += b + o }
        for (i in 0 until seg) { val j = (i + 1) % seg; faces += Face(intArrayOf(2 * i, 2 * j, 2 * j + 1, 2 * i + 1)) }
        return Mesh(verts, faces)
    }

    fun helix(radius: Double, z0: Double, z1: Double, turns: Double, n: Int = 300) =
        curve({ t -> V3(radius * cos(2 * PI * turns * t), radius * sin(2 * PI * turns * t), z0 + (z1 - z0) * t) }, 0.0, 1.0, n)
}

/** Expression-driven 3D objects, compiled once for fast sampling. */
object Plot3D {
    fun surface(text: String, range: Double, n: Int = 40, angle: AngleMode = AngleMode.RAD): Mesh {
        val e = Parser.parseExpr(text)
        val extra = e.variables() - setOf("x", "y")
        if (extra.isNotEmpty()) throw MathException(ErrorCode.UNKNOWN_VARIABLE, extra.joinToString())
        val g = Compiler.compile(e, listOf("x", "y"), angle)
        val buf = DoubleArray(2)
        return Meshes.surface({ x, y -> buf[0] = x; buf[1] = y; g(buf) }, -range to range, -range to range, n, zClip = range * 50)
    }

    fun parametricCurve(xs: String, ys: String, zs: String, t0: Double, t1: Double, n: Int = 500): List<V3> {
        val fs = listOf(xs, ys, zs).map { val e = Parser.parseExpr(it); checkVars(e, setOf("t")); Compiler.compile(e, listOf("t")) }
        val b = DoubleArray(1)
        return Meshes.curve({ t -> b[0] = t; V3(fs[0](b), fs[1](b), fs[2](b)) }, t0, t1, n)
    }

    fun parametricSurface(xs: String, ys: String, zs: String, u: Pair<Double, Double>, v: Pair<Double, Double>, n: Int = 36): Mesh {
        val fs = listOf(xs, ys, zs).map { val e = Parser.parseExpr(it); checkVars(e, setOf("u", "v")); Compiler.compile(e, listOf("u", "v")) }
        val b = DoubleArray(2)
        return Meshes.parametric(n, n, u.first, u.second, v.first, v.second) { a, c -> b[0] = a; b[1] = c; V3(fs[0](b), fs[1](b), fs[2](b)) }
    }

    private fun checkVars(e: Expr, allowed: Set<String>) {
        val extra = e.variables() - allowed
        if (extra.isNotEmpty()) throw MathException(ErrorCode.UNKNOWN_VARIABLE, extra.joinToString())
    }
}

// ------------------------------------------------------------------ physics in 3D
data class PointCharge(val q: Double, val pos: V3)

object Fields3D {
    /** Electric field (in units where k = 1) of a set of point charges. */
    fun field(charges: List<PointCharge>, p: V3): V3 = charges.fold(V3.ZERO) { acc, c ->
        val d = p - c.pos; val r = d.norm
        if (r < 1e-9) acc else acc + d * (c.q / (r * r * r))
    }

    /**
     * Field lines seeded on small spheres around positive charges (negative if all charges are negative),
     * traced with RK4 along the normalized field until they hit another charge or leave the box.
     */
    fun fieldLines(charges: List<PointCharge>, perCharge: Int = 14, step: Double = 0.04, maxSteps: Int = 900, box: Double = 4.0): List<List<V3>> {
        val positive = charges.any { it.q > 0 }
        val sources = charges.filter { if (positive) it.q > 0 else it.q < 0 }
        val dir = if (positive) 1.0 else -1.0
        val lines = ArrayList<List<V3>>()
        val golden = PI * (3 - sqrt(5.0))
        for (s in sources) for (k in 0 until perCharge) {
            val zz = 1 - 2 * (k + 0.5) / perCharge; val rr = sqrt(1 - zz * zz); val th = golden * k
            var p = s.pos + V3(rr * cos(th), rr * sin(th), zz) * 0.12
            val line = arrayListOf(p)
            for (i in 0 until maxSteps) {
                fun fdir(x: V3) = field(charges, x).unit() * dir
                val k1 = fdir(p); val k2 = fdir(p + k1 * (step / 2)); val k3 = fdir(p + k2 * (step / 2)); val k4 = fdir(p + k3 * step)
                p = p + (k1 + k2 * 2.0 + k3 * 2.0 + k4) * (step / 6)
                line.add(p)
                if (abs(p.x) > box || abs(p.y) > box || abs(p.z) > box) break
                if (charges.any { it !== s && (p - it.pos).norm < 0.08 }) break
            }
            lines.add(line)
        }
        return lines
    }
}

/** Kepler orbit in 3D from orbital elements (a, e, inclination, ascending node, argument of periapsis). */
object Orbit3D {
    fun points(a: Double, e: Double, incl: Double, node: Double, argPeri: Double, n: Int = 360): List<V3> {
        require(a > 0 && e >= 0 && e < 1)
        return (0..n).map { k ->
            val nu = 2 * PI * k / n
            val r = a * (1 - e * e) / (1 + e * cos(nu))
            rotate(V3(r * cos(nu), r * sin(nu), 0.0), incl, node, argPeri)
        }
    }
    fun rotate(p: V3, incl: Double, node: Double, argPeri: Double): V3 {
        fun rz(v: V3, t: Double) = V3(v.x * cos(t) - v.y * sin(t), v.x * sin(t) + v.y * cos(t), v.z)
        fun rx(v: V3, t: Double) = V3(v.x, v.y * cos(t) - v.z * sin(t), v.y * sin(t) + v.z * cos(t))
        return rz(rx(rz(p, argPeri), incl), node)
    }
    /** Position at time t (fraction of the period) by solving Kepler's equation M = E − e sin E with Newton. */
    fun positionAt(a: Double, e: Double, incl: Double, node: Double, argPeri: Double, fraction: Double): V3 {
        val m = 2 * PI * (fraction - floor(fraction))
        var E = if (e < 0.8) m else PI
        repeat(50) { E -= (E - e * sin(E) - m) / (1 - e * cos(E)) }
        val x = a * (cos(E) - e); val y = a * sqrt(1 - e * e) * sin(E)
        return rotate(V3(x, y, 0.0), incl, node, argPeri)
    }
}

/** Spherical pendulum (bob on a rigid rod of length L, pivot at the origin, hanging along −z). */
class SphericalPendulum(val length: Double, val g: Double = 9.80665) {
    /** State: θ (from the downward vertical), θ′, φ (azimuth), φ′. */
    fun derivative(s: DoubleArray): DoubleArray {
        val th = s[0]; val dth = s[1]; val dph = s[3]
        val sn = sin(th); val cs = cos(th)
        val ddth = sn * cs * dph * dph - g / length * sn
        val ddph = if (abs(sn) < 1e-9) 0.0 else -2 * cs / sn * dth * dph
        return doubleArrayOf(dth, ddth, dph, ddph)
    }
    fun step(s: DoubleArray, h: Double): DoubleArray = com.nibrascode.mathphysics.engine.sim.rk4(s, 0.0, h) { _, y -> derivative(y) }
    fun position(s: DoubleArray) = V3(length * sin(s[0]) * cos(s[2]), length * sin(s[0]) * sin(s[2]), -length * cos(s[0]))
    fun energyPerMass(s: DoubleArray): Double {
        val th = s[0]; val sn = sin(th)
        return 0.5 * length * length * (s[1] * s[1] + sn * sn * s[3] * s[3]) - g * length * cos(th)
    }
    /** Conserved z-component of angular momentum per unit mass. */
    fun lz(s: DoubleArray) = length * length * sin(s[0]).pow(2) * s[3]
}

/** A force in a free-body diagram. */
data class Force3(val label: String, val vector: V3)

object ForceDiagram {
    fun resultant(forces: List<Force3>) = forces.fold(V3.ZERO) { a, f -> a + f.vector }
    /** Direction angles (α, β, γ) of a vector with the x, y, z axes, in radians. */
    fun directionAngles(v: V3): Triple<Double, Double, Double> {
        val n = v.norm; if (n == 0.0) throw MathException(ErrorCode.DIVISION_BY_ZERO)
        return Triple(acos(v.x / n), acos(v.y / n), acos(v.z / n))
    }
}
