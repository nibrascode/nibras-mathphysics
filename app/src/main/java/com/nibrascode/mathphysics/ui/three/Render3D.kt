package com.nibrascode.mathphysics.ui.three

import androidx.compose.ui.graphics.Color
import com.nibrascode.mathphysics.engine.three.*
import kotlin.math.*

/** Surface finish of a mesh: how strong and how tight its specular highlight is. */
enum class Material(val spec: Float, val shininess: Double, val metal: Boolean = false) {
    MATTE(0.04f, 6.0), SATIN(0.22f, 22.0), GLOSSY(0.5f, 60.0), METAL(0.6f, 30.0, metal = true), PLASTIC(0.38f, 38.0)
}

/** Background painted behind a scene. */
enum class Backdrop { STUDIO, SPACE }

/** FULL while idle; FAST while a finger is on the view or the scene is still spinning (no gradients, one shadow layer). */
enum class Detail { FULL, FAST }

// ---------------------------------------------------------------- platform-neutral draw list
/** One paint operation in screen pixels. [depth] is the distance from the camera (painter's algorithm: far first). */
sealed class DrawOp(@JvmField val depth: Double)

/** Filled polygon; when [fill2] is set the fill is a linear gradient from (g0x, g0y) in [fill] to (g1x, g1y) in [fill2]. */
class PolyOp(
    val xs: FloatArray, val ys: FloatArray, val fill: Color, val fill2: Color?,
    val g0x: Float, val g0y: Float, val g1x: Float, val g1y: Float,
    val stroke: Color?, val strokeWidth: Float,
    /** Opaque faces get a 1 px outline in their own fill so anti-aliased neighbours leave no hairline gaps. */
    val seam: Boolean, depth: Double,
) : DrawOp(depth)

/** Line segment with round caps; [core] draws a thinner highlight on top so wires and rods look tubular. */
class SegOp(val ax: Float, val ay: Float, val bx: Float, val by: Float, val color: Color, val width: Float, val core: Color?, depth: Double) : DrawOp(depth)

/** Shaded sphere (a halo only when [glow] and the colour is mostly transparent); ([hx], [hy]) is the highlight offset as a fraction of the radius, towards the key light. */
class BallOp(val cx: Float, val cy: Float, val r: Float, val color: Color, val hx: Float, val hy: Float, val glow: Boolean, depth: Double) : DrawOp(depth)

/** Translucent black polygon on the floor (drawn after the floor, before everything else). */
class ShadowOp(val xs: FloatArray, val ys: FloatArray, val alpha: Float)

/** Soft radial spot under a floating object when the scene has no floor. */
class GroundOp(val xs: FloatArray, val ys: FloatArray, val cx: Float, val cy: Float, val radius: Float, val color: Color)

/** Text drawn last with a halo; [color] Unspecified means "theme label colour". */
class LabelOp(val x: Float, val y: Float, val text: String, val color: Color, val sizeSp: Float)

class DrawList(
    val backdrop: Backdrop, val yaw: Double, val pitch: Double,
    val ground: List<GroundOp>, val floor: List<DrawOp>, val shadows: List<ShadowOp>, val items: List<DrawOp>, val labels: List<LabelOp>,
)

// ---------------------------------------------------------------- lighting
/**
 * Camera-relative three-point lighting: a key light above and to the left of the viewer, a low fill light from the
 * right, a sky/ground hemisphere ambient and a rim term. The key light keeps a fixed elevation so floor shadows
 * always fall behind and to the right of the objects, whichever way the scene is turned.
 */
object Lighting {
    private const val KEY_ELEVATION = 0.95
    fun eye(cam: Camera): V3 {
        val cp = cos(cam.pitch)
        return V3(cam.distance * cp * sin(cam.yaw), -cam.distance * cp * cos(cam.yaw), cam.distance * sin(cam.pitch))
    }
    private fun dir(cam: Camera, towardEye: Double, right: Double, elevation: Double): V3 {
        val sy = sin(cam.yaw); val cy = cos(cam.yaw)
        val hx = towardEye * sy + right * cy; val hy = -towardEye * cy + right * sy
        val n = hypot(hx, hy).coerceAtLeast(1e-9)
        return V3(hx / n * cos(elevation), hy / n * cos(elevation), sin(elevation))
    }
    fun key(cam: Camera) = dir(cam, 0.8, -0.6, KEY_ELEVATION)
    fun fill(cam: Camera) = dir(cam, 0.5, 0.86, 0.25)

    /** Lit colour of a surface with base colour [base], normal [n] and unit direction [v] to the eye. */
    fun shade(base: Color, n: V3, v: V3, key: V3, fill: V3, mat: Material): Color {
        var nn = n
        if ((nn dot v) < 0) nn = -nn // two-sided: open surfaces show their back side lit as well
        val nl = max(0.0, nn dot key); val nf = max(0.0, nn dot fill)
        val hemi = 0.5 + 0.5 * nn.z
        val k = 0.22 + 0.1 * hemi + 0.7 * nl + 0.12 * nf
        val h = (key + v).unit()
        val spec = if (nl > 0) mat.spec * max(0.0, nn dot h).pow(mat.shininess) else 0.0
        val rim = 0.09 * (1 - max(0.0, nn dot v)).pow(3)
        fun ch(c: Float): Float {
            val sc = if (mat.metal) 0.35 + 0.65 * c else 1.0
            return tone(c * k + spec * sc + rim)
        }
        return Color(ch(base.red), ch(base.green), ch(base.blue), base.alpha)
    }
    /** Soft shoulder instead of a hard clip so bright highlights do not band. */
    private fun tone(x: Double): Float = (if (x <= 0.85) x else 0.85 + 0.15 * (1 - exp(-(x - 0.85) / 0.15))).toFloat().coerceIn(0f, 1f)

    fun luminance(c: Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
}

// ---------------------------------------------------------------- normals
/** Per-face normals plus, for smooth meshes, per-corner normals averaged over neighbours within a crease angle. */
internal class MeshGeometry(val faceNormal: Array<V3>, val cornerStart: IntArray, val cornerNormal: Array<V3>?)

internal object Normals {
    private const val CREASE_COS = 0.55 // ≈ 57°: rounder than this is smoothed, sharper stays a hard edge
    private val cache = arrayOfNulls<Pair<Mesh, MeshGeometry>>(32)
    private var next = 0

    @Synchronized
    fun of(mesh: Mesh, smooth: Boolean): MeshGeometry {
        for (e in cache) if (e != null && e.first === mesh && (e.second.cornerNormal != null) == smooth) return e.second
        val g = compute(mesh, smooth)
        cache[next] = mesh to g; next = (next + 1) % cache.size
        return g
    }

    /** Newell normal (robust for degenerate corners such as the apex of a cone). Not normalised. */
    fun raw(mesh: Mesh, idx: IntArray): V3 {
        var nx = 0.0; var ny = 0.0; var nz = 0.0
        for (k in idx.indices) {
            val a = mesh.vertices[idx[k]]; val b = mesh.vertices[idx[(k + 1) % idx.size]]
            nx += (a.y - b.y) * (a.z + b.z); ny += (a.z - b.z) * (a.x + b.x); nz += (a.x - b.x) * (a.y + b.y)
        }
        return V3(nx, ny, nz)
    }

    fun compute(mesh: Mesh, smooth: Boolean): MeshGeometry {
        val nf = mesh.faces.size
        val rawN = Array(nf) { raw(mesh, mesh.faces[it].idx) }
        val faceN = Array(nf) { rawN[it].unit() }
        val start = IntArray(nf + 1)
        for (i in 0 until nf) start[i + 1] = start[i] + mesh.faces[i].idx.size
        if (!smooth) return MeshGeometry(faceN, start, null)
        // weld coincident vertices (parametric seams, poles) so the seam is shaded smoothly too
        val (lo, hi) = mesh.bounds()
        val q = 1e5 / max(max(hi.x - lo.x, hi.y - lo.y), max(hi.z - lo.z, 1e-9))
        val ids = HashMap<Long, Int>()
        val group = IntArray(mesh.vertices.size) { i ->
            val v = mesh.vertices[i]
            if (!v.isFinite) -1 else {
                // grid coordinates in 0..1e5 relative to the bounds: an exact (collision-free) packing
                val key = ((((v.x - lo.x) * q).roundToLong() * 200_003L) + ((v.y - lo.y) * q).roundToLong()) * 200_003L + ((v.z - lo.z) * q).roundToLong()
                ids.getOrPut(key) { ids.size }
            }
        }
        val count = IntArray(ids.size + 1)
        for (f in mesh.faces) for (i in f.idx) if (group[i] >= 0) count[group[i] + 1]++
        for (g in 1 until count.size) count[g] += count[g - 1]
        val fill = count.copyOf(); val adj = IntArray(count.last())
        mesh.faces.forEachIndexed { fi, f -> for (i in f.idx) if (group[i] >= 0) adj[fill[group[i]]++] = fi }
        val corner = Array(start[nf]) { V3.ZERO }
        for (fi in 0 until nf) {
            val f = mesh.faces[fi]; val n0 = faceN[fi]
            for (k in f.idx.indices) {
                val g = group[f.idx[k]]
                if (g < 0) { corner[start[fi] + k] = n0; continue }
                var sx = 0.0; var sy = 0.0; var sz = 0.0
                for (a in count[g] until count[g + 1]) {
                    val o = adj[a]; val n = faceN[o]
                    if ((n dot n0) > CREASE_COS) { val r = rawN[o]; sx += r.x; sy += r.y; sz += r.z }
                }
                val s = V3(sx, sy, sz)
                corner[start[fi] + k] = if (s.norm > 1e-12) s.unit() else n0
            }
        }
        return MeshGeometry(faceN, start, corner)
    }
}

// ---------------------------------------------------------------- shadows
internal object Shadows {
    /** Convex hull (Andrew's monotone chain) of 2D points given as parallel arrays; returns hull indices CCW. */
    fun hull(xs: DoubleArray, ys: DoubleArray): IntArray {
        val n = xs.size
        if (n < 3) return IntArray(n) { it }
        val order = (0 until n).sortedWith(compareBy<Int>({ xs[it] }, { ys[it] }))
        fun cross(o: Int, a: Int, b: Int) = (xs[a] - xs[o]) * (ys[b] - ys[o]) - (ys[a] - ys[o]) * (xs[b] - xs[o])
        val h = IntArray(2 * n); var k = 0
        for (i in order) { while (k >= 2 && cross(h[k - 2], h[k - 1], i) <= 0) k--; h[k++] = i }
        val t = k + 1
        for (j in order.indices.reversed().drop(1)) { val i = order[j]; while (k >= t && cross(h[k - 2], h[k - 1], i) <= 0) k--; h[k++] = i }
        return h.copyOf(max(k - 1, 0))
    }

    /** Projects [p] along the light onto the plane z = [z0]. */
    fun onPlane(p: V3, light: V3, z0: Double): V3 {
        val t = (max(p.z, z0) - z0) / light.z
        return V3(p.x - light.x * t, p.y - light.y * t, z0)
    }
}

// ---------------------------------------------------------------- scene → draw list
object Render3D {
    private const val MAX_SEG = 0.3 // long lines are split so they sort correctly against faces

    /**
     * Projects, lights, shadows and depth-sorts [scene] for a [w]×[h] pixel view. Pure function of its inputs; the
     * Compose viewport and the offline preview renderer both paint the returned list.
     */
    fun build(scene: Scene, cam: Camera, w: Float, h: Float, density: Float, detail: Detail = Detail.FULL): DrawList {
        val s = min(w, h) / 2f; val cx = w / 2f; val cy = h / 2f
        val focal = 1 / tan(cam.fov / 2)
        val eye = Lighting.eye(cam); val key = Lighting.key(cam); val fill = Lighting.fill(cam)
        val lw = density * 0.75f
        val items = ArrayList<DrawOp>(); val floorOps = ArrayList<DrawOp>()
        val shadows = ArrayList<ShadowOp>(); val ground = ArrayList<GroundOp>(); val labels = ArrayList<LabelOp>()
        val full = detail == Detail.FULL
        fun sx(p: V3) = cx + (p.x * s).toFloat()
        fun sy(p: V3) = cy - (p.y * s).toFloat()

        fun addMesh(m: SceneMesh, out: MutableList<DrawOp>, isFloor: Boolean) {
            val mesh = m.mesh
            val smooth = m.smooth && !m.edges && !isFloor
            val geo = Normals.of(mesh, smooth)
            val proj = arrayOfNulls<V3>(mesh.vertices.size)
            for (i in mesh.vertices.indices) { val v = mesh.vertices[i]; if (v.isFinite) proj[i] = cam.project(v) }
            mesh.faces.forEachIndexed { fi, f ->
                val idx = f.idx
                val n = idx.size
                if (n < 3) return@forEachIndexed
                var ok = true
                for (i in idx) if (proj[i] == null) { ok = false; break }
                if (!ok) return@forEachIndexed
                var c = V3.ZERO
                for (i in idx) c += mesh.vertices[i]
                c *= 1.0 / n
                val fn = geo.faceNormal[fi]
                if (fn.norm == 0.0) return@forEachIndexed
                val toEye = eye - c
                if (m.closed && (fn dot toEye) < 0) return@forEachIndexed
                val base = if (f.color != 0) Color(f.color).let { it.copy(alpha = it.alpha * m.alpha) } else m.color.copy(alpha = m.alpha * m.color.alpha)
                val xs = FloatArray(n) { sx(proj[idx[it]]!!) }; val ys = FloatArray(n) { sy(proj[idx[it]]!!) }
                var fillC: Color; var fill2: Color? = null
                var g0x = 0f; var g0y = 0f; var g1x = 0f; var g1y = 0f
                val cn = geo.cornerNormal
                if (cn != null) {
                    var r = 0f; var g = 0f; var b = 0f
                    var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE; var loC = base; var hiC = base; var loK = 0; var hiK = 0
                    for (k in 0 until n) {
                        val vtx = mesh.vertices[idx[k]]
                        val col = Lighting.shade(base, cn[geo.cornerStart[fi] + k], (eye - vtx).unit(), key, fill, m.material)
                        r += col.red; g += col.green; b += col.blue
                        val l = Lighting.luminance(col)
                        if (l < lo) { lo = l; loC = col; loK = k }
                        if (l > hi) { hi = l; hiC = col; hiK = k }
                    }
                    fillC = Color(r / n, g / n, b / n, base.alpha)
                    if (full && hi - lo > 0.05f && polyArea(xs, ys) > 400f) {
                        fillC = loC; fill2 = hiC; g0x = xs[loK]; g0y = ys[loK]; g1x = xs[hiK]; g1y = ys[hiK]
                    }
                } else fillC = Lighting.shade(base, fn, toEye.unit(), key, fill, m.material)
                val opaque = base.alpha >= 0.99f
                val stroke: Color?; val sw: Float
                when {
                    isFloor && m.edges -> { stroke = base.darker(0.82f).copy(alpha = 0.35f * base.alpha); sw = 0.8f * density * 0.5f }
                    m.edges -> { stroke = fillC.darker(0.55f).copy(alpha = 0.9f * base.alpha); sw = 1.1f * density * 0.6f }
                    else -> { stroke = null; sw = 0f }
                }
                out += PolyOp(xs, ys, fillC, fill2, g0x, g0y, g1x, g1y, stroke, sw, opaque && stroke == null, -cam.toView(c).z)
            }
        }

        fun seg(a: V3, b: V3, col: Color, width: Float, core: Color?) {
            if (!a.isFinite || !b.isFinite) return
            val len = (b - a).norm
            val pieces = if (len > MAX_SEG) ceil(len / MAX_SEG).toInt().coerceAtMost(24) else 1
            var pa = cam.project(a) ?: return
            for (i in 1..pieces) {
                val q = if (i == pieces) b else a + (b - a) * (i.toDouble() / pieces)
                val pb = cam.project(q) ?: return
                val d = (pa.z + pb.z) / 2
                val persp = (cam.distance / d).toFloat().coerceIn(0.6f, 1.7f)
                items += SegOp(sx(pa), sy(pa), sx(pb), sy(pb), col, width * lw * persp, core, d - 1e-4)
                pa = pb
            }
        }

        fun polyline(l: SceneLine) {
            val pts = l.points
            val core = if (l.tube) l.color.lighter(0.55f) else null // opaque, so overlapping round caps leave no beads
            val col = if (l.tube) l.color.darker(0.8f) else l.color
            val nSeg = pts.size - 1
            for (k in 0 until nSeg) {
                val a = if (l.fade) (0.08f + 0.92f * (k + 1f) / nSeg) else 1f
                seg(pts[k], pts[k + 1], if (a < 1f) col.copy(alpha = col.alpha * a) else col, l.width, core?.let { if (a < 1f) it.copy(alpha = it.alpha * a) else it })
            }
        }

        fun arrow(ar: SceneArrow, width: Float, label: Boolean) {
            val d = ar.to - ar.from; val len = d.norm
            if (len < 1e-9 || !d.isFinite) return
            val u = d * (1 / len)
            val hl = (0.18 * len.coerceAtMost(3.0)).coerceIn(0.07, 0.32).coerceAtMost(len * 0.6)
            val hr = hl * 0.42
            val base = ar.to - u * hl
            seg(ar.from, base + u * (hl * 0.15), ar.color, width, null)
            addMesh(SceneMesh(cone(base, u, hr, hl, if (full) 14 else 8), ar.color, ar.color.alpha, material = Material.SATIN, closed = true, smooth = true), items, false)
            if (label) ar.label?.let { lb -> cam.project(ar.from + d * ar.labelAt)?.let { p -> labels += LabelOp(sx(p) + 5 * density, sy(p) - 4 * density, lb, ar.color, 13.5f) } }
        }

        // floor first, then shadows, then everything else sorted far → near
        var floorZ: Double? = scene.shadowZ
        for (m in scene.floor) {
            addMesh(m, floorOps, true)
            val z = m.mesh.vertices.filter { it.isFinite }.minOfOrNull { it.z }
            if (scene.shadowZ == null && z != null) floorZ = min(floorZ ?: z, z)
        }
        floorOps.sortByDescending { it.depth }

        for (m in scene.meshes) addMesh(m, items, false)
        if (scene.axes > 0) {
            val a = scene.axes
            listOf(Triple("x", V3.X, Color(0xFFE53935)), Triple("y", V3.Y, Color(0xFF43A047)), Triple("z", V3.Z, Color(0xFF1E88E5))).forEach { (n, ax, col) ->
                arrow(SceneArrow(ax * -a, ax * (a + 0.15), col.copy(alpha = 0.85f), n), 1.6f, true)
            }
        }
        scene.lines.forEach(::polyline)
        for (ar in scene.arrows) arrow(ar, 3.2f, true)
        val lightView = cam.toView(key) - cam.toView(V3.ZERO)
        val lh = hypot(lightView.x, lightView.y).coerceAtLeast(1e-9)
        val hx = (lightView.x / lh * 0.4).toFloat(); val hy = (-lightView.y / lh * 0.4).toFloat()
        for (b in scene.balls) {
            val c = cam.project(b.center) ?: continue
            val r = (b.radius * focal / c.z * s).toFloat()
            if (r < 0.4f) continue
            val haloOnly = b.glow && b.color.alpha < 0.5f // atmosphere-style halo behind its body
            items += BallOp(sx(c), sy(c), r, b.color, hx, hy, b.glow, if (haloOnly) c.z + b.radius else c.z - b.radius * 0.2)
        }
        items.sortByDescending { it.depth }

        // shadows on the floor plane
        val z0 = floorZ
        if (z0 != null) {
            val casters = ArrayList<Pair<List<V3>, Double>>() // outline points on the plane, height of the caster's lowest point
            for (m in scene.meshes) {
                if (!m.castShadow || m.alpha < 0.5f) continue
                val vs = m.mesh.vertices.filter { it.isFinite && it.z > z0 - 1e-6 }
                if (vs.size < 3) continue
                casters += vs.map { Shadows.onPlane(it, key, z0) } to (vs.minOf { it.z } - z0)
            }
            for (b in scene.balls) {
                if (!b.castShadow || b.center.z - b.radius < z0 - 1e-6) continue
                val c = Shadows.onPlane(b.center, key, z0)
                val lx = key.x; val ly = key.y; val lhz = hypot(lx, ly).coerceAtLeast(1e-9)
                val ux = lx / lhz; val uy = ly / lhz
                val stretch = 1 / key.z
                casters += (0 until 20).map { k ->
                    val t = 2 * PI * k / 20; val a = cos(t) * b.radius * stretch; val bb = sin(t) * b.radius
                    V3(c.x + ux * a - uy * bb, c.y + uy * a + ux * bb, z0)
                } to (b.center.z - b.radius - z0)
            }
            for ((pts, height) in casters) {
                val xs = DoubleArray(pts.size) { pts[it].x }; val ys = DoubleArray(pts.size) { pts[it].y }
                val hIdx = Shadows.hull(xs, ys)
                if (hIdx.size < 3) continue
                var mx = 0.0; var my = 0.0
                for (i in hIdx) { mx += xs[i]; my += ys[i] }
                mx /= hIdx.size; my /= hIdx.size
                val strength = (0.26 * exp(-max(height, 0.0) / 2.5)).toFloat().coerceAtLeast(0.07f)
                // stacked, slightly shrinking copies fake a soft penumbra
                val layers = if (full) listOf(1.2 to 0.16f, 1.14 to 0.2f, 1.09 to 0.24f, 1.05 to 0.28f, 1.02 to 0.32f, 0.98 to 0.36f) else listOf(1.04 to 1f)
                for ((grow, a) in layers) {
                    val sp = hIdx.map { i -> cam.project(V3(mx + (xs[i] - mx) * grow, my + (ys[i] - my) * grow, z0 + 0.003)) }
                    if (sp.any { it == null }) continue
                    shadows += ShadowOp(FloatArray(sp.size) { sx(sp[it]!!) }, FloatArray(sp.size) { sy(sp[it]!!) }, strength * a)
                }
            }
            if (scene.floor.isEmpty() && scene.meshes.isNotEmpty()) {
                // soft contact spot under floating solids
                val all = scene.meshes.flatMap { it.mesh.vertices.filter { v -> v.isFinite } }
                if (all.isNotEmpty()) {
                    val ex = max(all.maxOf { it.x } - all.minOf { it.x }, all.maxOf { it.y } - all.minOf { it.y })
                    val gc = V3((all.maxOf { it.x } + all.minOf { it.x }) / 2, (all.maxOf { it.y } + all.minOf { it.y }) / 2, z0)
                    val rr = ex * 0.95 + 0.3
                    val pts = (0 until 40).mapNotNull { k -> val t = 2 * PI * k / 40; cam.project(gc + V3(rr * cos(t), rr * sin(t), 0.0)) }
                    val pc = cam.project(gc)
                    if (pts.size == 40 && pc != null) {
                        val rad = pts.maxOf { hypot(sx(it) - sx(pc), sy(it) - sy(pc)) }
                        ground += GroundOp(FloatArray(40) { sx(pts[it]) }, FloatArray(40) { sy(pts[it]) }, sx(pc), sy(pc), rad, Color.Black.copy(alpha = 0.13f))
                    }
                }
            }
        }
        return DrawList(scene.backdrop, cam.yaw, cam.pitch, ground, floorOps, shadows, items, labels)
    }

    private fun polyArea(xs: FloatArray, ys: FloatArray): Float {
        var a = 0f
        for (k in xs.indices) { val j = (k + 1) % xs.size; a += xs[k] * ys[j] - xs[j] * ys[k] }
        return abs(a) / 2
    }

    /** Closed cone with its base centred at [base], pointing along unit [u]. */
    fun cone(base: V3, u: V3, r: Double, len: Double, seg: Int): Mesh {
        val ref = if (abs(u.z) < 0.9) V3.Z else V3.X
        val a = (u cross ref).unit(); val b = u cross a
        val v = ArrayList<V3>(seg + 2)
        for (i in 0 until seg) { val t = 2 * PI * i / seg; v += base + a * (r * cos(t)) + b * (r * sin(t)) }
        v += base + u * len; v += base
        val tip = seg; val bc = seg + 1
        val f = ArrayList<Face>(2 * seg)
        for (i in 0 until seg) { val j = (i + 1) % seg; f += Face(intArrayOf(i, j, tip)); f += Face(intArrayOf(bc, j, i)) }
        return Mesh(v, f)
    }
}

// ---------------------------------------------------------------- colour helpers for scene builders
/** Smooth multi-stop palette lookup, t in 0..1. */
fun palette(stops: List<Color>, t: Double): Color {
    if (!t.isFinite()) return stops.first()
    val x = t.coerceIn(0.0, 1.0) * (stops.size - 1)
    val i = floor(x).toInt().coerceAtMost(stops.size - 2); val f = (x - i).toFloat()
    val a = stops[i]; val b = stops[i + 1]
    return Color(a.red + (b.red - a.red) * f, a.green + (b.green - a.green) * f, a.blue + (b.blue - a.blue) * f, a.alpha + (b.alpha - a.alpha) * f)
}

val HeightPalette = listOf(Color(0xFF2B4C9B), Color(0xFF1F8FB0), Color(0xFF2BB3A3), Color(0xFF9CCC65), Color(0xFFFFC94D), Color(0xFFF2784B))

/** Colours each face by the height of its centroid between the mesh's lowest and highest finite z. */
fun Mesh.heightColored(stops: List<Color> = HeightPalette): Mesh {
    val zs = vertices.filter { it.isFinite }.map { it.z }
    if (zs.isEmpty()) return this
    val lo = zs.min(); val hi = zs.max(); val span = (hi - lo).coerceAtLeast(1e-9)
    return copy(faces = faces.map { f ->
        val z = f.idx.sumOf { vertices[it].z } / f.idx.size
        f.copy(color = palette(stops, (z - lo) / span).toArgbInt())
    })
}

fun Color.toArgbInt(): Int {
    fun b(x: Float) = (x.coerceIn(0f, 1f) * 255 + 0.5f).toInt()
    return (b(alpha) shl 24) or (b(red) shl 16) or (b(green) shl 8) or b(blue)
}

/** Linear blend of two meshes with identical vertex counts (targets win where either side is not finite). */
fun lerpMesh(from: Mesh, to: Mesh, t: Double): Mesh {
    if (from.vertices.size != to.vertices.size || t >= 1.0) return to
    val k = t.coerceIn(0.0, 1.0)
    return to.copy(vertices = List(to.vertices.size) { i ->
        val a = from.vertices[i]; val b = to.vertices[i]
        if (a.isFinite && b.isFinite) a + (b - a) * k else b
    })
}
